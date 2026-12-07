package net.kdt.pojavlaunch.fragments;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.view.View;
import android.view.Window;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.ScrollView;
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
import net.kdt.pojavlaunch.WoidWatchScreens;

public final class MainMenuFragment extends Fragment {
    public static final String TAG = "MainMenuFragment";
    private static final int BASE=0xff0d0b14, PANEL=0xff1a1626, INK=0xfff7effc,
        SUB=0xffc0b5ca, MINT=0xffbdffd9, LINE=0xff393047;
    private View oldAccount, oldSettings;
    private int oldAccountVisibility, oldSettingsVisibility, oldStatusColor, oldNavigationColor;

    public MainMenuFragment(){super(R.layout.fragment_launcher);}

    private int dp(float value){return Math.round(value*getResources().getDisplayMetrics().density);}

    private GradientDrawable rounded(int fill, int edge, float radius) {
        GradientDrawable shape=new GradientDrawable();
        shape.setColor(fill);
        shape.setCornerRadius(dp(radius));
        if(edge!=0)shape.setStroke(dp(1),edge);
        return shape;
    }

    private void style(Button button,int fill,int edge,int color,float size,boolean primary,float radius){
        button.setAllCaps(false);
        button.setLetterSpacing(0);
        button.setTextColor(color);
        button.setTextSize(size);
        button.setTypeface(Typeface.create("sans-serif-medium",primary?Typeface.BOLD:Typeface.NORMAL));
        button.setBackgroundTintList(null);
        button.setStateListAnimator(null);
        button.setPadding(dp(9),dp(6),dp(9),dp(6));
        button.setBackground(new RippleDrawable(
            ColorStateList.valueOf(primary?0x2a132219:0x26bdffd9),
            rounded(fill,edge,radius), rounded(Color.WHITE,0,radius)));
    }

    @Override public void onViewCreated(@NonNull View view,@Nullable Bundle saved){
        LauncherActivity app=(LauncherActivity)requireActivity();
        // Keep the engine widgets and their listeners alive, but do not expose
        // a second account/settings header on the branded home.
        oldAccount=app.findViewById(R.id.account_spinner);
        oldSettings=app.findViewById(R.id.setting_button);
        if(oldAccount!=null){oldAccountVisibility=oldAccount.getVisibility();oldAccount.setVisibility(View.GONE);}
        if(oldSettings!=null){oldSettingsVisibility=oldSettings.getVisibility();oldSettings.setVisibility(View.GONE);}
        Window window=app.getWindow();
        oldStatusColor=window.getStatusBarColor();
        oldNavigationColor=window.getNavigationBarColor();
        window.setStatusBarColor(BASE);
        window.setNavigationBarColor(BASE);

        View hero=view.findViewById(R.id.woid_hero);
        hero.setBackground(rounded(0xff171021,0xff554563,23));
        hero.setClipToOutline(true);
        GradientDrawable scrim=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{0x4413101f,0xaa160e24,0xff100d17});
        scrim.setCornerRadius(dp(23));
        scrim.setStroke(dp(1),0xff554563);
        view.findViewById(R.id.woid_hero_scrim).setBackground(scrim);
        ImageView art=view.findViewById(R.id.woid_cover);
        try(InputStream in=app.getAssets().open("woidwatch/frontier.jpg")){
            art.setImageDrawable(Drawable.createFromStream(in,null));
        }catch(IOException ignored){}
        View column=view.findViewById(R.id.woid_home_column);
        view.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            if(r-l<=0||b-t<=0)return;
            int width=Math.min(r-l,dp(520));
            if(column.getLayoutParams().width!=width){
                column.getLayoutParams().width=width;
                column.requestLayout();
            }
            // In short landscape windows content stays usable by scrolling.
            int min=b-t<dp(410)?260:320;
            int height=Math.max(dp(min),Math.min(dp(430),Math.round((b-t)*.62f)));
            if(hero.getMinimumHeight()!=height)hero.setMinimumHeight(height);
        });
        style(view.findViewById(R.id.woid_profile),PANEL,LINE,INK,14,false,22);
        style(view.findViewById(R.id.play_button),MINT,0,0xff152019,15,true,14);
        style(view.findViewById(R.id.woid_controls),0xff231b30,LINE,INK,14,false,13);
        style(view.findViewById(R.id.woid_discord),BASE,LINE,SUB,12,false,13);
        style(view.findViewById(R.id.woid_licenses),BASE,LINE,SUB,12,false,13);
        style(view.findViewById(R.id.woid_nav_home),0xff292134,0,MINT,12,false,13);
        style(view.findViewById(R.id.woid_nav_wardrobe),0xff15101e,0,SUB,12,false,13);
        style(view.findViewById(R.id.woid_nav_friends),0xff15101e,0,SUB,12,false,13);
        view.findViewById(R.id.woid_nav_home).setSelected(true);
        view.findViewById(R.id.woid_controls_card).setBackground(rounded(PANEL,LINE,17));

        view.findViewById(R.id.play_button).setOnClickListener(v->app.woidPrimary());
        view.findViewById(R.id.woid_profile).setOnClickListener(v->app.woidCommunity());
        view.findViewById(R.id.woid_nav_home).setOnClickListener(v->
            ((ScrollView)view.findViewById(R.id.woid_home_scroll)).smoothScrollTo(0,0));
        view.findViewById(R.id.woid_nav_wardrobe).setOnClickListener(v->WoidWatchScreens.openWardrobe(app));
        view.findViewById(R.id.woid_nav_friends).setOnClickListener(v->WoidWatchScreens.openFriends(app));
        view.findViewById(R.id.woid_controls).setOnClickListener(v->new AlertDialog.Builder(app)
            .setTitle(R.string.woid_controls)
            .setItems(new CharSequence[]{getString(R.string.woid_touch_editor),getString(R.string.woid_gamepad),
                getString(R.string.woid_launcher_settings)},(d,which)->{
                if(which==0)startActivity(new Intent(app,CustomControlsActivity.class));
                else if(which==1)Tools.swapFragment(app,GamepadMapperFragment.class,GamepadMapperFragment.TAG,null);
                else if(oldSettings!=null)oldSettings.performClick();
            }).show());
        view.findViewById(R.id.woid_discord).setOnClickListener(v->
            Tools.openURL(app,getString(R.string.discord_invite)));
        view.findViewById(R.id.woid_licenses).setOnClickListener(v->{
            android.widget.ScrollView scroll=new android.widget.ScrollView(app);
            android.widget.TextView text=new android.widget.TextView(app);
            int pad=dp(20);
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

    @Override public void onDestroyView(){
        if(oldAccount!=null)oldAccount.setVisibility(oldAccountVisibility);
        if(oldSettings!=null)oldSettings.setVisibility(oldSettingsVisibility);
        oldAccount=oldSettings=null;
        if(getActivity()!=null){
            Window window=requireActivity().getWindow();
            window.setStatusBarColor(oldStatusColor);
            window.setNavigationBarColor(oldNavigationColor);
        }
        super.onDestroyView();
    }
}
