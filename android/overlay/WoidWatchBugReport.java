package net.kdt.pojavlaunch;

import android.app.ActivityManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.text.InputFilter;
import android.text.InputType;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AlertDialog;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.UUID;

public final class WoidWatchBugReport {
    private static final String[] CATEGORIES={"crash","gameplay","quests","server","launcher","other"};
    private static final String[] LABELS={"Вылет","Игровой мир","Квесты","Сервер","Лаунчер","Другое"};
    private static final String ROUTE="/desktop/feedback/create";
    private final LauncherActivity activity;
    private final ArrayList<String> screenshots=new ArrayList<>();
    private AlertDialog dialog;
    private Button pick, clear, send;
    private TextView status;
    private boolean busy;
    private String previous, operation;
    private WoidWatchBugReport(LauncherActivity activity){this.activity=activity;}

    public static void open(LauncherActivity activity) {
        if(!WoidWatchApi.hasSession(activity)) {
            new AlertDialog.Builder(activity).setTitle("Багрепорт")
                .setMessage("Войди в профиль WoidWatch, чтобы отправить отчёт и получить ответ.")
                .setNegativeButton(android.R.string.cancel,null)
                .setPositiveButton("Открыть профиль",(d,w)->activity.woidCommunity()).show();
            return;
        }
        new WoidWatchBugReport(activity).show();
    }

    private void show(){
        int pad=Math.round(20*activity.getResources().getDisplayMetrics().density);
        ScrollView scroll=new ScrollView(activity);
        LinearLayout form=new LinearLayout(activity);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(pad,pad/2,pad,pad);
        scroll.addView(form);
        label(form,"Мобильное устройство · Android");
        EditText title=edit(form,"Коротко: что сломалось?",120,1);
        Spinner category=new Spinner(activity);
        ArrayAdapter<String> categories=new ArrayAdapter<>(activity,android.R.layout.simple_spinner_item,LABELS);
        categories.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        category.setAdapter(categories);
        category.setSelection(4);
        form.addView(category);
        EditText description=edit(form,"Что произошло? Как повторить?",4500,4);
        CheckBox include=new CheckBox(activity);
        include.setText("Приложить технические данные");
        include.setChecked(true);
        form.addView(include);
        String version=appVersion();
        String device=diagnostics(version);
        TextView preview=label(form,device);
        include.setOnCheckedChangeListener((button,checked)->preview.setVisibility(checked?View.VISIBLE:View.GONE));
        pick=new Button(activity);
        clear=new Button(activity);
        clear.setText("Убрать скриншоты");
        form.addView(pick); form.addView(clear);
        status=label(form,"Увидит команда WoidWatch. Прикладывай только то, чем готов поделиться.");
        pick.setOnClickListener(v->activity.woidwatchPickBugImage(this));
        clear.setOnClickListener(v->{screenshots.clear();refresh();});
        dialog=new AlertDialog.Builder(activity).setTitle("Сообщить о баге").setView(scroll)
            .setNegativeButton(android.R.string.cancel,null).setPositiveButton("Отправить",null).create();
        dialog.show();
        send=dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        send.setOnClickListener(v->submit(title.getText().toString().trim(),description.getText().toString().trim(),
            CATEGORIES[category.getSelectedItemPosition()],version,include.isChecked()?device:null));
        dialog.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|
            android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        refresh();
    }
    private TextView label(LinearLayout parent,String text){
        TextView view=new TextView(activity); view.setText(text); view.setTextSize(15);
        parent.addView(view); return view;
    }
    private EditText edit(LinearLayout parent,String hint,int max,int lines) {
        EditText field=new EditText(activity); field.setHint(hint);
        field.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES|
            (lines>1?InputType.TYPE_TEXT_FLAG_MULTI_LINE:0));
        if(lines==1)field.setSingleLine(true); else field.setMinLines(lines);
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(max)});
        parent.addView(field); return field;
    }
    private String appVersion(){
        try{
            android.content.pm.PackageInfo info=activity.getPackageManager().getPackageInfo(activity.getPackageName(),0);
            return clean(info.versionName,32)+" ("+info.versionCode+")";
        }catch(Exception e){return "не указана";}
    }
    private String diagnostics(String version) {
        ActivityManager manager=(ActivityManager)activity.getSystemService(Context.ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo info=new ActivityManager.MemoryInfo();
        if(manager!=null)manager.getMemoryInfo(info);
        return "Модель: "+clean(Build.MANUFACTURER,40)+" "+clean(Build.MODEL,64)+
            "\nAndroid: "+clean(Build.VERSION.RELEASE,24)+" (API "+Build.VERSION.SDK_INT+")"+
            "\nWoidWatch: "+version+
            "\nФизическая ОЗУ: "+WoidWatchMemoryBudget.toMiB(info.totalMem)+" МиБ"+
            "\nЛимит Minecraft: "+LauncherPreferences.PREF_RAM_ALLOCATION+" МиБ";
    }
    private static String clean(String value,int limit){
        if(value==null)return "";
        String filtered=value.replaceAll("[\\p{Cntrl}]+"," ").trim();
        return filtered.substring(0,Math.min(limit,filtered.length()));
    }
    private void refresh(){
        pick.setText("Добавить скриншот ("+screenshots.size()+"/3)");
        pick.setEnabled(!busy&&screenshots.size()<3);
        clear.setEnabled(!busy&&!screenshots.isEmpty());
        send.setEnabled(!busy);
        dialog.setCancelable(!busy);
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(!busy);
    }
    void importScreenshot(Uri uri){
        if(uri==null||dialog==null||!dialog.isShowing()||screenshots.size()>=3||busy)return;
        busy=true;refresh();status.setText("Подготовка скриншота…");
        new Thread(()->{
            String encoded=null;
            try{encoded=encodeScreenshot(uri);}catch(Exception ignored){}
            final String image=encoded;
            activity.runOnUiThread(()->{
                if(!dialog.isShowing()||activity.isDestroyed())return;
                if(image!=null)screenshots.add(image);
                status.setText(image!=null?"Скриншот добавлен.":"Не удалось прочитать изображение. Выбери другой файл.");
                busy=false;refresh();
            });
        },"woid-report-image").start();
    }
    private String encodeScreenshot(Uri uri)throws IOException{
        if(!"content".equals(uri.getScheme()))throw new IOException();
        BitmapFactory.Options opts=new BitmapFactory.Options();
        opts.inJustDecodeBounds=true;
        try(InputStream in=activity.getContentResolver().openInputStream(uri)){BitmapFactory.decodeStream(in,null,opts);}
        if(opts.outWidth<=0||opts.outHeight<=0||opts.outWidth>24000||opts.outHeight>24000)throw new IOException();
        opts.inJustDecodeBounds=false;
        opts.inSampleSize=1;
        while(Math.max(opts.outWidth,opts.outHeight)/opts.inSampleSize>2200)opts.inSampleSize*=2;
        Bitmap raw;
        try(InputStream in=activity.getContentResolver().openInputStream(uri)){raw=BitmapFactory.decodeStream(in,null,opts);}
        if(raw==null)throw new IOException();
        Bitmap scaled=raw;
        try {
            double ratio=Math.min(1,Math.min(1600d/raw.getWidth(),1200d/raw.getHeight()));
            if(ratio<1)scaled=Bitmap.createScaledBitmap(raw,Math.max(1,(int)(raw.getWidth()*ratio)),
                Math.max(1,(int)(raw.getHeight()*ratio)),true);
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            for(int attempt=0;attempt<5;attempt++){
                out.reset();
                if(!scaled.compress(Bitmap.CompressFormat.PNG,100,out))throw new IOException();
                if(out.size()<=950000)return android.util.Base64.encodeToString(out.toByteArray(),android.util.Base64.NO_WRAP);
                Bitmap smaller=Bitmap.createScaledBitmap(scaled,Math.max(1,scaled.getWidth()*4/5),
                    Math.max(1,scaled.getHeight()*4/5),true);
                if(smaller==scaled)break;
                if(scaled!=raw)scaled.recycle();
                scaled=smaller;
            }
            throw new IOException();
        }finally{if(scaled!=raw)scaled.recycle();raw.recycle();}
    }
    static JSONObject payload(String title,String detail,String category,String version,String device,
                              JSONArray screenshots,String op)throws Exception{
        return new JSONObject().put("title",title).put("category",category)
            .put("version","Android "+version)
            .put("description","[Мобильное устройство · Android]\n"+detail+
                 (device==null?"":"\n\nТехнические данные:\n"+device))
            .put("screenshots",screenshots).put("op",op);
    }
    private void submit(String title,String detail,String category,String version,String device){
        if(busy)return;
        if(title.length()<4||detail.length()<10||title.indexOf(0)>=0||detail.indexOf(0)>=0){
            status.setText("Заголовок: от 4 символов. Описание: от 10.");return;
        }
        final JSONObject body;
        try{
            JSONArray images=new JSONArray(screenshots);
            JSONObject draft=payload(title,detail,category,version,device,images,"");
            String key=draft.toString();
            if(!key.equals(previous)){previous=key;operation=UUID.randomUUID().toString();}
            body=draft.put("op",operation);
        }catch(Exception e){status.setText("Не удалось подготовить отчёт.");return;}
        busy=true;refresh();status.setText("Отправка…");
        new Thread(()->{
            long accepted=0;
            String error="Не удалось отправить. Проверь интернет и повтори отправку.";
            try {
                String token=WoidWatchApi.token(activity);
                if(token.isEmpty())error="Сначала войди в профиль WoidWatch.";
                else accepted=WoidWatchApi.request(ROUTE,body,token).getLong("id");
            }catch(Exception e){
                if(e.getMessage()!=null&&e.getMessage().contains("HTTP 429"))error="Не больше трёх отчётов в час. Попробуй позже.";
            }
            final long id=accepted; final String message=error;
            activity.runOnUiThread(()->{
                if(!dialog.isShowing()||activity.isDestroyed())return;
                busy=false; refresh();
                if(id>0){
                    dialog.dismiss();
                    new AlertDialog.Builder(activity).setTitle("Багрепорт #"+id+" отправлен")
                        .setMessage("Команда WoidWatch увидит его в общей очереди.")
                        .setPositiveButton(android.R.string.ok,null).show();
                }else status.setText(message);
            });
        },"woid-report-submit").start();
    }
}
