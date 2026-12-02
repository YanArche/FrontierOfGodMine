package ww;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

final class FriendConversation extends Hub {
    private final String friend;
    private List<FormattedCharSequence> lines=List.of();
    private EditBox input;
    private Button send,refresh;
    private int offset;
    private boolean busy,loaded;
    private String status="";

    FriendConversation(Screen previous,String friend){
        super(previous,"Переписка · "+friend);
        this.friend=friend;
    }

    @Override protected void init(){
        int left=Math.max(8,width/2-148), available=Math.min(width-16,296);
        String draft=input==null?"":input.getValue();
        input=new EditBox(font,left,height-54,available-77,18,Component.literal("Сообщение"));
        input.setMaxLength(500);input.setValue(draft);input.setHint(Component.literal("Сообщение"));
        addRenderableWidget(input);
        send=addRenderableWidget(button("Отправить",left+available-73,height-54,73,()->request(true)));
        refresh=addRenderableWidget(button("Обновить",left,height-24,82,()->request(false)));
        addRenderableWidget(button("Назад",left+available-82,height-24,82,this::onClose));
        send.active=refresh.active=!busy;
        if(!loaded&&!busy)request(false);
    }

    private void request(boolean posting){
        if(busy)return;
        String text=input.getValue().strip();
        if(posting&&text.isEmpty())return;
        var body=new JsonObject();body.addProperty("op",posting?"message":"messages");body.addProperty("target",friend);
        if(posting)body.addProperty("body",text);
        busy=true;send.active=refresh.active=false;
        Client.api("/desktop/social",body).whenComplete((result,error)->minecraft.execute(()->{
            busy=false;send.active=refresh.active=true;
            if(error!=null){status="Переписка недоступна.";return;}
            var next=new ArrayList<FormattedCharSequence>();
            for(var entry:result.getAsJsonArray("messages")){
                var item=entry.getAsJsonObject();
                next.addAll(font.split(Component.literal(item.get("sender").getAsString()+" · "+item.get("body").getAsString()),Math.min(width-20,296)));
            }
            lines=next;offset=0;loaded=true;status=lines.isEmpty()?"Сообщений пока нет.":"";
            if(posting&&input.getValue().strip().equals(text))input.setValue("");
        }));
    }

    private int visibleLines(){return Math.max(1,(height-100)/11);}

    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical){
        if(y>=28&&y<height-70){
            offset=Math.clamp(offset+(int)Math.signum(vertical)*3,0,Math.max(0,lines.size()-visibleLines()));
            return true;
        }
        return super.mouseScrolled(x,y,horizontal,vertical);
    }

    @Override public void render(GuiGraphics graphics,int mx,int my,float tick){
        renderPanel(graphics,mx,my,tick);
        int end=lines.size()-offset,start=Math.max(0,end-visibleLines());
        for(int i=start;i<end;i++)
            graphics.drawString(font,lines.get(i),Math.max(8,width/2-148),29+(i-start)*11,0xffe5f2ef);
        graphics.drawCenteredString(font,busy?"Синхронизация…":status,width/2,height-68,0xffb7d5d0);
    }
}
