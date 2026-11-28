package ww;
import com.google.gson.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

final class Closet extends Hub {
    float yaw=-20;
    boolean shop,busy;int page;JsonObject state;String message="";
    Closet(Screen parent){super(parent,"Гардероб");}
    protected void init(){if(state==null&&!busy)send(new JsonObject());else drawButtons();}
    void send(JsonObject body){
        if(busy)return;busy=true;message="Синхронизация…";drawButtons();
        Client.api("/desktop/wardrobe",body).whenComplete((result,error)->net.minecraft.client.Minecraft.getInstance().execute(()->{
            busy=false;if(error==null){state=result;message="";Client.next.remove(minecraft.getUser().getName());}
            else message="Гардероб недоступен. Повторите вход в WoidWatch.";if(minecraft.screen==this)drawButtons();
        }));
    }
    Button control(String label,int x,int y,int w,Runnable action){return addRenderableWidget(Hub.button(label,x,y,w,action));}
    void drawButtons(){
        clearWidgets();int x=width/2-118;
        control("Инвентарь",x,26,116,()->{shop=false;page=0;drawButtons();});control("Магазин",x+120,26,116,()->{shop=true;page=0;drawButtons();});
        if(state!=null){
            var choices=Choice.rows(state,shop);
            int perPage=2*Math.max(1,(height-95)/21);
            int pages=Math.max(1,(choices.size()+perPage-1)/perPage);
            page=Math.min(page,pages-1);
            for(int i=0;i<perPage&&page*perPage+i<choices.size();i++){
                var choice=choices.get(page*perPage+i);
                control(choice.label(),width/2-152+i%2*153,48+21*(i/2),151,()->send(choice.request()))
                    .active=!busy&&!choice.op().isEmpty();
            }
            if(pages>1){
                control("‹",width/2-96,height-22,46,()->{page--;drawButtons();}).active=page>0;
                control("›",width/2+50,height-22,46,()->{page++;drawButtons();}).active=page+1<pages;
            }
        }
        control("Назад",width/2-45,height-22,90,this::onClose);
    }
    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy){
        if(button==0&&width>=405&&x<width/2-152){yaw=(float)((yaw+dx*2.5)%360);return true;}
        return super.mouseDragged(x,y,button,dx,dy);
    }
    public void render(GuiGraphics g,int mx,int my,float tick){renderPanel(g,mx,my,tick);
        var look=Client.lookup(minecraft.getUser().getName());
        if(look!=null&&width>=405){
            MenuAvatar.draw(g,look,(width/2-152)/2,height/2-53,25,yaw,8);
            g.drawCenteredString(font,"Перетащи, чтобы повернуть",(width/2-152)/2,height/2+48,0xffb4d1c9);
        }
        g.drawCenteredString(font,message,width/2,height-34,0xffffff);}
}
