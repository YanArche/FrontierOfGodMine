package ww;

import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.yggdrasil.ProfileResult;
import com.mojang.util.UndashedUuid;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.MinecraftServer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid="woidwatch_wardrobe",value=Dist.CLIENT)
public final class WorldRelay {
    private static final InetAddress LOOPBACK=InetAddress.getLoopbackAddress();
    private static final ExecutorService IO=Executors.newCachedThreadPool(task->{
        Thread thread=new Thread(task,"WoidWatch world relay");
        thread.setDaemon(true);
        return thread;
    });
    private static volatile IntegratedServer loopbackServer;
    private static volatile Hosted hosting;
    private static volatile Guest joining;
    private static volatile String message="";

    private static final class Hosted {
        final IntegratedServer server;
        final String world;
        final Map<String,Socket> connections=new HashMap<>();
        volatile boolean stopped;

        Hosted(IntegratedServer server,String world){
            this.server=server;
            this.world=world;
        }

        synchronized void close(){
            stopped=true;
            connections.values().forEach(WorldRelay::closeSocket);
            connections.clear();
        }
    }

    private record Guest(ServerSocket listener,String world,String pair) {}

    static boolean available(){
        return Client.ticket!=null&&System.getenv("WW_GAME_TICKET")!=null;
    }

    static String hostedId(){
        Hosted current=hosting;
        return current==null?"":current.world;
    }

    static String message(){return message;}

    public static boolean loopbackOnly(MinecraftServer server){return server==loopbackServer;}

    static CompletableFuture<JsonObject> request(String op,String world,String key,String value){
        JsonObject body=new JsonObject();
        body.addProperty("op",op);
        if(world!=null)body.addProperty("world",world);
        if(key!=null)body.addProperty(key,value);
        return Client.api("/desktop/worlds",body);
    }

    static CompletableFuture<Void> start(Minecraft mc){
        IntegratedServer server=mc.getSingleplayerServer();
        if(server==null||!available()||hosting!=null||(server.isPublished()&&server!=loopbackServer))
            return CompletableFuture.failedFuture(new IOException("Откройте одиночный мир без обычного LAN."));
        return request("open",null,null,null).thenCompose(reply->{
            String world=reply.get("world").getAsString();
            var ready=new CompletableFuture<Void>();
            mc.execute(()->{
                try{
                    if(mc.getSingleplayerServer()!=server||hosting!=null)
                        throw new IOException("Мир уже закрыт.");
                    if(server!=loopbackServer){
                        int port;
                        try(ServerSocket reservation=new ServerSocket(0,1,LOOPBACK)){
                            port=reservation.getLocalPort();
                        }
                        loopbackServer=server;
                        if(!server.publishServer(null,false,port)){
                            loopbackServer=null;
                            throw new IOException("Не удалось открыть локальный порт игры.");
                        }
                    }
                    Hosted session=new Hosted(server,world);
                    hosting=session;
                    message="";
                    IO.execute(()->serve(session));
                    ready.complete(null);
                }catch(Exception failure){
                    request("close",world,null,null);
                    ready.completeExceptionally(failure);
                }
            });
            return ready;
        });
    }

    static CompletableFuture<JsonObject> stop(){
        Hosted current=hosting;
        if(current==null)return CompletableFuture.completedFuture(new JsonObject());
        hosting=null;
        current.close();
        return request("close",current.world,null,null);
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event){
        IntegratedServer bound=loopbackServer;
        if(bound!=null&&Minecraft.getInstance().getSingleplayerServer()!=bound){
            stop();
            loopbackServer=null;
        }
    }

    private static void serve(Hosted current){
        try{
            while(!current.stopped){
                var result=request("pairs",current.world,null,null).get().getAsJsonArray("pairs");
                var pending=new HashSet<String>();
                result.forEach(item->pending.add(item.getAsString()));
                synchronized(current){
                    if(current.stopped)return;
                    current.connections.entrySet().removeIf(entry->{
                        if(pending.contains(entry.getKey()))return false;
                        closeSocket(entry.getValue());
                        return true;
                    });
                    for(String pair:pending){
                        if(current.connections.containsKey(pair))continue;
                        Socket socket=new Socket();
                        current.connections.put(pair,socket);
                        IO.execute(()->{
                            try(socket){
                                socket.connect(new InetSocketAddress(LOOPBACK,current.server.getPort()),2000);
                                WorldTransport.bridge(socket,current.world,pair,body->Client.api("/desktop/worlds",body));
                            }catch(Exception failure){
                                // A disconnected guest must not stop the host's other bridges.
                            }finally{
                                request("leave",current.world,"pair",pair);
                            }
                        });
                    }
                }
                Thread.sleep(350);
            }
        }catch(Exception failure){
            if(hosting==current){
                message="Связь с ретранслятором прервалась. Откройте мир снова.";
                stop();
            }
        }
    }

    static CompletableFuture<InetSocketAddress> join(String world){
        if(!available()||joining!=null)
            return CompletableFuture.failedFuture(new IOException("Подключение уже запущено или нужен вход WoidWatch."));
        return request("join",world,null,null).thenCompose(reply->{
            String pair=reply.get("pair").getAsString();
            try{
                ServerSocket listener=new ServerSocket(0,1,LOOPBACK);
                listener.setSoTimeout(20000);
                Guest guest=new Guest(listener,world,pair);
                joining=guest;
                IO.execute(()->serveGuest(guest));
                return CompletableFuture.completedFuture(new InetSocketAddress(LOOPBACK,listener.getLocalPort()));
            }catch(IOException failure){
                request("leave",world,"pair",pair);
                return CompletableFuture.failedFuture(failure);
            }
        });
    }

    private static void serveGuest(Guest guest){
        try(ServerSocket listener=guest.listener;Socket socket=listener.accept()){
            listener.close();
            WorldTransport.bridge(socket,guest.world,guest.pair,body->Client.api("/desktop/worlds",body));
        }catch(Exception failure){
            // ConnectScreen reports the socket being closed or unavailable.
        }finally{
            request("leave",guest.world,"pair",guest.pair);
            if(joining==guest)joining=null;
        }
    }

    private static void closeSocket(Socket socket){
        try{socket.close();}catch(IOException ignored){}
    }

    public static boolean hasLoopbackWorld(){return loopbackServer!=null;}

    public static ProfileResult verify(String name,String challenge){
        Hosted current=hosting;
        if(current==null||current.stopped)return null;
        try{
            JsonObject body=new JsonObject();
            body.addProperty("op","verify");
            body.addProperty("world",current.world);
            body.addProperty("target",name);
            body.addProperty("challenge",challenge);
            JsonObject profile=Client.api("/desktop/worlds",body).get();
            return new ProfileResult(new GameProfile(UndashedUuid.fromStringLenient(profile.get("id").getAsString()),
                profile.get("name").getAsString()));
        }catch(InterruptedException failure){
            Thread.currentThread().interrupt();
            return null;
        }catch(Exception failure){return null;}
    }
}
