package net.kdt.pojavlaunch.fragments;

import android.content.Intent;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import java.io.InputStream;
import java.io.IOException;
import net.kdt.pojavlaunch.CustomControlsActivity;
import net.kdt.pojavlaunch.LauncherActivity;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;

public final class MainMenuFragment extends Fragment {
    public static final String TAG = "MainMenuFragment";
    public MainMenuFragment(){super(R.layout.fragment_launcher);}

    @Override public void onViewCreated(@NonNull View view,@Nullable Bundle saved){
        LauncherActivity app=(LauncherActivity)requireActivity();
        ImageView art=view.findViewById(R.id.woid_cover);
        try(InputStream in=app.getAssets().open("woidwatch/frontier.jpg")){
            art.setImageDrawable(Drawable.createFromStream(in,null));
        }catch(IOException ignored){}
        view.findViewById(R.id.play_button).setOnClickListener(v->app.woidPrimary());
        view.findViewById(R.id.woid_profile).setOnClickListener(v->app.woidCommunity());
        view.findViewById(R.id.woid_controls).setOnClickListener(v->new AlertDialog.Builder(app)
            .setTitle(R.string.woid_controls)
            .setItems(new CharSequence[]{getString(R.string.woid_touch_editor),getString(R.string.woid_gamepad)},(d,which)->{
                if(which==0)startActivity(new Intent(app,CustomControlsActivity.class));
                else Tools.swapFragment(app,GamepadMapperFragment.class,GamepadMapperFragment.TAG,null);
            }).show());
        view.findViewById(R.id.woid_discord).setOnClickListener(v->
            Tools.openURL(app,getString(R.string.discord_invite)));
        view.findViewById(R.id.woid_licenses).setOnClickListener(v->{
            android.widget.ScrollView scroll=new android.widget.ScrollView(app);
            android.widget.TextView text=new android.widget.TextView(app);
            int pad=Math.round(20*getResources().getDisplayMetrics().density);
            text.setPadding(pad,pad/2,pad,pad);
            try(InputStream in=app.getAssets().open("woidwatch/OSS-NOTICES.txt")){
                byte[] raw=new byte[8192];
                java.io.ByteArrayOutputStream data=new java.io.ByteArrayOutputStream();
                for(int n;(n=in.read(raw))!=-1;)data.write(raw,0,n);
                text.setText(new String(data.toByteArray(),java.nio.charset.StandardCharsets.UTF_8));
            }catch(IOException absent){text.setText(R.string.woid_licenses_unavailable);}
            text.setTextIsSelectable(true);
            scroll.addView(text);
            new AlertDialog.Builder(app).setTitle(R.string.woid_licenses).setView(scroll)
                .setPositiveButton(android.R.string.ok,null).show();
        });
    }
}
