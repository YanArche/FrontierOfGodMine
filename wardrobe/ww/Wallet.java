package ww;

import com.google.gson.JsonObject;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;

final class Wallet extends Hub {
    private String balance="Загрузка…";
    private boolean loading;

    Wallet(Screen parent){super(parent,"Кошелёк WoidWatch");}

    @Override protected void init(){
        addRenderableWidget(button("Обновить",width/2-55,86,110,this::refresh));
        addRenderableWidget(button("Назад",width/2-45,height-22,90,this::onClose));
        refresh();
    }

    private void refresh(){
        if(loading)return;
        loading=true;
        balance="Загрузка…";
        Client.api("/desktop/coins/history",new JsonObject()).whenComplete((result,error)->
            minecraft.execute(()->{
                loading=false;
                balance=error==null&&result.has("balance")?"Монеты: "+result.get("balance").getAsLong()
                    :"Баланс недоступен. Проверьте вход в WoidWatch.";
            }));
    }

    @Override public void render(GuiGraphics graphics,int x,int y,float tick){
        renderPanel(graphics,x,y,tick);
        graphics.drawCenteredString(font,balance,width/2,53,0xffe9c98e);
    }
}
