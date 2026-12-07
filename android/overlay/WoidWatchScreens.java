package net.kdt.pojavlaunch;

import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.widget.*;
import org.json.*;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class WoidWatchScreens {
    private static final int MINT=0xffbdffd9, PAPER=0xfff7effc, MUTED=0xffc0b5ca,
        BASE=0xff0d0b14, PANEL=0xff1a1626, LINE=0xff393047;
    private static final int ACCOUNT=0, WARDROBE=1, FRIENDS=2;
    private final LauncherActivity activity;
    private final Dialog dialog;
    private final WoidWatchUiMetrics sizes;
    private final LinearLayout body, tabs;
    private final TextView status;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private int generation;
    private WoidWatchAvatarView avatar;

    static void open(LauncherActivity activity){new WoidWatchScreens(activity,ACCOUNT);}
    public static void openWardrobe(LauncherActivity activity){new WoidWatchScreens(activity,WARDROBE);}
    public static void openFriends(LauncherActivity activity){new WoidWatchScreens(activity,FRIENDS);}
    private WoidWatchScreens(LauncherActivity activity,int initialPage){
        this.activity=activity;dialog=new Dialog(activity);
        android.content.res.Configuration config=activity.getResources().getConfiguration();
        sizes=WoidWatchUiMetrics.forWindowHeight(config.screenHeightDp);
        int inset=sizes.dialogInset();
        LinearLayout root=column();root.setPadding(dp(inset),dp(inset),dp(inset),dp(inset));
        root.setBackground(surface(BASE,LINE,22));
        TextView heading=label("WOIDWATCH",14,MINT,true);
        heading.setLetterSpacing(.11f);root.addView(heading);
        HorizontalScrollView strip=new HorizontalScrollView(activity);strip.setHorizontalScrollBarEnabled(false);
        tabs=new LinearLayout(activity);strip.addView(tabs);root.addView(strip);
        ScrollView scroll=new ScrollView(activity);body=column();
        scroll.setFillViewport(true);body.setPadding(0,dp(6),0,dp(8));scroll.addView(body);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        status=label("",13,MUTED,false);status.setVisibility(View.GONE);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        root.addView(status);
        button(root,"Закрыть",false,dialog::dismiss);
        dialog.setContentView(root);dialog.setOnDismissListener(d->worker.shutdown());
        dialog.show();
        android.util.DisplayMetrics display=activity.getResources().getDisplayMetrics();
        int width=config.screenWidthDp>0?dp(config.screenWidthDp):display.widthPixels;
        int height=config.screenHeightDp>0?dp(config.screenHeightDp):display.heightPixels;
        dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        dialog.getWindow().setLayout(Math.min(dp(520),width-dp(16)),Math.min(dp(sizes.dialogMaxHeight),height-dp(12)));
        show(initialPage);
    }
    private int dp(int n){return Math.round(n*activity.getResources().getDisplayMetrics().density);}
    private LinearLayout column(){LinearLayout layout=new LinearLayout(activity);layout.setOrientation(1);return layout;}
    private TextView label(String text,int size,int color,boolean bold){
        TextView view=new TextView(activity);view.setText(text);view.setTextSize(sizes.detailText(size));view.setTextColor(color);
        if(bold)view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setPadding(0,dp(8),0,dp(6));return view;
    }
    private GradientDrawable surface(int fill,int outline,int radius){
        GradientDrawable shape=new GradientDrawable();shape.setColor(fill);shape.setCornerRadius(dp(radius));
        if(outline!=0)shape.setStroke(dp(1),outline);return shape;
    }
    private void button(LinearLayout target,String text,boolean selected,Runnable action){
        Button button=new Button(activity);button.setAllCaps(false);button.setText(text);
        button.setTextColor(selected?0xff152019:PAPER);button.setTextSize(sizes.secondaryText);
        button.setMinHeight(dp(sizes.secondaryHeight));button.setMinimumHeight(dp(sizes.secondaryHeight));button.setMinWidth(0);
        button.setStateListAnimator(null);button.setBackgroundTintList(null);
        button.setPadding(dp(9),dp(8),dp(9),dp(8));
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(selected?0x2a132219:0x26bdffd9),
            surface(selected?MINT:PANEL,selected?0:LINE,13),surface(Color.WHITE,0,13)));
        button.setOnClickListener(v->action.run());
        boolean row=target.getOrientation()==LinearLayout.HORIZONTAL;
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(row?-2:-1,-2);
        if(row)lp.setMarginEnd(dp(6));else lp.bottomMargin=dp(6);
        target.addView(button,lp);
    }
    private EditText field(String hint,boolean password){
        EditText field=new EditText(activity);field.setSingleLine(true);field.setHint(hint);
        field.setTextSize(sizes.detailText(16));field.setMinHeight(dp(sizes.secondaryHeight));
        field.setTextColor(PAPER);field.setHintTextColor(MUTED);field.setBackgroundTintList(ColorStateList.valueOf(MINT));
        if(password)field.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        body.addView(field);return field;
    }
    private void setStatus(CharSequence message){
        status.setText(message);
        status.setVisibility(message==null||message.length()==0?View.GONE:View.VISIBLE);
    }
    private void show(int page){
        generation++;tabs.removeAllViews();body.removeAllViews();setStatus("");
        String[] names={"Аккаунт","Гардероб","Друзья"};
        for(int i=0;i<names.length;i++){int next=i;button(tabs,names[i],i==page,()->show(next));}
        body.addView(label(names[page],26,PAPER,true));
        if(page==ACCOUNT)account();
        else if(page==WARDROBE)load("/desktop/wardrobe",new JSONObject(),this::wardrobe);
        else if(page==FRIENDS)load("/desktop/social",new JSONObject(),this::friends);
    }
    private interface Work {JSONObject run()throws Exception;}
    private interface Done {void result(JSONObject data)throws Exception;}
    void importSkin(android.net.Uri uri){
        if(uri==null||!dialog.isShowing())return;
        perform(()->{
            String token=WoidWatchApi.token(activity);
            if(token.isEmpty())throw new IOException("Сначала войдите в аккаунт WoidWatch.");
            byte[] png;
            try(java.io.InputStream input=activity.getContentResolver().openInputStream(uri);
                java.io.ByteArrayOutputStream bytes=new java.io.ByteArrayOutputStream()){
                if(input==null)throw new IOException("Не удалось открыть файл.");
                byte[] buffer=new byte[4096];
                for(int n;(n=input.read(buffer))!=-1;){
                    if(bytes.size()+n>36000)throw new IOException("Выберите PNG размером до 36 000 байт.");
                    bytes.write(buffer,0,n);
                }
                png=bytes.toByteArray();
            }
            android.graphics.BitmapFactory.Options bounds=new android.graphics.BitmapFactory.Options();
            bounds.inJustDecodeBounds=true;
            android.graphics.BitmapFactory.decodeByteArray(png,0,png.length,bounds);
            if(!"image/png".equals(bounds.outMimeType)||bounds.outWidth!=64||bounds.outHeight!=64)
                throw new IOException("Нужен скин PNG 64 × 64.");
            String skin=android.util.Base64.encodeToString(png,android.util.Base64.NO_WRAP);
            return WoidWatchApi.request("/desktop/wardrobe",action("skin","skin",skin),token);
        },this::wardrobe);
    }
    private void perform(Work task,Done callback){
        int expected=generation;setStatus("Синхронизация…");
        worker.execute(()->{
            try{
                JSONObject data=task.run();
                activity.runOnUiThread(()->{
                    if(!dialog.isShowing()||generation!=expected)return;
                    try{setStatus("");callback.result(data);}catch(Exception error){setStatus(error.getMessage());}
                });
            }catch(Exception error){
                activity.runOnUiThread(()->{if(dialog.isShowing()&&generation==expected)setStatus(error.getMessage()==null?"Служба недоступна.":error.getMessage());});
            }
        });
    }
    private JSONObject action(String op,String key,String value){
        try{return new JSONObject().put("op",op).put(key,value);}catch(JSONException error){throw new IllegalStateException(error);}
    }
    private void load(String path,JSONObject body,Done callback){
        perform(()->{
            String token=WoidWatchApi.token(activity);
            if(token.isEmpty())throw new IOException("Сначала войдите в аккаунт WoidWatch.");
            return WoidWatchApi.request(path,body,token);
        },callback);
    }
    private void account(){
        body.addView(label("Один аккаунт для игры, друзей и гардероба.",15,MUTED,false));
        TextView identity=label("",15,MINT,true);body.addView(identity);
        EditText nick=field("Ник WoidWatch",false), password=field("Пароль",true), invite=field("Приглашение для регистрации",false);
        button(body,"Войти",true,()->authenticate(nick,password,invite,false));
        button(body,"Зарегистрироваться",false,()->authenticate(nick,password,invite,true));
        button(body,"Проверить обновление WoidWatch",false,this::update);
        button(body,"Выйти",false,()->perform(()->{
            String token=WoidWatchApi.token(activity);
            try{if(!token.isEmpty())WoidWatchApi.request("/desktop/logout",new JSONObject(),token);}
            finally{WoidWatchApi.clear(activity);}
            return new JSONObject();
        },data->show(0)));
        perform(()->{
            String token=WoidWatchApi.token(activity);
            return token.isEmpty()?new JSONObject():WoidWatchApi.request("/me",null,token);
        },me->identity.setText(me.has("name")?"Вход выполнен · "+me.getString("name"):"Войдите или зарегистрируйтесь по приглашению."));
    }
    private void authenticate(EditText nick,EditText password,EditText invite,boolean register){
        String name=nick.getText().toString().trim(), secret=password.getText().toString(), code=invite.getText().toString().trim();
        password.setText("");
        perform(()->{
            JSONObject data=WoidWatchApi.request(register?"/desktop/register":"/desktop/login",
                new JSONObject().put("name",name).put("password",secret).put("invite",code),"");
            WoidWatchApi.save(activity,data.getString("token"));return data;
        },data->show(0));
    }
    private void update(){
        perform(()->{
            java.io.File file=WoidWatchUpdates.stage(activity);
            return new JSONObject().put("apk",file==null?"":file.getAbsolutePath());
        },result->{
            String apk=result.getString("apk");
            if(apk.isEmpty()){setStatus("Новых обновлений нет.");return;}
            button(body,"Установить проверенное обновление",true,()->{
                if(!WoidWatchUpdates.install(activity,new java.io.File(apk)))
                    setStatus("Разрешите установку из WoidWatch и нажмите кнопку ещё раз.");
            });
            setStatus("Обновление готово к установке.");
        });
    }
    private void wardrobe(JSONObject data)throws Exception{
        body.removeAllViews();
        body.addView(label("ПЕРСОНАЖ",11,MINT,true));
        body.addView(label("Гардероб",28,PAPER,true));
        boolean custom=!data.optString("skin").isEmpty();
        avatar=null;
        if(custom){
            byte[] png=android.util.Base64.decode(data.getString("skin"),android.util.Base64.DEFAULT);
            android.graphics.Bitmap skin=android.graphics.BitmapFactory.decodeByteArray(png,0,png.length);
            if(skin!=null&&skin.getWidth()==64&&skin.getHeight()==64)
                avatar=new WoidWatchAvatarView(activity,skin);
        }
        final WoidWatchAvatarView model=avatar;
        final android.graphics.Bitmap equippedCape=capeArt(data.optString("cape"));
        final TextView previewBanner=label("Надетый образ",13,MINT,true);
        if(model!=null){
            body.addView(label("Поверни модель, чтобы осмотреть образ со всех сторон.",14,MUTED,false));
            body.addView(model,new LinearLayout.LayoutParams(-1,dp(sizes.previewHeight)));
            model.showCape(equippedCape,false);
            LinearLayout angles=new LinearLayout(activity);
            angles.setGravity(Gravity.CENTER_HORIZONTAL);
            button(angles,"Спереди",false,()->model.turn(false));
            button(angles,"Со спины",false,()->model.turn(true));
            body.addView(angles);
            body.addView(previewBanner);
        }else{
            body.addView(label(custom?"Не удалось открыть скин.":"Базовый скин · Стив",14,MUTED,false));
        }
        LinearLayout skinCard=column();
        skinCard.setPadding(dp(12),dp(8),dp(12),dp(6));
        skinCard.setBackground(surface(PANEL,LINE,17));
        if(model!=null)skinCard.addView(label("Модель · "+(model.hasSlimArms()?"Slim":"Classic"),13,MUTED,false));
        button(skinCard,"Загрузить свой скин PNG",false,()->activity.woidwatchPickSkin(this));
        if(custom)button(skinCard,"Вернуть Стива",false,
            ()->load("/desktop/wardrobe",action("skin","skin",""),this::wardrobe));
        body.addView(skinCard);
        body.addView(label("Мои вещи",20,PAPER,true));
        JSONObject catalog=data.getJSONObject("catalog");JSONArray owned=data.getJSONArray("owned");
        java.util.List<String> ownedIds=new java.util.ArrayList<>();
        java.util.List<String> capePreviews=new java.util.ArrayList<>();
        for(java.util.Iterator<String> keys=catalog.keys();keys.hasNext();){
            String id=keys.next();JSONArray item=catalog.getJSONArray(id);String slot=item.getString(0);
            boolean have=false;
            for(int i=0;i<owned.length();i++)if(id.equals(owned.getString(i)))have=true;
            if(have)ownedIds.add(id);
            if("cape".equals(slot)&&model!=null&&id.matches("cape_[1-4]"))capePreviews.add(id);
        }
        if(ownedIds.isEmpty())body.addView(label("В гардеробе пока нет предметов.",14,MUTED,false));
        java.util.Collections.sort(ownedIds);
        java.util.Collections.sort(capePreviews);
        for(String id:ownedIds){
            JSONArray item=catalog.getJSONArray(id);String slot=item.getString(0);
            boolean equipped=id.equals(data.optString(slot));
            button(body,item.getString(1)+" · "+(equipped?"Надето · снять":"Надеть"),equipped,
                ()->load("/desktop/wardrobe",action(equipped?"remove":"equip","item",equipped?slot:id),this::wardrobe));
        }
        if(!capePreviews.isEmpty()){
            body.addView(label("Примерка плащей",18,PAPER,true));
            body.addView(label("Примерка не меняет снаряжение и не списывает монеты.",13,MUTED,false));
            for(String id:capePreviews){
                String name=catalog.getJSONArray(id).getString(1);
                button(body,name,false,()->{
                    android.graphics.Bitmap image=capeArt(id);
                    if(image!=null){
                        model.showCape(image,true);
                        previewBanner.setText("Примерка · "+name);
                        model.requestRectangleOnScreen(new android.graphics.Rect(0,0,model.getWidth(),model.getHeight()),false);
                    }
                });
            }
            button(body,"Вернуть надетый образ",false,()->{
                model.showCape(equippedCape,true);
                previewBanner.setText("Надетый образ");
                model.requestRectangleOnScreen(new android.graphics.Rect(0,0,model.getWidth(),model.getHeight()),false);
            });
        }
        JSONArray sets=data.getJSONArray("sets");
        body.addView(label("Комплекты",18,PAPER,true));
        for(String slot:new String[]{"1","2"}){
            button(body,"Сохранить комплект "+slot,false,()->load("/desktop/wardrobe",action("save","item",slot),this::wardrobe));
            for(int i=0;i<sets.length();i++)if(slot.equals(sets.getString(i)))
                button(body,"Надеть комплект "+slot,false,()->load("/desktop/wardrobe",action("load","item",slot),this::wardrobe));
        }
    }
    private android.graphics.Bitmap capeArt(String id){
        if(!id.matches("cape_[1-4]"))return null;
        try(java.io.InputStream in=activity.getAssets().open("woidwatch/"+id+".png")){
            return android.graphics.BitmapFactory.decodeStream(in);
        }catch(IOException unavailable){return null;}
    }
    private void friends(JSONObject data)throws Exception{
        body.removeAllViews();
        body.addView(label("СООБЩЕСТВО",11,MINT,true));
        body.addView(label("Друзья",28,PAPER,true));
        body.addView(label("Друзья и приглашения Frontier.",14,MUTED,false));
        EditText nick=field("Ник игрока",false);
        button(body,"Отправить заявку",true,()->social("request",nick.getText().toString().trim()));
        button(body,"Заблокировать",false,()->social("block",nick.getText().toString().trim()));
        groups(data,"friends","Друзья","Пригласить","invite","Удалить","remove");
        groups(data,"incoming","Входящие","Принять","accept","Отклонить","decline");
        groups(data,"outgoing","Исходящие","Отменить","cancel",null,null);
        groups(data,"invites","Приглашения","Играть на Frontier","join","Скрыть","dismiss");
        groups(data,"sent","Отправленные","Отозвать","revoke",null,null);
        groups(data,"blocked","Блокировки","Разблокировать","unblock",null,null);
    }
    private void social(String op,String target){load("/desktop/social",action(op,"target",target),this::friends);}
    private void groups(JSONObject data,String key,String title,String action,String op,String extra,String other)throws Exception{
        JSONArray list=data.getJSONArray(key);if(list.length()==0)return;
        body.addView(label(title,15,MINT,true));
        for(int i=0;i<list.length();i++){
            String name=list.getString(i);body.addView(label(name,15,PAPER,true));
            button(body,action,false,()->{if(op.equals("join")){dialog.dismiss();activity.woidPrimary();}else social(op,name);});
            if(extra!=null)button(body,extra,false,()->social(other,name));
        }
    }
}
