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
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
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
import net.kdt.pojavlaunch.WoidWatchMemorySettings;
import net.kdt.pojavlaunch.WoidWatchBugReport;
import net.kdt.pojavlaunch.WoidWatchUiMetrics;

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

    private void style(Button button,int fill,int edge,int color,float size,int minHeight,boolean primary,float radius){
        button.setAllCaps(false);
        button.setLetterSpacing(0);
        button.setTextColor(color);
        button.setTextSize(size);
        button.setMinHeight(dp(minHeight));button.setMinimumHeight(dp(minHeight));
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
        Button play=view.findViewById(R.id.play_button);
        WoidWatchUiMetrics[] current={WoidWatchUiMetrics.forWindowHeight(getResources().getConfiguration().screenHeightDp)};
        boolean[] inline={current[0].inlineActions(getResources().getConfiguration().screenWidthDp)};
        applyMetrics(view,play,current[0],inline[0]);
        view.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            if(r-l<=0||b-t<=0)return;
            int width=Math.min(r-l,dp(520));
            if(column.getLayoutParams().width!=width){
                column.getLayoutParams().width=width;
                column.requestLayout();
            }
            int heightDp=Math.round((b-t)/getResources().getDisplayMetrics().density);
            WoidWatchUiMetrics next=WoidWatchUiMetrics.forWindowHeight(heightDp);
            int minHeight=dp(next.heroMinimum(heightDp));
            if(hero.getMinimumHeight()!=minHeight)hero.setMinimumHeight(minHeight);
            boolean sideBySide=next.inlineActions(Math.round(width/getResources().getDisplayMetrics().density));
            if(next!=current[0]||sideBySide!=inline[0]){
                current[0]=next;inline[0]=sideBySide;
                v.post(()->{if(v.isAttachedToWindow()&&next==current[0]&&sideBySide==inline[0])
                    applyMetrics(v,play,next,sideBySide);});
            }
        });
        view.findViewById(R.id.woid_nav_home).setSelected(true);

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
        view.findViewById(R.id.woid_report).setOnClickListener(v->WoidWatchBugReport.open(app));
        view.findViewById(R.id.woid_memory).setOnClickListener(v->WoidWatchMemorySettings.open(app));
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

    private void applyMetrics(View root,Button play,WoidWatchUiMetrics sizes,boolean inline){
        LinearLayout panel=root.findViewById(R.id.woid_quick_panel);
        View links=root.findViewById(R.id.woid_quick_links);
        panel.setOrientation(inline?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        links.setLayoutParams(new LinearLayout.LayoutParams(inline?0:-1,-2,inline?1.42f:0f));
        LinearLayout.LayoutParams launch=new LinearLayout.LayoutParams(inline?0:-1,-2,inline?1f:0f);
        if(inline)launch.setMarginStart(dp(6));else launch.topMargin=dp(6);
        play.setLayoutParams(launch);

        View icon=root.findViewById(R.id.woid_brand_icon);
        ViewGroup.LayoutParams iconSize=icon.getLayoutParams();
        iconSize.width=iconSize.height=dp(sizes.brandIcon);icon.setLayoutParams(iconSize);
        ((TextView)root.findViewById(R.id.woid_wordmark_text)).setTextSize(sizes.brandText);
        ((TextView)root.findViewById(R.id.woid_hero_title)).setTextSize(sizes.heroTitle);
        ((TextView)root.findViewById(R.id.woid_eyebrow)).setTextSize(sizes.eyebrowText);
        ((TextView)root.findViewById(R.id.woid_tagline)).setTextSize(sizes.taglineText);
        style(root.findViewById(R.id.woid_profile),PANEL,LINE,INK,sizes.secondaryText,sizes.secondaryHeight,false,22);
        style(play,MINT,0,0xff152019,sizes.playText,sizes.playHeight,true,14);
        style(root.findViewById(R.id.woid_controls),0xff231b30,LINE,INK,Math.max(10,sizes.quickText()-2),sizes.secondaryHeight,false,13);
        style(root.findViewById(R.id.woid_discord),0xff231b30,LINE,INK,sizes.quickText(),sizes.secondaryHeight,false,13);
        style(root.findViewById(R.id.woid_report),0xff231b30,LINE,INK,sizes.quickText(),sizes.secondaryHeight,false,13);
        style(root.findViewById(R.id.woid_memory),0xff231b30,LINE,INK,sizes.quickText(),sizes.secondaryHeight,false,13);
        style(root.findViewById(R.id.woid_licenses),BASE,LINE,SUB,sizes.footText,sizes.footHeight,false,13);
        style(root.findViewById(R.id.woid_nav_home),0xff292134,0,MINT,sizes.navText,sizes.navHeight,false,13);
        style(root.findViewById(R.id.woid_nav_wardrobe),0xff15101e,0,SUB,sizes.navText,sizes.navHeight,false,13);
        style(root.findViewById(R.id.woid_nav_friends),0xff15101e,0,SUB,sizes.navText,sizes.navHeight,false,13);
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
