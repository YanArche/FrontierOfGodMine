package net.kdt.pojavlaunch;

import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.widget.*;
import org.json.*;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class WoidWatchScreens {
    private static final int MINT=0xff85edcc, PAPER=0xffedf5f1, MUTED=0xffb8d2cc;
    private final LauncherActivity activity;
    private final Dialog dialog;
    private final LinearLayout body, tabs;
    private final TextView status;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private int generation;
    private String address="";

    static void open(LauncherActivity activity){new WoidWatchScreens(activity);}
    private WoidWatchScreens(LauncherActivity activity){
        this.activity=activity;dialog=new Dialog(activity);
        LinearLayout root=column();root.setPadding(dp(16),dp(16),dp(16),dp(14));
        GradientDrawable surface=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff1b343a,0xff0c161d});
        surface.setCornerRadius(dp(18));root.setBackground(surface);
        root.addView(label("WoidWatch",24,MINT,true));
        HorizontalScrollView strip=new HorizontalScrollView(activity);strip.setHorizontalScrollBarEnabled(false);
        tabs=new LinearLayout(activity);strip.addView(tabs);root.addView(strip);
        ScrollView scroll=new ScrollView(activity);body=column();scroll.addView(body);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        status=label("",13,MUTED,false);root.addView(status);
        button(root,"Закрыть",false,dialog::dismiss);
        dialog.setContentView(root);dialog.setOnDismissListener(d->worker.shutdown());
        dialog.show();
        int screen=activity.getResources().getDisplayMetrics().heightPixels;
        dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        dialog.getWindow().setLayout(Math.min(dp(570),activity.getResources().getDisplayMetrics().widthPixels-dp(20)),Math.min(dp(670),screen-dp(36)));
        show(0);
    }
    private int dp(int n){return Math.round(n*activity.getResources().getDisplayMetrics().density);}
    private LinearLayout column(){LinearLayout layout=new LinearLayout(activity);layout.setOrientation(1);return layout;}
    private TextView label(String text,int size,int color,boolean bold){
        TextView view=new TextView(activity);view.setText(text);view.setTextSize(size);view.setTextColor(color);
        if(bold)view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setPadding(0,dp(8),0,dp(6));return view;
    }
    private void button(LinearLayout target,String text,boolean selected,Runnable action){
        Button button=new Button(activity);button.setAllCaps(false);button.setText(text);button.setTextColor(selected?0xff0a2019:PAPER);
        button.setBackgroundTintList(ColorStateList.valueOf(selected?MINT:0xff27434a));
        button.setOnClickListener(v->action.run());target.addView(button);
    }
    private EditText field(String hint,boolean password){
        EditText field=new EditText(activity);field.setSingleLine(true);field.setHint(hint);
        field.setTextColor(PAPER);field.setHintTextColor(MUTED);field.setBackgroundTintList(ColorStateList.valueOf(MINT));
        if(password)field.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        body.addView(field);return field;
    }
    private void show(int page){
        generation++;tabs.removeAllViews();body.removeAllViews();status.setText("");
        String[] names={"Аккаунт","Гардероб","Друзья","Сервер"};
        for(int i=0;i<names.length;i++){int next=i;button(tabs,names[i],i==page,()->show(next));}
        body.addView(label(names[page],21,PAPER,true));
        if(page==0)account();
        else if(page==1)load("/desktop/wardrobe",new JSONObject(),this::wardrobe);
        else if(page==2)load("/desktop/social",new JSONObject(),this::friends);
        else server();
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
        int expected=generation;status.setText("Синхронизация…");
        worker.execute(()->{
            try{
                JSONObject data=task.run();
                activity.runOnUiThread(()->{
                    if(!dialog.isShowing()||generation!=expected)return;
                    try{status.setText("");callback.result(data);}catch(Exception error){status.setText(error.getMessage());}
                });
            }catch(Exception error){
                activity.runOnUiThread(()->{if(dialog.isShowing()&&generation==expected)status.setText(error.getMessage()==null?"Служба недоступна.":error.getMessage());});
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
            if(apk.isEmpty()){status.setText("Новых обновлений нет.");return;}
            button(body,"Установить проверенное обновление",true,()->{
                if(!WoidWatchUpdates.install(activity,new java.io.File(apk)))
                    status.setText("Разрешите установку из WoidWatch и нажмите кнопку ещё раз.");
            });
            status.setText("Обновление готово к установке.");
        });
    }
    private void wardrobe(JSONObject data)throws Exception{
        body.removeAllViews();body.addView(label("Образ персонажа",21,PAPER,true));
        body.addView(label(data.optString("skin").isEmpty()?"Базовый скин · Стив":"Базовый скин · пользовательский",15,MUTED,false));
        if(!data.optString("skin").isEmpty()){
            byte[] png=android.util.Base64.decode(data.getString("skin"),android.util.Base64.DEFAULT);
            android.graphics.Bitmap skin=android.graphics.BitmapFactory.decodeByteArray(png,0,png.length);
            if(skin!=null&&skin.getWidth()==64&&skin.getHeight()==64){
                android.graphics.Bitmap preview=android.graphics.Bitmap.createBitmap(16,32,android.graphics.Bitmap.Config.ARGB_8888);
                android.graphics.Canvas canvas=new android.graphics.Canvas(preview);
                drawSkin(canvas,skin,8,8,8,8,4,0);
                drawSkin(canvas,skin,20,20,8,12,4,8);
                drawSkin(canvas,skin,44,20,4,12,0,8);
                drawSkin(canvas,skin,36,52,4,12,12,8);
                drawSkin(canvas,skin,4,20,4,12,4,20);
                drawSkin(canvas,skin,20,52,4,12,8,20);
                drawSkin(canvas,skin,40,8,8,8,4,0);
                drawSkin(canvas,skin,20,36,8,12,4,8);
                drawSkin(canvas,skin,44,36,4,12,0,8);
                drawSkin(canvas,skin,52,52,4,12,12,8);
                drawSkin(canvas,skin,4,36,4,12,4,20);
                drawSkin(canvas,skin,4,52,4,12,8,20);
                ImageView portrait=new ImageView(activity);
                portrait.setContentDescription("Примерка базового скина спереди");
                portrait.setImageBitmap(android.graphics.Bitmap.createScaledBitmap(preview,dp(72),dp(144),false));
                body.addView(portrait,new LinearLayout.LayoutParams(dp(72),dp(144)));
                skin.recycle();
                preview.recycle();
            }
        }
        button(body,"Загрузить базовый скин PNG",false,()->activity.woidwatchPickSkin(this));
        if(!data.optString("skin").isEmpty())
            button(body,"Вернуть Стива",false,()->load("/desktop/wardrobe",action("skin","skin",""),this::wardrobe));
        JSONObject catalog=data.getJSONObject("catalog");JSONArray owned=data.getJSONArray("owned");
        for(java.util.Iterator<String> keys=catalog.keys();keys.hasNext();){
            String id=keys.next();JSONArray item=catalog.getJSONArray(id);String slot=item.getString(0);
            boolean equipped=id.equals(data.optString(slot)),have=false;
            for(int i=0;i<owned.length();i++)if(id.equals(owned.getString(i)))have=true;
            String op=equipped?"remove":have?"equip":"claim";
            button(body,item.getString(1)+" · "+(equipped?"Снять":have?"Надеть":"Получить"),equipped,
                ()->load("/desktop/wardrobe",action(op,"item",equipped?slot:id),this::wardrobe));
        }
        JSONArray sets=data.getJSONArray("sets");
        for(String slot:new String[]{"1","2"}){
            button(body,"Сохранить комплект "+slot,false,()->load("/desktop/wardrobe",action("save","item",slot),this::wardrobe));
            for(int i=0;i<sets.length();i++)if(slot.equals(sets.getString(i)))
                button(body,"Надеть комплект "+slot,false,()->load("/desktop/wardrobe",action("load","item",slot),this::wardrobe));
        }
    }
    private static void drawSkin(android.graphics.Canvas canvas,android.graphics.Bitmap skin,
        int x,int y,int width,int height,int left,int top){
        canvas.drawBitmap(skin,new android.graphics.Rect(x,y,x+width,y+height),
            new android.graphics.Rect(left,top,left+width,top+height),null);
    }
    private void friends(JSONObject data)throws Exception{
        body.removeAllViews();body.addView(label("Друзья и приглашения",21,PAPER,true));
        EditText nick=field("Ник игрока",false);
        button(body,"Отправить заявку",true,()->social("request",nick.getText().toString().trim()));
        button(body,"Заблокировать",false,()->social("block",nick.getText().toString().trim()));
        groups(data,"friends","Друзья","Пригласить","invite","Удалить","remove");
        groups(data,"incoming","Входящие","Принять","accept","Отклонить","decline");
        groups(data,"outgoing","Исходящие","Отменить","cancel",null,null);
        groups(data,"invites","Приглашения","Открыть сервер","server","Скрыть","dismiss");
        groups(data,"sent","Отправленные","Отозвать","revoke",null,null);
        groups(data,"blocked","Блокировки","Разблокировать","unblock",null,null);
    }
    private void social(String op,String target){load("/desktop/social",action(op,"target",target),this::friends);}
    private void groups(JSONObject data,String key,String title,String action,String op,String extra,String other)throws Exception{
        JSONArray list=data.getJSONArray(key);if(list.length()==0)return;
        body.addView(label(title,15,MINT,true));
        for(int i=0;i<list.length();i++){
            String name=list.getString(i);body.addView(label(name,15,PAPER,true));
            button(body,action,false,()->{if(op.equals("server"))show(3);else social(op,name);});
            if(extra!=null)button(body,extra,false,()->social(other,name));
        }
    }
    private void server(){
        address="";
        TextView info=label("Проверяем адрес Frontier of God…",15,MUTED,false);body.addView(info);
        button(body,"Обновить адрес",false,()->show(3));
        button(body,"Скопировать адрес",false,()->{
            if(address.isEmpty()){status.setText("Адрес ещё не задан.");return;}
            ClipboardManager clipboard=(ClipboardManager)activity.getSystemService(Context.CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(ClipData.newPlainText("Frontier of God",address));status.setText("Адрес скопирован.");
        });
        perform(()->new JSONObject().put("address",WoidWatchApi.community(activity)),result->{
            address=result.getString("address");
            info.setText(address.isEmpty()?"Адрес сервера сообщества ещё не задан.":address);
            if(!address.isEmpty())button(body,"Войти на сервер Frontier",true,()->{
                if(!WoidWatchApi.hasSession(activity)){status.setText("Сначала войдите в WoidWatch.");return;}
                if(!WoidWatchSetup.selectReadyProfile(activity)){status.setText("Сначала подготовьте сборку Frontier.");return;}
                String server=address;
                dialog.dismiss();
                activity.woidwatchLaunchServer(server);
            });
        });
    }
}
