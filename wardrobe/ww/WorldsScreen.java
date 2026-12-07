package ww;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;

final class WorldsScreen extends Hub {
    private JsonObject state;
    private boolean busy;
    private int page;
    private String name="";
    private String note="";

    WorldsScreen(Screen parent){super(parent,"Совместные миры VoidWatch");}

    @Override protected void init(){
        layout();
        if(state==null&&WorldRelay.available())refresh();
    }

    @Override public boolean isPauseScreen(){return false;}

    private <T> void perform(CompletableFuture<T> action,Consumer<T> callback){
        busy=true;
        note="Синхронизация…";
        action.whenComplete((value,error)->minecraft.execute(()->{
            busy=false;
            if(error==null){
                note="";
                callback.accept(value);
            }else{
                Throwable cause=error.getCause()==null?error:error.getCause();
                note=cause.getMessage()!=null?cause.getMessage():"Ретранслятор недоступен.";
            }
            if(minecraft.screen==this)layout();
        }));
    }

    private void refresh(){
        if(!busy)perform(WorldRelay.request("view",null,null,null),result->state=result);
    }

    private void invite(){
        if(busy)return;
        String guest=name.trim();
        if(!guest.matches("[A-Za-z0-9_]{3,16}")){
            note="Введите ник друга в WoidWatch.";
            return;
        }
        perform(WorldRelay.request("invite",WorldRelay.hostedId(),"target",guest),result->state=result);
    }

    private void join(String world,String owner){
        if(busy)return;
        perform(WorldRelay.join(world),endpoint->{
            if(minecraft.screen!=this)return;
            String host=endpoint.getAddress().getHostAddress();
            ServerAddress address=new ServerAddress(host,endpoint.getPort());
            var server=new ServerData(owner,host+":"+endpoint.getPort(),ServerData.Type.OTHER);
            ConnectScreen.startConnecting(this,minecraft,address,server,false,null);
        });
    }

    private void layout(){
        clearWidgets();
        int available=Math.min(width-10,310);
        int left=(width-available)/2, half=available/2;
        boolean hosting=!WorldRelay.hostedId().isEmpty();
        if(WorldRelay.available()){
            if(hosting){
                addRenderableWidget(button("Закрыть доступ к миру",left,27,available,()->{
                    if(!busy)perform(WorldRelay.stop(),ignored->refresh());
                }));
                var input=new EditBox(font,left,50,available-97,18,Component.literal("Ник друга"));
                input.setMaxLength(16);
                input.setHint(Component.literal("Ник друга"));
                input.setValue(name);
                input.setResponder(updated->name=updated);
                addRenderableWidget(input);
                addRenderableWidget(button("Пригласить",left+available-94,50,94,this::invite));
            }else{
                addRenderableWidget(button("Открыть текущий мир",left,27,available,()->{
                    if(!busy)perform(WorldRelay.start(minecraft),ignored->refresh());
                })).active=minecraft.hasSingleplayerServer();
            }
            JsonArray items=state==null?new JsonArray():state.getAsJsonArray(hosting?"granted":"invitations");
            int top=hosting?74:52;
            int rows=Math.max(1,(height-top-52)/20);
            page=Math.min(page,Math.max(0,(items.size()-1)/rows));
            for(int index=page*rows;index<Math.min(items.size(),(page+1)*rows);index++){
                int y=top+(index-page*rows)*20;
                if(hosting){
                    String guest=items.get(index).getAsString();
                    addRenderableWidget(button(guest,left,y,available-96,()->{})).active=false;
                    addRenderableWidget(button("Отозвать",left+available-93,y,93,()->{
                        if(!busy)perform(WorldRelay.request("revoke",WorldRelay.hostedId(),"target",guest),result->state=result);
                    }));
                }else{
                    var invitation=items.get(index).getAsJsonObject();
                    String world=invitation.get("world").getAsString(), owner=invitation.get("owner").getAsString();
                    addRenderableWidget(button("Войти к "+owner,left,y,available,()->join(world,owner)));
                }
            }
            if(page>0)addRenderableWidget(button("‹",left,height-23,19,()->{page--;layout();}));
            if((page+1)*rows<items.size())addRenderableWidget(button("›",left+22,height-23,19,()->{page++;layout();}));
        }
        addRenderableWidget(button("Обновить",left+half-74,height-23,70,this::refresh)).active=WorldRelay.available();
        addRenderableWidget(button("Назад",left+half+4,height-23,70,this::onClose));
    }

    @Override public void render(GuiGraphics graphics,int x,int y,float tick){
        renderPanel(graphics,x,y,tick);
        String status=!WorldRelay.available()?"Запустите сборку с аккаунтом WoidWatch.":note;
        if(status.isEmpty())status=WorldRelay.message();
        if(status.isEmpty())status=!WorldRelay.hostedId().isEmpty()?"Вход открыт приглашённым друзьям."
            :"Чтобы поделиться миром, сначала войдите в него.";
        graphics.drawCenteredString(font,font.plainSubstrByWidth(status,width-14),width/2,height-38,0xffb7d5d0);
    }
}
