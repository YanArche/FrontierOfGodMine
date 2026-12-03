package ww;

import com.google.gson.JsonObject;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import java.util.ArrayList;
import java.util.Map;

final class Closet extends Hub {
    private record Preview(int width,int height){}
    private static final Preview CAPE=new Preview(10,16);
    private static final Map<String,Preview> PREVIEWS=Map.of(
        "hood",new Preview(92,64),"mushroom",new Preview(92,68),"top_hat",new Preview(86,92),
        "cape_1",CAPE,"cape_2",CAPE,"cape_3",CAPE,"cape_4",CAPE);
    private record Tile(Choice choice,int x,int y,int width){}
    private final List<Tile> tiles=new ArrayList<>();
    private static final List<String> FILTERS=List.of("Все","Шапки","Плащи","Броши","Титулы");
    private static final List<String> SLOTS=List.of("","hat","cape","accessory","title");
    private float yaw=-20, targetYaw=-20;
    private boolean shop,busy,dragging;
    private int page,filter,previewLeft,listLeft,listWidth;
    private JsonObject state;
    private Choice selected;
    private String message="",balance="Монеты: …";
    private boolean readingBalance,balanceStale;
    private long balanceRevision;

    private boolean showBalance(JsonObject result){
        if(result==null||!result.has("balance")||!result.get("balance").isJsonPrimitive()
            ||!result.getAsJsonPrimitive("balance").isNumber())return false;
        try{
            balance="Монеты: "+result.get("balance").getAsBigDecimal().longValueExact();
            balanceRevision++;
            return true;
        }catch(ArithmeticException invalid){return false;}
    }

    void refreshBalance(){
        if(readingBalance){balanceStale=true;return;}
        readingBalance=true;
        long revision=balanceRevision;
        Client.api("/desktop/coins/history",new JsonObject()).whenComplete((result,error)->minecraft.execute(()->{
            readingBalance=false;
            if(revision==balanceRevision&&(error!=null||!showBalance(result)))
                balance="Баланс недоступен";
            if(balanceStale){balanceStale=false;refreshBalance();}
        }));
    }

    Closet(Screen parent){super(parent,"Гардероб WoidWatch");}

    @Override protected void init(){
        if(state==null&&!busy)send(new JsonObject());
        else {drawButtons();refreshBalance();}
    }

    private void send(JsonObject body){
        if(busy)return;
        String operation=body.has("op")?body.get("op").getAsString():"view";
        busy=true;
        message="Синхронизация…";
        drawButtons();
        Client.api("/desktop/wardrobe",body).whenComplete((result,error)->
            net.minecraft.client.Minecraft.getInstance().execute(()->{
                busy=false;
                if(error==null){
                    state=result;
                    message=operation.equals("buy")?"Куплено. Можно надеть.":"";
                    if(!showBalance(result))refreshBalance();
                    selected=null;
                    Client.next.remove(minecraft.getUser().getName());
                }else{
                    if(state==null)refreshBalance();
                    var cause=error.getCause()==null?error:error.getCause();
                    message=cause.getMessage()!=null&&cause.getMessage().contains("HTTP 422")
                        ?"Недостаточно монет.":"Действие не выполнено.";
                }
                if(minecraft.screen==this)drawButtons();
            }));
    }

    private Button control(String label,int x,int y,int w,boolean selected,Runnable action){
        return addRenderableWidget(Hub.button(label,x,y,w,selected,action));
    }

    private void drawButtons(){
        clearWidgets();
        tiles.clear();
        int panelWidth=Math.min(510,width-16);
        previewLeft=(width-panelWidth)/2;
        int previewWidth=Math.max(78,panelWidth/3);
        listLeft=previewLeft+previewWidth+10;
        listWidth=panelWidth-previewWidth-10;
        int half=(listWidth-4)/2;
        int promoWidth=Math.min(84,half);
        control("Промокод",listLeft+listWidth-promoWidth,70,promoWidth,false,()->minecraft.setScreen(new Wallet(this)));
        control("Инвентарь",listLeft,26,half,!shop,()->switchMode(false));
        control("Магазин",listLeft+half+4,26,listWidth-half-4,shop,()->switchMode(true));
        int filterWidth=(listWidth-8)/FILTERS.size();
        for(int i=0;i<FILTERS.size();i++){
            int index=i;
            control(FILTERS.get(i),listLeft+i*(filterWidth+2),48,filterWidth,filter==i,()->{
                filter=index;page=0;selected=null;drawButtons();
            });
        }
        if(state!=null){
            var choices=Choice.rows(state,shop).stream().filter(row->filter==0||slot(row).equals(SLOTS.get(filter))).toList();
            int columns=listWidth>=224?3:2;
            int tileWidth=(listWidth-(columns-1)*4)/columns;
            int perPage=columns*Math.max(1,(height-138)/51);
            int pages=Math.max(1,(choices.size()+perPage-1)/perPage);
            page=Math.min(page,pages-1);
            for(int i=0;i<perPage&&page*perPage+i<choices.size();i++){
                var choice=choices.get(page*perPage+i);
                int x=listLeft+(i%columns)*(tileWidth+4),y=92+51*(i/columns);
                var tile=addRenderableWidget(Hub.button(choice.label(),x,y,tileWidth,choice.equals(selected),false,()->{
                    selected=choice;drawButtons();
                }));
                tile.setHeight(47);
                tile.setTooltip(Tooltip.create(Component.literal(choice.label())));
                tiles.add(new Tile(choice,x,y,tileWidth));
            }
            if(pages>1){
                control("‹",listLeft,height-47,26,false,()->{page--;drawButtons();}).active=page>0;
                control("›",listLeft+28,height-47,26,false,()->{page++;drawButtons();}).active=page+1<pages;
            }
            if(selected!=null&&!selected.op().isEmpty()){
                String action=switch(selected.op()){
                    case "claim"->"Получить";
                    case "buy"->"Купить · "+selected.price()+" мон.";
                    case "equip"->"Надеть";
                    case "remove"->"Снять";
                    case "save"->"Сохранить";
                    default->"Применить";
                };
                control(action,listLeft+listWidth-86,height-47,86,true,()->send(selected.request())).active=!busy;
            }
        }
        control("Назад",previewLeft,height-24,84,false,this::onClose);
    }

    private void switchMode(boolean store){
        shop=store;page=0;selected=null;drawButtons();
    }

    private String slot(Choice row){
        if(row.op().equals("remove"))return row.item();
        var catalog=state.getAsJsonObject("catalog");
        return catalog.has(row.item())?catalog.getAsJsonArray(row.item()).get(0).getAsString():"";
    }

    private Client.Look preview(){
        var current=Client.lookup(minecraft.getUser().getName());
        if(current==null)current=new Client.Look(Client.steve,"","","","",false);
        if(state==null)return current;
        String hat=state.get("hat").getAsString(),cape=state.get("cape").getAsString(),pin=state.get("accessory").getAsString();
        if(selected!=null){
            String item=selected.op().equals("remove")?"":selected.item();
            switch(slot(selected)){
                case "hat"->hat=item;
                case "cape"->cape=item;
                case "accessory"->pin=item;
            }
        }
        return new Client.Look(current.skin(),current.title(),pin,hat,cape,current.slim());
    }

    @Override public boolean mouseClicked(double x,double y,int button){
        if(button==0&&x>=previewLeft&&x<listLeft-7&&y>=26&&y<height-50){dragging=true;return true;}
        return super.mouseClicked(x,y,button);
    }
    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy){
        if(button==0&&dragging){targetYaw+=(float)(dx*2.2);return true;}
        return super.mouseDragged(x,y,button,dx,dy);
    }
    @Override public boolean mouseReleased(double x,double y,int button){
        if(button==0&&dragging){dragging=false;return true;}
        return super.mouseReleased(x,y,button);
    }

    private String fit(String label,int width){
        return font.width(label)<=width?label:font.plainSubstrByWidth(label,Math.max(0,width-font.width("…")))+"…";
    }

    @Override public void render(GuiGraphics g,int mx,int my,float tick){
        renderPanel(g,mx,my,tick);
        for(var tile:tiles){
            boolean active=tile.choice().equals(selected);
            int x=tile.x(),y=tile.y(),w=tile.width();
            g.fill(x+2,y+2,x+w-2,y+45,active?0xff28564f:0xff162d34);
            String icon=tile.choice().icon();
            var preview=PREVIEWS.get(icon);
            if(preview!=null){
                var image=ResourceLocation.fromNamespaceAndPath("woidwatch_wardrobe","textures/wearables/"+icon+".png");
                float scale=20f/Math.max(preview.width(),preview.height());
                int dw=Math.max(1,Math.round(preview.width()*scale));
                int dh=Math.max(1,Math.round(preview.height()*scale));
                g.blit(image,x+(w-dw)/2,y+4+(20-dh)/2,dw,dh,
                    0f,0f,preview.width(),preview.height(),preview.width(),preview.height());
            }else{
                var item=slot(tile.choice()).equals("accessory")?net.minecraft.world.item.Items.AMETHYST_SHARD
                    :net.minecraft.world.item.Items.NAME_TAG;
                g.renderItem(new net.minecraft.world.item.ItemStack(item),x+(w-16)/2,y+5);
            }
            String label=tile.choice().label().split(" · ",2)[0];
            g.drawCenteredString(font,fit(label,w-8),x+w/2,y+26,0xffe5f2ef);
            if(shop){
                String detail=tile.choice().op().equals("equip")?"В наличии":
                    tile.choice().price()==0?"Бесплатно":tile.choice().price()+" мон.";
                g.drawCenteredString(font,font.plainSubstrByWidth(detail,w-8),x+w/2,y+36,0xffe9c98e);
            }
        }
        int chipWidth=Math.min(listWidth/2,listWidth-4);
        g.fill(listLeft,70,listLeft+chipWidth,88,0xffbb9855);
        g.fill(listLeft+1,71,listLeft+chipWidth-1,87,0xff312413);
        g.drawString(font,fit(balance,chipWidth-10),listLeft+5,75,0xffffe39b);
        int split=listLeft-8;
        g.fillGradient(previewLeft,26,split,height-49,0xff183841,0xff0c1d25);
        int cx=(previewLeft+split)/2;
        g.drawCenteredString(font,"Персонаж",cx,34,0xff86e2c9);
        g.drawCenteredString(font,"Поворот мышью",cx,height-63,0xffb4d1c9);
        yaw+=(targetYaw-yaw)*.27f;
        int scale=Math.clamp((height-114)/5,8,42);
        g.enableScissor(previewLeft,45,split,height-68);
        try{
            MenuAvatar.draw(g,preview(),cx,(height-23)/2-2*scale,scale,yaw,8);
        }finally{
            g.disableScissor();
        }
        if(!message.isBlank())g.drawCenteredString(font,font.plainSubstrByWidth(message,listWidth),(listLeft+listLeft+listWidth)/2,height-17,0xffb4d1c9);
    }
}
