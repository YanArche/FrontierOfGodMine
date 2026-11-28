package ww;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Arrays;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public final class WorldTransportChecks {
    private static final String WORLD=System.getenv("WW_QA_WORLD");
    private static final String HOST=System.getenv("WW_QA_HOST");
    private static final String GUEST=System.getenv("WW_QA_GUEST");
    private static final URI URL=URI.create(System.getenv("WW_QA_URL"));

    public static void main(String[] args)throws Exception{
        try(var client=HttpClient.newHttpClient();var threads=Executors.newFixedThreadPool(2);
            var left=new ServerSocket(0,1,InetAddress.getLoopbackAddress());
            var right=new ServerSocket(0,1,InetAddress.getLoopbackAddress());
            var hostGame=new Socket(left.getInetAddress(),left.getLocalPort());
            var guestGame=new Socket(right.getInetAddress(),right.getLocalPort())){
            String pair=send(client,GUEST,body("join")).get().get("pair").getAsString();
            var hostBridge=threads.submit(()->bridge(left,client,HOST,pair));
            var guestBridge=threads.submit(()->bridge(right,client,GUEST,pair));
            hostGame.setSoTimeout(8000);
            guestGame.setSoTimeout(8000);
            byte[] payload=new byte[120000];
            new Random(214).nextBytes(payload);
            guestGame.getOutputStream().write(payload);
            if(!Arrays.equals(payload,hostGame.getInputStream().readNBytes(payload.length)))
                throw new AssertionError("Guest stream corrupted");
            hostGame.getOutputStream().write(payload);
            if(!Arrays.equals(payload,guestGame.getInputStream().readNBytes(payload.length)))
                throw new AssertionError("Host stream corrupted");
            JsonObject revoke=body("revoke");
            revoke.addProperty("target","Guest");
            send(client,HOST,revoke).get(5,TimeUnit.SECONDS);
            if(hostGame.getInputStream().read()!=-1||guestGame.getInputStream().read()!=-1)
                throw new AssertionError("Active streams survived revocation");
            if(!hostBridge.get(5,TimeUnit.SECONDS)||!guestBridge.get(5,TimeUnit.SECONDS))
                throw new AssertionError("Both bridges must see relay revocation");
        }
        System.out.println("PASS TCP roundtrip across two relay bridges and live revocation over HTTP");
    }

    private static boolean bridge(ServerSocket listener,HttpClient client,String token,String pair)throws Exception{
        try(var socket=listener.accept()){
            WorldTransport.bridge(socket,WORLD,pair,body->send(client,token,body));
        }catch(java.util.concurrent.ExecutionException error){
            return error.getCause() instanceof IllegalStateException state&&state.getMessage().equals("HTTP 410");
        }
        return false;
    }

    private static JsonObject body(String operation){
        JsonObject body=new JsonObject();
        body.addProperty("op",operation);
        body.addProperty("world",WORLD);
        return body;
    }

    private static CompletableFuture<JsonObject> send(HttpClient client,String token,JsonObject body){
        var request=HttpRequest.newBuilder(URL).timeout(Duration.ofSeconds(5))
            .header("Content-Type","application/json").header("Authorization","Bearer "+token)
            .POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
        return client.sendAsync(request,HttpResponse.BodyHandlers.ofString()).thenApply(response->{
            if(response.statusCode()!=200)throw new IllegalStateException("HTTP "+response.statusCode());
            return JsonParser.parseString(response.body()).getAsJsonObject();
        });
    }
}
