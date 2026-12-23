package ww.economy;

import com.google.gson.JsonObject;
import dev.architectury.event.EventResult;
import dev.ftb.mods.ftbquests.events.ObjectCompletedEvent;
import net.minecraft.Util;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;

@Mod(value="frontier_economy", dist=Dist.DEDICATED_SERVER)
public final class EconomyBridge {
    private static final long FIRST_STEPS_QUEST=0x5C042951B334AFADL;
    private static final String FIRST_STEPS_REWARD="frontier:first_steps_reward";
    private static final Set<String> ADVANCEMENTS=Set.of("minecraft:nether/all_effects",
        "minecraft:adventure/adventuring_time","minecraft:husbandry/balanced_diet");
    private final String token=System.getenv("WW_ECONOMY_TOKEN");
    private final URI endpoint=localEndpoint(System.getenv("WW_ECONOMY_URL"));
    private final Path outbox=Path.of(".frontier/economy-outbox");
    private final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    private final ScheduledExecutorService worker=Executors.newSingleThreadScheduledExecutor(r->{
        var thread=new Thread(r,"Frontier economy");thread.setDaemon(true);return thread;
    });
    private final Map<UUID,ArrayList<Long>> seconds=new HashMap<>();
    private final Map<UUID,ActivitySample> activity=new HashMap<>();
    private record Token(long at, net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension){}
    private final Map<UUID,Token> movementKeys=new HashMap<>();
    private final Map<UUID,InputAwareActivity> inputActivity=new HashMap<>();
    private final Map<UUID,net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level>> recentDimensions=new HashMap<>();
    private final boolean strictMovement="true".equalsIgnoreCase(System.getenv("WW_ECONOMY_REQUIRE_MOVEMENT_INTENT"));
    private long nextSample;
    private void payloads(net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent e){
        e.registrar("2").optional().executesOn(net.neoforged.neoforge.network.registration.HandlerThread.MAIN)
            .playToServer(MovementIntent.TYPE,MovementIntent.CODEC,(message,context)->{
                if(!strictMovement||token==null||token.isBlank()||endpoint==null)return;
                if(!(context.player() instanceof ServerPlayer player)||!player.isAlive()||player.isSpectator()||player.isPassenger())return;
                var id=player.getUUID();long now=Util.getMillis();
                if(!message.active()){movementKeys.remove(id);inputActivity.remove(id);return;}
                var last=movementKeys.get(id);var dimension=player.level().dimension();
                if(last==null||!last.dimension().equals(dimension)||now-last.at()>180)movementKeys.put(id,new Token(now,dimension));
            });
    }
    private boolean strictSample(ServerPlayer player,UUID account,long now){
        var dimension=player.level().dimension();var priorDimension=recentDimensions.put(account,dimension);
        var token=movementKeys.get(account);
        var next=new InputAwareActivity(player.getX(),player.getY(),player.getZ(),player.getYRot(),player.getXRot(),
                player.getLastActionTime(),InputAwareActivity.NO_INPUT);
        var previous=inputActivity.get(account);
        if(previous!=null&&dimension.equals(priorDimension))next=previous.observe(next,now,player.isPassenger(),
                token!=null&&dimension.equals(token.dimension())?token.at():InputAwareActivity.NO_INPUT);
        inputActivity.put(account,next);
        return next.active(now);
    }
    private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();

    public EconomyBridge(net.neoforged.bus.api.IEventBus modBus){
        modBus.addListener(this::payloads);
        if(token==null||token.isBlank()||endpoint==null)return;
        NeoForge.EVENT_BUS.register(this);
        ObjectCompletedEvent.QUEST.register(this::questCompleted);
        if ("true".equalsIgnoreCase(System.getenv("WW_CONTESTS_ENABLED")))
            NeoForge.EVENT_BUS.register(new ServerContests(this::enqueue));
        worker.scheduleWithFixedDelay(this::deliver,2,2,TimeUnit.SECONDS);
    }

    private static URI localEndpoint(String value){
        if(value==null)return null;
        try{
            URI uri=URI.create(value);
            String host=uri.getHost();
            if("http".equals(uri.getScheme())&&
                ("127.0.0.1".equals(host)||"127.0.0.2".equals(host))&&uri.getPort()>0&&
                "/internal/economy".equals(uri.getRawPath())&&uri.getRawUserInfo()==null&&
                uri.getRawQuery()==null&&uri.getRawFragment()==null)return uri;
        }catch(IllegalArgumentException ignored){}
        return null;
    }

    @SubscribeEvent
    public void tick(ServerTickEvent.Post event){
        long now=Util.getMillis();
        if(now<nextSample)return;
        nextSample=now+1000;
        for(var player:event.getServer().getPlayerList().getPlayers()){
            UUID account=player.getUUID();
            if(player.isSpectator()||!player.isAlive()){activity.remove(account);inputActivity.remove(account);movementKeys.remove(account);recentDimensions.remove(account);continue;}
            if(strictMovement){
                if(strictSample(player,account,now)) accrue(account);
                continue;
            }
            var next=new ActivitySample(player.getX(),player.getZ(),player.getYRot(),player.getXRot(),
                player.getLastActionTime(),Long.MIN_VALUE);
            var previous=activity.get(account);
            if(previous!=null)next=previous.observe(next,now,player.isPassenger());
            activity.put(account,next);
            if(!next.active(now))continue;
            accrue(account);
        }
    }

    @SubscribeEvent
    public void leave(PlayerEvent.PlayerLoggedOutEvent event){
        UUID account=event.getEntity().getUUID();
        activity.remove(account); inputActivity.remove(account); movementKeys.remove(account); recentDimensions.remove(account);
        flush(account);
    }

    @SubscribeEvent
    public void advancement(AdvancementEvent.AdvancementProgressEvent event){
        if(event.getProgressType()!=AdvancementEvent.AdvancementProgressEvent.ProgressType.GRANT
            ||!event.getAdvancementProgress().isDone())return;
        if(!(event.getEntity() instanceof ServerPlayer player))return;
        String key=event.getAdvancement().id().toString();
        if(ADVANCEMENTS.contains(key))reward(player,key);
    }

    private EventResult questCompleted(ObjectCompletedEvent.QuestEvent event){
        if(event.getQuest().getId()==FIRST_STEPS_QUEST){
            for(var player:event.getOnlineMembers())reward(player,FIRST_STEPS_REWARD);
        }
        return EventResult.pass();
    }

    private void reward(ServerPlayer player,String key){
        var data=new JsonObject();data.addProperty("kind","advancement");
        data.addProperty("account",player.getUUID().toString());data.addProperty("key",key);
        enqueue(data);
    }

    private void accrue(UUID account){
        var samples=seconds.computeIfAbsent(account,k->new ArrayList<>());
        long epoch=System.currentTimeMillis()/1000;
        if(!samples.isEmpty()&&epoch<=samples.get(samples.size()-1))return;
        samples.add(epoch);
        if(samples.size()>=20)flush(account);
    }
    private void flush(UUID account){
        var samples=seconds.remove(account);
        if(samples==null||samples.isEmpty())return;
        int duration=samples.size();
        var data=new JsonObject();data.addProperty("kind","activity");
        data.addProperty("account",account.toString());data.addProperty("seconds",duration);
        if(strictMovement){
            var epochs=new com.google.gson.JsonArray();
            for(long sample:samples)epochs.add(sample);
            data.add("sample_epochs",epochs);
        }
        enqueue(data);
    }

    private void enqueue(JsonObject data){
        String id=data.get("kind").getAsString().equals("contest")
            ? data.get("round").getAsString() : UUID.randomUUID().toString();
        data.addProperty("op",id);
        worker.execute(()->{
            try{
                Files.createDirectories(outbox);
                Path temp=outbox.resolve(id+".tmp");
                Files.writeString(temp,data.toString(),StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE);
                Path queued=outbox.resolve(id+".json");
                try{Files.move(temp,queued,StandardCopyOption.ATOMIC_MOVE);}
                catch(AtomicMoveNotSupportedException unsupported){Files.move(temp,queued);}
            }catch(Exception e){LOG.error("Could not save an economy event",e);}
        });
    }

    private void deliver(){
        if(!Files.isDirectory(outbox))return;
        try(var pending=Files.list(outbox)){
            for(Path file:pending.filter(p->p.getFileName().toString().matches("[0-9a-f-]{36}\\.json")).limit(40).toList()){
                var request=HttpRequest.newBuilder(endpoint).timeout(Duration.ofSeconds(2))
                    .header("Content-Type","application/json").header("Authorization","Bearer "+token)
                    .POST(HttpRequest.BodyPublishers.ofFile(file)).build();
                int response=http.send(request,HttpResponse.BodyHandlers.discarding()).statusCode();
                if(response==200)Files.delete(file);
                else if(response==400||response==404||response==409){
                    Files.move(file,file.resolveSibling(file.getFileName()+".rejected"));
                    LOG.warn("Economy event rejected ({}) in {}",response,file.getFileName());
                }else break;
            }
        }catch(Exception failure){
            if(failure instanceof InterruptedException)Thread.currentThread().interrupt();
            else LOG.debug("Economy delivery will retry",failure);
        }
    }

    @SubscribeEvent
    public void stop(ServerStoppingEvent event){
        for(UUID account:List.copyOf(seconds.keySet()))flush(account);
        worker.shutdown();
        try{
            if(!worker.awaitTermination(8,TimeUnit.SECONDS))
                LOG.warn("Economy queue still draining at server shutdown");
        }catch(InterruptedException e){Thread.currentThread().interrupt();}
    }
}
