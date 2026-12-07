package net.kdt.pojavlaunch;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;

/** Real shared launcher heap preference. Merely opening the dialog never writes anything. */
public final class WoidWatchMemorySettings {
    private static final String KEY="allocation";
    private WoidWatchMemorySettings(){}

    private static ActivityManager.MemoryInfo snapshot(Activity activity){
        ActivityManager.MemoryInfo info=new ActivityManager.MemoryInfo();
        ActivityManager service=(ActivityManager)activity.getSystemService(Context.ACTIVITY_SERVICE);
        if(service!=null)service.getMemoryInfo(info);
        return info;
    }
    private static int ceiling(ActivityManager.MemoryInfo info){
        return WoidWatchMemoryBudget.currentCeiling(info.totalMem,info.availMem,info.threshold,info.lowMemory);
    }
    private static int dp(Activity activity,int value){
        return Math.round(value*activity.getResources().getDisplayMetrics().density);
    }
    private static TextView label(Activity activity,LinearLayout content,int size,boolean bold){
        TextView view=new TextView(activity);view.setTextSize(size);view.setPadding(0,dp(activity,5),0,dp(activity,5));
        if(bold)view.setTypeface(Typeface.DEFAULT_BOLD);
        content.addView(view);return view;
    }
    public static void open(Activity activity){
        SharedPreferences settings=LauncherPreferences.DEFAULT_PREF;
        if(settings==null)return;
        int previous=settings.getInt(KEY,LauncherPreferences.PREF_RAM_ALLOCATION);
        ActivityManager.MemoryInfo opening=snapshot(activity);
        int safe=ceiling(opening), min=WoidWatchMemoryBudget.MIN_MIB, step=WoidWatchMemoryBudget.STEP_MIB;
        ScrollView scroll=new ScrollView(activity);
        LinearLayout content=new LinearLayout(activity);content.setOrientation(LinearLayout.VERTICAL);
        int margin=dp(activity,20);
        content.setPadding(margin,dp(activity,6),margin,dp(activity,6));scroll.addView(content);
        TextView current=label(activity,content,18,true);
        current.setText(activity.getString(R.string.woid_memory_saved,previous));
        TextView report=label(activity,content,16,false);
        report.setText(activity.getString(R.string.woid_memory_live,WoidWatchMemoryBudget.toMiB(opening.totalMem),
            WoidWatchMemoryBudget.toMiB(opening.availMem)));
        TextView guide=label(activity,content,16,false);
        guide.setText(safe>=min?activity.getString(R.string.woid_memory_guide,safe)
            :activity.getString(R.string.woid_memory_busy));
        TextView warning=label(activity,content,15,false);
        warning.setText(activity.getString(R.string.woid_memory_warning)
            +(safe>WoidWatchMemoryBudget.DEFAULT_MAX_MIB?"\n\n"+activity.getString(R.string.woid_memory_higher):"")
            +(previous>safe?"\n\n"+activity.getString(R.string.woid_memory_above):""));
        TextView choice=label(activity,content,18,true);
        SeekBar slider=new SeekBar(activity);
        Button suggested=new Button(activity);
        suggested.setTextSize(16);suggested.setAllCaps(false);
        suggested.setMinHeight(dp(activity,48));
        slider.setContentDescription(activity.getString(R.string.woid_memory_amount));
        slider.setPadding(dp(activity,14),dp(activity,9),dp(activity,14),dp(activity,9));
        if(safe>=min){
            slider.setMax((safe-min)/step);
            int start=Math.max(min,Math.min(safe,(previous/step)*step));
            slider.setProgress((start-min)/step);
            choice.setText(activity.getString(R.string.woid_memory_selection,start));
            content.addView(slider);
            suggested.setText(activity.getString(R.string.woid_memory_choose_guide));
            content.addView(suggested);
        }
        AlertDialog.Builder builder=new AlertDialog.Builder(activity)
            .setTitle(R.string.woid_memory).setView(scroll).setNegativeButton(android.R.string.cancel,null);
        if(safe>=min)builder.setPositiveButton(R.string.woid_memory_save,null);
        AlertDialog dialog=builder.show();
        if(safe<min){choice.setVisibility(android.view.View.GONE);return;}
        android.widget.Button save=dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        // Showing a clamped position for a legacy high value must not silently save it.
        save.setEnabled(false);
        suggested.setOnClickListener(v->{
            int suggestedMiB=Math.min(safe,WoidWatchMemoryBudget.DEFAULT_MAX_MIB);
            slider.setProgress((suggestedMiB-min)/step);
            save.setEnabled(suggestedMiB!=previous);
        });
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            @Override public void onProgressChanged(SeekBar bar,int progress,boolean user){
                int selected=min+progress*step;
                choice.setText(activity.getString(R.string.woid_memory_selection,selected));
                if(user)save.setEnabled(selected!=previous);
            }
            @Override public void onStartTrackingTouch(SeekBar bar){}
            @Override public void onStopTrackingTouch(SeekBar bar){
                save.setEnabled(min+bar.getProgress()*step!=previous);
            }
        });
        save.setOnClickListener(v->{
            int selected=min+slider.getProgress()*step;
            ActivityManager.MemoryInfo now=snapshot(activity);
            int limit=ceiling(now);
            if(!WoidWatchMemoryBudget.canSave(selected,limit)){
                guide.setText(activity.getString(R.string.woid_memory_changed));
                save.setEnabled(false);return;
            }
            settings.edit().putInt(KEY,selected).apply();
            LauncherPreferences.PREF_RAM_ALLOCATION=selected;
            dialog.dismiss();
        });
    }
}
