package ww;

import com.google.gson.JsonObject;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

final class Wallet extends Hub {
    private EditBox code;
    private Button redeem;
    private String draft="",status="";
    private boolean busy;

    Wallet(Closet parent){super(parent,"Активация промокода");}

    @Override protected void init(){
        int fieldWidth=Math.min(220,width-20);
        code=new EditBox(font,(width-fieldWidth)/2,42,fieldWidth,20,Component.literal("Промокод"));
        code.setMaxLength(24);
        code.setHint(Component.literal("Введите промокод"));
        code.setValue(draft);
        code.setResponder(value->{draft=value;});
        addRenderableWidget(code);
        redeem=addRenderableWidget(button("Активировать",width/2-55,70,110,this::redeem));
        redeem.active=!busy;
        addRenderableWidget(button("Назад",width/2-45,height-24,90,this::onClose));
        setInitialFocus(code);
    }

    private void redeem(){
        if(busy)return;
        String value=draft.strip();
        if(!value.matches("[A-Za-z0-9_-]{24}")){
            status="Проверьте код. В нём должно быть 24 символа.";
            return;
        }
        var body=new JsonObject();body.addProperty("code",value);
        busy=true;redeem.active=false;status="Проверяем код…";
        Client.api("/desktop/coins/promo/redeem",body).whenComplete((result,error)->minecraft.execute(()->{
            busy=false;redeem.active=true;
            if(error==null){
                status="Промокод активирован. Монеты зачислены.";
                code.setValue("");
                ((Closet)parent).refreshBalance();
            }else{
                var cause=error.getCause()==null?error:error.getCause();
                status=cause.getMessage()!=null&&cause.getMessage().contains("HTTP 409")
                    ?"Промокод уже использован или исчерпан."
                    :cause.getMessage()!=null&&cause.getMessage().contains("HTTP 404")
                        ?"Код недействителен или срок истёк."
                        :"Не удалось проверить код. Попробуйте позже.";
            }
        }));
    }

    @Override public void render(GuiGraphics graphics,int x,int y,float tick){
        renderPanel(graphics,x,y,tick);
        graphics.drawCenteredString(font,font.plainSubstrByWidth(status,width-12),width/2,98,0xffe9c98e);
    }
}
