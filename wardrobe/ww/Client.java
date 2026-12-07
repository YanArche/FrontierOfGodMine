package ww;
import com.google.gson.*;
import com.mojang.blaze3d.platform.NativeImage;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.*;

@EventBusSubscriber(modid="woidwatch_wardrobe",value=Dist.CLIENT)
public class Client {
    static final String ticket=System.getenv("WW_COSMETICS");
    static final String base="test".equals(System.getenv("WW_COSMETICS_MODE"))?
        "http://127.0.0.1:"+Integer.getInteger("woidwatch.test.port",18787):"https://accounts.noboredgames.win";
    static final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
    public record Look(ResourceLocation skin,String title,String accessory,String hat,String cape,boolean slim){}
    static final ResourceLocation steve=ResourceLocation.withDefaultNamespace("textures/entity/player/wide/steve.png");
    static final Map<String,Look> looks=new HashMap<>();
    static final Map<String,Long> next=new HashMap<>();
    static final Set<String> pending=new HashSet<>();
    static CompletableFuture<JsonObject> api(String path,JsonObject body){
        if(ticket==null)return CompletableFuture.failedFuture(new IllegalStateException("Войдите через VoidWatch"));
        var req=HttpRequest.newBuilder(URI.create(base+path)).timeout(Duration.ofSeconds(8)).header("Authorization","Bearer "+ticket);
        if(body!=null)req.header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(body.toString()));
        return http.sendAsync(req.build(),HttpResponse.BodyHandlers.ofString()).thenApply(r->{
            if(r.statusCode()!=200)throw new IllegalStateException("Гардероб недоступен (HTTP "+r.statusCode()+")");
            return JsonParser.parseString(r.body()).getAsJsonObject();});
    }
    public static Look lookup(AbstractClientPlayer player){
        return lookup(player.getGameProfile().getName());
    }
    public static Look lookup(String name){
        var mc=Minecraft.getInstance();
        if(ticket==null||!mc.isSameThread())return null;
        if(name==null||!name.matches("[a-zA-Z0-9_]{1,16}"))return null;
        if(next.getOrDefault(name,0L)<System.currentTimeMillis()&&pending.size()<8&&pending.add(name)){
            next.put(name,System.currentTimeMillis()+30000);
            api("/wardrobe/player/"+name,null).whenComplete((data,error)->mc.execute(()->{
                pending.remove(name);
                if(error!=null){com.mojang.logging.LogUtils.getLogger().warn("VoidWatch skin lookup failed: {}",error.getMessage());return;}
                if(!data.get("member").getAsBoolean())return;
                try{ResourceLocation loc=steve;boolean slim=false;String png=data.get("skin").getAsString();
                    if(!png.isEmpty()){byte[] raw=Base64.getDecoder().decode(png);loc=ResourceLocation.fromNamespaceAndPath("woidwatch_wardrobe","skin/"+name.toLowerCase(Locale.ROOT)+"/"+Integer.toUnsignedString(Arrays.hashCode(raw)));
                        var previous=looks.get(name);
                        if(previous==null||!loc.equals(previous.skin())){
                            var image=NativeImage.read(raw);
                            slim=SkinGeometry.isSlim(image.getWidth(),image.getHeight(),image::getPixelRGBA);
                            mc.getTextureManager().register(loc,new DynamicTexture(image));
                        }else slim=previous.slim();
                    }
                    var old=looks.put(name,new Look(loc,data.get("title").getAsString(),data.get("accessory").getAsString(),
                        data.has("hat")?data.get("hat").getAsString():"",data.has("cape")?data.get("cape").getAsString():"",slim));
                    if(old!=null&&!old.skin().equals(loc)&&!old.skin().equals(steve))mc.getTextureManager().release(old.skin());
                }catch(Exception decodeError){com.mojang.logging.LogUtils.getLogger().warn("VoidWatch skin could not be rendered",decodeError);}
            }));
        }return looks.get(name);
    }
    public static Component decorate(Component name,String player,boolean prefix) {
        var look=lookup(player);
        if(look==null||look.title().isEmpty())return name;
        var color=switch(look.title()){
            case "Следопыт" -> net.minecraft.ChatFormatting.GREEN;
            case "Механик" -> net.minecraft.ChatFormatting.AQUA;
            case "Хранитель" -> net.minecraft.ChatFormatting.LIGHT_PURPLE;
            case "Рыбак" -> net.minecraft.ChatFormatting.BLUE;
            case "Земледелец" -> net.minecraft.ChatFormatting.DARK_GREEN;
            default -> net.minecraft.ChatFormatting.GOLD;
        };
        return prefix?Component.literal("["+look.title()+"] ").withStyle(color).append(name.copy().withStyle(net.minecraft.ChatFormatting.RESET))
            :name.copy().append(Component.literal(" · "+look.title()).withStyle(color));
    }
    @SubscribeEvent public static void chat(ClientChatReceivedEvent.Player event) {
        var connection=Minecraft.getInstance().getConnection();
        if(connection==null)return;
        var player=connection.getPlayerInfo(event.getSender());
        if(player!=null)event.setMessage(decorate(event.getMessage(),player.getProfile().getName(),true));
    }
    @SubscribeEvent public static void names(RenderNameTagEvent event){
        if(event.getEntity() instanceof AbstractClientPlayer p){var look=lookup(p);if(look!=null&&!look.title().isEmpty()&&p==Minecraft.getInstance().player&&!p.isInvisible()&&!p.isCrouching()&&!Minecraft.getInstance().options.getCameraType().isFirstPerson())event.setCanRender(net.neoforged.neoforge.common.util.TriState.TRUE);if(look!=null&&!look.title().isEmpty())event.setContent(decorate(event.getContent(),p.getGameProfile().getName(),false));}
    }
    @SubscribeEvent public static void worldReady(ClientPlayerNetworkEvent.LoggingIn event){
        if(!Minecraft.getInstance().hasSingleplayerServer())
            com.mojang.logging.LogUtils.getLogger().info("WoidWatch: remote world ready");
    }
    private static boolean communitySynced;
    static void syncCommunity(Minecraft mc){
        if(communitySynced||!Boolean.getBoolean("woidwatch.android"))return;
        communitySynced=true;
        String address=System.getProperty("woidwatch.community");
        if(address==null)return;
        var servers=new net.minecraft.client.multiplayer.ServerList(mc);
        servers.load();
        String name="VoidWatch · Frontier of God";
        var marker=mc.gameDirectory.toPath().resolve("woidwatch-community-address.txt");
        try{
            String previous=java.nio.file.Files.isRegularFile(marker)?java.nio.file.Files.readString(marker)
                :System.getProperty("woidwatch.community.previous","");
            net.minecraft.client.multiplayer.ServerData owned=null;
            for(int i=0;!previous.isEmpty()&&i<servers.size();i++){
                var server=servers.get(i);
                if((name.equals(server.name)||"WoidWatch · Frontier of God".equals(server.name))&&previous.equals(server.ip)){
                    owned=server;
                    break;
                }
            }
            if(owned!=null&&address.equals(previous)){
                if(!name.equals(owned.name)){owned.name=name;servers.save();}
                return;
            }
            if(owned!=null)servers.remove(owned);
            boolean add=!address.isEmpty()&&servers.get(address)==null;
            if(add)servers.add(new net.minecraft.client.multiplayer.ServerData(name,address,
                net.minecraft.client.multiplayer.ServerData.Type.OTHER),false);
            if(owned!=null||add)servers.save();
            java.nio.file.Files.writeString(marker,add?address:"");
        }catch(java.io.IOException failure){
            com.mojang.logging.LogUtils.getLogger().warn("Could not update the VoidWatch server entry",failure);
        }
    }
    @SubscribeEvent public static void connectCommunity(ScreenEvent.Opening event){
        if(!(event.getCurrentScreen() instanceof net.minecraft.client.gui.screens.TitleScreen parent)
            ||!(event.getNewScreen() instanceof net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen))return;
        event.setCanceled(true);
        var mc=Minecraft.getInstance();
        mc.tell(()->{
            String address=System.getProperty("woidwatch.community","");
            if(address.isBlank()){
                mc.setScreen(new net.minecraft.client.gui.screens.ConfirmScreen(ignored->mc.setScreen(parent),
                    Component.literal("Сервер Frontier недоступен"),Component.literal("Лаунчер пока не получил адрес сервера.")));
                return;
            }
            net.minecraft.client.gui.screens.ConnectScreen.startConnecting(parent,mc,
                net.minecraft.client.multiplayer.resolver.ServerAddress.parseString(address),
                new net.minecraft.client.multiplayer.ServerData("Frontier of God",address,
                    net.minecraft.client.multiplayer.ServerData.Type.OTHER),false,null);
        });
    }
    @SubscribeEvent public static void preview(ScreenEvent.Render.Post event){
        if(!(event.getScreen() instanceof net.minecraft.client.gui.screens.TitleScreen))return;
        var mc=Minecraft.getInstance();
        var look=lookup(mc.getUser().getName());
        if(look==null||event.getScreen().width<270)return;
        MenuAvatar.draw(event.getGuiGraphics(),look,event.getScreen().width/6,event.getScreen().height/2-24,19,
            -18+Math.clamp((event.getMouseX()-event.getScreen().width/6)*.18f,-30,30),8);
    }
    @SubscribeEvent public static void menu(ScreenEvent.Init.Post event){
        var screen=event.getScreen();
        if(!(screen instanceof PauseScreen||screen instanceof net.minecraft.client.gui.screens.TitleScreen))return;
        var mc=Minecraft.getInstance();
        boolean title=screen instanceof net.minecraft.client.gui.screens.TitleScreen;
        if(title){
            syncCommunity(mc);
            event.addListener(Hub.button("Discord",screen.width-70,8,62,
                ()->net.minecraft.client.gui.screens.ConfirmLinkScreen.confirmLinkNow(screen,"https://discord.gg/zsQffdzPwP")));
        }
        int width=66, gap=4;
        int x=title?screen.width-width-8:(screen.width-2*width-gap)/2;
        int y=title?42:screen.height-22;
        int dx=title?0:width+gap,dy=title?22:0;
        event.addListener(Hub.button("Гардероб",x,y,width,()->mc.setScreen(new Closet(screen))));
        event.addListener(Hub.button("Друзья",x+dx,y+dy,width,()->mc.setScreen(new Friends(screen))));
    }
}
