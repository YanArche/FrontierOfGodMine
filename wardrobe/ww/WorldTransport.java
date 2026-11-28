package ww;

import com.google.gson.JsonObject;
import java.io.IOException;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.Arrays;
import java.util.Base64;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

final class WorldTransport {
    private static final int PACKET=36*1024;

    static void bridge(Socket socket,String world,String pair,
        Function<JsonObject,CompletableFuture<JsonObject>> exchange)throws Exception {
        socket.setTcpNoDelay(true);
        socket.setSoTimeout(70);
        var source=socket.getInputStream();
        var sink=socket.getOutputStream();
        byte[] buffer=new byte[PACKET];
        for(long sequence=0;!socket.isClosed();sequence++){
            int count;
            try{count=source.read(buffer);}catch(SocketTimeoutException idle){count=0;}
            if(count<0)return;
            var body=new JsonObject();
            body.addProperty("op","exchange");
            body.addProperty("world",world);
            body.addProperty("pair",pair);
            body.addProperty("seq",sequence);
            body.addProperty("bytes",count==0?"":Base64.getEncoder().encodeToString(Arrays.copyOf(buffer,count)));
            String encoded=exchange.apply(body).get().get("bytes").getAsString();
            if(encoded.length()>PACKET*4/3)throw new IOException("Relay packet too large.");
            byte[] response=Base64.getDecoder().decode(encoded);
            if(response.length>0)sink.write(response);
        }
    }
}
