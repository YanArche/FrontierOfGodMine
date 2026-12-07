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
    private final LinearLayout body, tabs, subhead, footer;
    private final ScrollView scroll;
    private final java.util.Map<String,String> chatDrafts=new java.util.HashMap<>();
    private final TextView status;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final java.util.Set<String> chatSends=new java.util.HashSet<>();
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
        subhead=column();root.addView(subhead);
        scroll=new ScrollView(activity);body=column();
        scroll.setFillViewport(true);body.setPadding(0,dp(6),0,dp(8));scroll.addView(body);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        footer=column();root.addView(footer);
        status=label("",13,MUTED,false);status.setVisibility(View.GONE);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        root.addView(status);
        button(root,"Закрыть",false,dialog::dismiss);
        dialog.setContentView(root);dialog.setOnDismissListener(d->worker.shutdown());
        dialog.show();
        android.util.DisplayMetrics display=activity.getResources().getDisplayMetrics();
        int width=config.screenWidthDp>0?dp(config.screenWidthDp):display.widthPixels;
        int height=config.screenHeightDp>0?dp(config.screenHeightDp):display.heightPixels;
        dialog.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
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
    private Button button(LinearLayout target,String text,boolean selected,Runnable action){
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
        target.addView(button,lp);return button;
    }
    private EditText newField(String hint,boolean password){
        EditText field=new EditText(activity);field.setSingleLine(true);field.setHint(hint);
        field.setTextSize(sizes.detailText(16));field.setMinHeight(dp(sizes.secondaryHeight));
        field.setTextColor(PAPER);field.setHintTextColor(MUTED);field.setBackgroundTintList(ColorStateList.valueOf(MINT));
        if(password)field.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        return field;
    }
    private EditText field(String hint,boolean password){EditText field=newField(hint,password);body.addView(field);return field;
    }
    private void setStatus(CharSequence message){
        status.setText(message);
        status.setVisibility(message==null||message.length()==0?View.GONE:View.VISIBLE);
    }
    private void show(int page){
        generation++;tabs.removeAllViews();tabs.setVisibility(View.VISIBLE);body.removeAllViews();
        footer.removeAllViews();subhead.removeAllViews();scroll.scrollTo(0,0);setStatus("");
        String[] names={"Аккаунт","Гардероб","Друзья"};
        for(int i=0;i<names.length;i++){int next=i;button(tabs,names[i],i==page,()->show(next));}
        body.addView(label(names[page],26,PAPER,true));
        if(page==ACCOUNT)account();
        else if(page==WARDROBE)load("/desktop/wardrobe",new JSONObject(),this::wardrobe);
        else if(page==FRIENDS)load(WoidWatchSocial.ROUTE,new JSONObject(),this::friends);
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
    private void perform(Work task,Done callback){perform(task,callback,()->{});}
    private void perform(Work task,Done callback,Runnable failed){
        int expected=generation;setStatus("Синхронизация…");
        worker.execute(()->{
            try{
                JSONObject data=task.run();
                activity.runOnUiThread(()->{
                    if(!dialog.isShowing()||generation!=expected)return;
                    try{setStatus("");callback.result(data);}catch(Exception error){failed.run();setStatus(error.getMessage());}
                });
            }catch(Exception error){
                activity.runOnUiThread(()->{if(dialog.isShowing()&&generation==expected){failed.run();setStatus(error.getMessage()==null?"Служба недоступна.":error.getMessage());}});
            }
        });
    }
    private JSONObject action(String op,String key,String value){
        try{return new JSONObject().put("op",op).put(key,value);}catch(JSONException error){throw new IllegalStateException(error);}
    }
    private void load(String path,JSONObject body,Done callback){load(path,body,callback,()->{});}
    private void load(String path,JSONObject body,Done callback,Runnable failed){
        perform(()->{
            String token=WoidWatchApi.token(activity);
            if(token.isEmpty())throw new IOException("Сначала войдите в аккаунт WoidWatch.");
            return WoidWatchApi.request(path,body,token);
        },callback,failed);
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
        JSONArray list=data.getJSONArray("friends");
        if(list.length()==0)body.addView(label("Друзей пока нет. Добавь по нику WoidWatch.",14,MUTED,false));
        for(int i=0;i<list.length();i++){
            String name=list.getString(i);
            if(!WoidWatchSocial.validName(name))continue;
            LinearLayout panel=socialCard();body.addView(panel,socialCardParams());
            panel.addView(label(name,19,PAPER,true));
            LinearLayout row=new LinearLayout(activity);
            fillAction(row,"Профиль",false,()->friendProfile(name));
            fillAction(row,"Чат",true,()->chat(name));
            panel.addView(row);
        }
        body.addView(label("Добавить друга",17,PAPER,true));
        EditText nick=field("Ник WoidWatch",false);
        LinearLayout row=new LinearLayout(activity);
        fillAction(row,"Отправить заявку",true,()->social("request",nick.getText().toString().trim()));
        fillAction(row,"Обновить",false,()->show(FRIENDS));
        body.addView(row);
        groups(data,"incoming","Входящие","Принять","accept","Отклонить","decline");
        groups(data,"outgoing","Исходящие","Отменить","cancel",null,null);
        groups(data,"invites","Приглашения","Играть на Frontier","join","Скрыть","dismiss");
        groups(data,"sent","Отправленные","Отозвать","revoke",null,null);
        groups(data,"blocked","Блокировки","Разблокировать","unblock",null,null);
    }
    private void social(String op,String target){
        if(!WoidWatchSocial.validName(target)){setStatus("Введите ник WoidWatch из 3–16 символов.");return;}
        load(WoidWatchSocial.ROUTE,action(op,"target",target),data->showFriends(data));
    }
    private void showFriends(JSONObject data)throws Exception{
        generation++;footer.removeAllViews();subhead.removeAllViews();tabs.setVisibility(View.VISIBLE);
        setStatus("");friends(data);scroll.scrollTo(0,0);
    }
    private void socialSubpage(String name,String title,Runnable back){
        generation++;footer.removeAllViews();subhead.removeAllViews();body.removeAllViews();tabs.setVisibility(View.GONE);
        setStatus("");scroll.scrollTo(0,0);
        LinearLayout top=new LinearLayout(activity);
        button(top,"← Друзья",false,back);
        TextView heading=label(title+" · "+name,18,PAPER,true);
        top.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
        subhead.addView(top);
    }
    private LinearLayout.LayoutParams socialCardParams(){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(8);return lp;
    }
    private LinearLayout socialCard(){
        LinearLayout card=column();card.setPadding(dp(12),dp(6),dp(8),dp(6));card.setBackground(surface(PANEL,LINE,14));
        return card;
    }
    private Button fillAction(LinearLayout row,String text,boolean primary,Runnable action){
        Button b=button(row,text,primary,action);
        LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)b.getLayoutParams();lp.width=0;lp.weight=1;b.setLayoutParams(lp);
        return b;
    }
    private static android.graphics.Bitmap head(String encoded){
        if(encoded.isEmpty()||encoded.length()>48000)return null;
        try{
            byte[] png=android.util.Base64.decode(encoded,android.util.Base64.DEFAULT);
            android.graphics.BitmapFactory.Options bounds=new android.graphics.BitmapFactory.Options();
            bounds.inJustDecodeBounds=true;android.graphics.BitmapFactory.decodeByteArray(png,0,png.length,bounds);
            if(bounds.outWidth!=64||bounds.outHeight!=64||!"image/png".equals(bounds.outMimeType))return null;
            android.graphics.Bitmap skin=android.graphics.BitmapFactory.decodeByteArray(png,0,png.length);
            if(skin==null)return null;
            android.graphics.Bitmap result=android.graphics.Bitmap.createBitmap(64,64,android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas image=new android.graphics.Canvas(result);
            android.graphics.Rect target=new android.graphics.Rect(0,0,64,64);
            android.graphics.Paint nearest=new android.graphics.Paint();nearest.setFilterBitmap(false);
            image.drawBitmap(skin,new android.graphics.Rect(8,8,16,16),target,nearest);
            image.drawBitmap(skin,new android.graphics.Rect(40,8,48,16),target,nearest);
            return result;
        }catch(IllegalArgumentException invalid){return null;}
    }
    private void friendProfile(String name){
        hideKeyboard();
        socialSubpage(name,"Профиль",()->show(FRIENDS));
        LinearLayout card=socialCard();body.addView(card,socialCardParams());
        ImageView face=new ImageView(activity);face.setScaleType(ImageView.ScaleType.FIT_CENTER);
        face.setVisibility(View.GONE);face.setContentDescription("Голова скина "+name);
        card.addView(face,new LinearLayout.LayoutParams(dp(96),dp(96)));
        TextView detail=label("Загрузка скина…",14,MUTED,false);card.addView(detail);
        button(card,"Открыть чат",true,()->chat(name));
        button(card,"Пригласить на сервер",false,()->social("invite",name));
        button(card,"Удалить из друзей",false,()->confirmSocial("Удалить "+name+" из друзей?","Удалить","remove",name));
        button(card,"Заблокировать",false,()->confirmSocial("Заблокировать "+name+"? Дружба будет удалена.","Заблокировать","block",name));
        load(WoidWatchSocial.profilePath(name),null,data->{
            android.graphics.Bitmap bitmap=head(data.optString("skin"));
            if(bitmap!=null){face.setImageBitmap(bitmap);face.setVisibility(View.VISIBLE);}
            detail.setText(bitmap!=null?"Скин WoidWatch":data.optBoolean("member")?"Свой скин ещё не загружен.":"Скин недоступен.");
        },()->detail.setText("Скин недоступен."));
    }
    private void confirmSocial(String title,String label,String op,String name){
        new android.app.AlertDialog.Builder(activity).setTitle(title).setNegativeButton("Отмена",null)
            .setPositiveButton(label,(d,w)->social(op,name)).show();
    }
    private void hideKeyboard(){
        android.view.inputmethod.InputMethodManager keyboard=(android.view.inputmethod.InputMethodManager)
            activity.getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
        View focus=dialog.getCurrentFocus();
        if(keyboard!=null&&focus!=null)keyboard.hideSoftInputFromWindow(focus.getWindowToken(),0);
    }
    private void chat(String name){
        socialSubpage(name,"Чат",()->{hideKeyboard();show(FRIENDS);});
        EditText input=newField("Сообщение",false);
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_NONE);
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(1000)});
        input.setText(chatDrafts.getOrDefault(name,""));
        footer.addView(input);
        input.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){
                if(s.length()==0)chatDrafts.remove(name);
                else chatDrafts.put(name,s.toString());
            }
            public void afterTextChanged(android.text.Editable s){}
        });
        LinearLayout actions=new LinearLayout(activity);
        Button refresh=fillAction(actions,"Обновить",false,()->{});
        Button send=fillAction(actions,"Отправить",true,()->{});
        footer.addView(actions);
        java.util.function.Consumer<Boolean> refreshHistory=posting->{
            if(!send.isEnabled()||(posting&&chatSends.contains(name)))return;
            JSONObject payload=action(posting?"message":"messages","target",name);
            String original=input.getText().toString();
            if(posting){
                try{payload.put("body",WoidWatchSocial.message(original));}
                catch(IllegalArgumentException error){setStatus(error.getMessage());return;}
                catch(JSONException error){throw new IllegalStateException(error);}
            }
            send.setEnabled(false);refresh.setEnabled(false);
            if(posting)chatSends.add(name);
            perform(()->{
                boolean accepted=false;
                try{
                    String token=WoidWatchApi.token(activity);
                    if(token.isEmpty())throw new IOException("Сначала войдите в аккаунт WoidWatch.");
                    JSONObject data=WoidWatchApi.request(WoidWatchSocial.ROUTE,payload,token);
                    accepted=true;return data;
                }catch(java.net.SocketTimeoutException timeout){
                    if(posting)throw new IOException("Нет подтверждения доставки. Обновите чат перед повторной отправкой.");
                    throw timeout;
                }finally{
                    final boolean success=accepted;
                    if(posting)activity.runOnUiThread(()->{
                        chatSends.remove(name);
                        if(success&&original.equals(chatDrafts.get(name)))chatDrafts.remove(name);
                    });
                }
            },data->{
                send.setEnabled(true);refresh.setEnabled(true);
                if(posting){
                    if(input.getText().toString().equals(original))input.setText("");
                    hideKeyboard();
                }
                chatHistory(data);
            },()->{send.setEnabled(true);refresh.setEnabled(true);});
        };
        refresh.setOnClickListener(v->refreshHistory.accept(false));
        send.setOnClickListener(v->refreshHistory.accept(true));
        refreshHistory.accept(false);
    }
    private void chatHistory(JSONObject data)throws Exception{
        body.removeAllViews();
        JSONArray rows=data.getJSONArray("messages");
        if(rows.length()==0)body.addView(label("Переписка пока пуста.",14,MUTED,false));
        java.text.DateFormat clock=java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT,java.text.DateFormat.SHORT);
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.getJSONObject(i);
            LinearLayout card=socialCard();
            String date=clock.format(new java.util.Date(row.getLong("sent")*1000L));
            card.addView(label(row.getString("sender")+" · "+date,13,MINT,true));
            TextView message=label(row.getString("body"),15,PAPER,false);message.setTextIsSelectable(true);
            card.addView(message);
            body.addView(card,socialCardParams());
        }
        final int page=generation;
        scroll.post(()->{if(generation==page)scroll.scrollTo(0,Math.max(0,body.getHeight()-scroll.getHeight()));});
    }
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
