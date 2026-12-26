package eu.tphone.navigation;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.content.SharedPreferences;
import android.widget.TextView;

public final class MainActivity extends Activity {
    private static final int PAPER = 0xFF10181F, CARD = 0xFF1E2A34, WHITE = 0xFFF2F7FC;
    private static final int GREY = 0xFFB7C7D3, MINT = 0xFF66E3CD;
    private TextView status, details, mode;
    private Button primary, restore, settings, navigation;
    private int bottom;
    private LinearLayout gestureOptions, colorOptions;
    private static MainActivity focusedSetup;
    static boolean hasSetupFocus() { return focusedSetup != null; }
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            render();
            status.postDelayed(this, 400);
        }
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        else getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        getWindow().setStatusBarColor(PAPER);
        getWindow().setNavigationBarColor(0x00000000);
        getWindow().setNavigationBarContrastEnforced(false);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(PAPER);
        scroll.setFillViewport(true);
        scroll.setOnApplyWindowInsetsListener((view, wi) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets edges = wi.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                bottom = wi.getInsets(WindowInsets.Type.navigationBars()).bottom;
                view.setPadding(edges.left, edges.top, edges.right, edges.bottom);
            } else {
                bottom = wi.getSystemWindowInsetBottom();
                view.setPadding(wi.getSystemWindowInsetLeft(),wi.getSystemWindowInsetTop(),
                        wi.getSystemWindowInsetRight(),bottom);
            }
            render();
            return wi;
        });
        LinearLayout content = column(18, 18);
        scroll.addView(content, new ScrollView.LayoutParams(-1,-2));
        text(content,"T PHONE NAVIGATION     /     1.3.2",12,MINT,true,0).setLetterSpacing(.08f);
        text(content,"Zpět vpravo",32,WHITE,true,8);
        mode = text(content,"",15,GREY,false,6);

        LinearLayout card = column(10,10);
        card.setBackground(round(CARD,20));
        put(content,card,14,-2);
        NavRow keys = new NavRow(this, true), labels = new NavRow(this, true);
        String[] names = {"Přehled","Domů","Zpět"};
        for (int i=0; i<3; i++) {
            keys.addView(new NavKey(this,i,true),new LinearLayout.LayoutParams(0,-1,1f));
            TextView label = new TextView(this);
            label.setText(names[i]);
            label.setTextSize(13);
            label.setTextColor(i == 2 ? MINT : GREY);
            label.setGravity(Gravity.CENTER);
            labels.addView(label,new LinearLayout.LayoutParams(0,-2,1f));
        }
        put(card,keys,0,dp(36));
        put(card,labels,2,-2);
        spacingControls(card, keys, labels);
        hapticControl(card);
        status = text(content,"",19,WHITE,true,18);
        details = text(content,"",15,GREY,false,6);
        primary = button(content,true,16);
        restore = button(content,false,10);
        restore.setText("Vypnout lištu");
        navigation = button(content,false,10);
        navigation.setText("Navigace systému");
        settings = button(content,false,10);
        settings.setText("Nastavení přístupnosti");
        gestureOptions = column(10,10);
        gestureOptions.setBackground(round(CARD,20));
        put(content,gestureOptions,14,-2);
        gestureControls(gestureOptions);
        colorOptions = column(10,10);
        colorOptions.setBackground(round(CARD,20));
        put(content,colorOptions,14,-2);
        SharedPreferences prefs = getSharedPreferences("navigation", MODE_PRIVATE);
        Switch colors = toggle(colorOptions, "Barvy T Phone", prefs.getBoolean(NavService.COLORS,true));
        colors.setOnCheckedChangeListener((button, checked) -> {
            prefs.edit().putBoolean(NavService.COLORS,checked).apply();
            NavService service = NavService.current();
            if (service != null) service.useColors(checked);
        });
        text(colorOptions,"Pro oranžovou tapetu a světlou nabídku aplikací. Služba při změně okna rozpozná plochu a nabídku podle názvu zobrazení Quickstepu. Nic si neukládá. Vypnutím zvolíš jednobarevnou lištu.",13,GREY,false,2);
        text(content,"Rychlé vypnutí",16,WHITE,true,22);
        text(content,"Podrž Domů. Zůstane ovládání zvolené v Androidu. Na šířku a při zamčení se tlačítka aplikace skryjí.",14,GREY,false,4);
        primary.setOnClickListener(v -> {
            NavService service = NavService.current();
            if (service == null) openSettings();
            else if (service.secondsLeft() > 0) service.confirm();
            else if (suitable(service)) service.tryPanel(bottom);
            render();
        });
        restore.setOnClickListener(v -> {
            NavService service = NavService.current();
            if (service != null) service.stopPanel(null);
            render();
        });
        settings.setOnClickListener(v -> openSettings());
        navigation.setOnClickListener(v -> openNavigation());
        setContentView(scroll);
    }

    private void gestureControls(LinearLayout card) {
        SharedPreferences prefs = getSharedPreferences("navigation", MODE_PRIVATE);
        Switch stroke = toggle(card, "Tmavý obrys ikon", prefs.getBoolean(NavKey.OUTLINE, true));
        stroke.setOnCheckedChangeListener((button, checked) -> {
            prefs.edit().putBoolean(NavKey.OUTLINE,checked).apply();
            NavService service = NavService.current();
            if (service != null) service.setOutline(checked);
        });
        text(card,"Bez obrysu mohou bílé ikony na světlém pozadí splývat.",13,GREY,false,0);
        if (Build.VERSION.SDK_INT < 33) return;
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView position = new TextView(this);
        position.setText("Výška tlačítek");
        position.setTextColor(WHITE);
        position.setTextSize(15);
        row.addView(position,new LinearLayout.LayoutParams(0,-2,1));
        Button reset = compactButton("Výchozí","Obnovit výšku tlačítek",14);
        row.addView(reset,new LinearLayout.LayoutParams(-2,-2));
        put(card,row,10,-2);
        LinearLayout controls = new LinearLayout(this);
        controls.setGravity(Gravity.CENTER_VERTICAL);
        Button lower = compactButton("↓","Posunout níž",22);
        Button higher = compactButton("↑","Posunout výš",22);
        SeekBar lift = new SeekBar(this);
        lift.setMax(54);
        lift.setContentDescription("Výška tlačítek");
        lift.setProgress(34 + prefs.getInt(NavRow.LIFT, 0));
        lift.setProgressTintList(ColorStateList.valueOf(MINT));
        lift.setThumbTintList(ColorStateList.valueOf(MINT));
        lift.setProgressBackgroundTintList(ColorStateList.valueOf(0xFF698294));
        controls.addView(lower,new LinearLayout.LayoutParams(dp(48),dp(48)));
        controls.addView(lift,new LinearLayout.LayoutParams(0,dp(48),1));
        controls.addView(higher,new LinearLayout.LayoutParams(dp(48),dp(48)));
        put(card,controls,0,-2);
        lift.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar view, int value, boolean fromUser) {
                int offset = value - 34;
                prefs.edit().putInt(NavRow.LIFT, offset).apply();
                NavService service = NavService.current();
                if (service != null) service.setLift(offset);
            }
            @Override public void onStartTrackingTouch(SeekBar view) {}
            @Override public void onStopTrackingTouch(SeekBar view) {}
        });
        lower.setOnClickListener(v -> lift.incrementProgressBy(-1));
        higher.setOnClickListener(v -> lift.incrementProgressBy(1));
        reset.setOnClickListener(v -> lift.setProgress(34));
        text(card,"Příliš nízko může Android zaměnit klepnutí za gesto. V takovém případě posuň tlačítka výš.",13,GREY,false,4);
    }

    private Switch toggle(LinearLayout card, String label, boolean checked) {
        Switch toggle = new Switch(this);
        toggle.setText(label);
        toggle.setTextColor(WHITE);
        toggle.setTextSize(15);
        toggle.setMinHeight(dp(48));
        toggle.setPadding(dp(6),0,dp(6),0);
        int[][] states = {{android.R.attr.state_checked}, {}};
        toggle.setThumbTintList(new ColorStateList(states, new int[]{MINT,GREY}));
        toggle.setTrackTintList(new ColorStateList(states, new int[]{0xFF307B73,0xFF586773}));
        toggle.setChecked(checked);
        put(card,toggle,0,-2);
        return toggle;
    }

    private void hapticControl(LinearLayout card) {
        SharedPreferences prefs = getSharedPreferences("navigation", MODE_PRIVATE);
        Switch toggle = toggle(card, "Vibrace tlačítek", prefs.getBoolean(NavKey.HAPTICS, true));
        toggle.setOnCheckedChangeListener((button, checked) -> {
            prefs.edit().putBoolean(NavKey.HAPTICS,checked).apply();
            NavService service = NavService.current();
            if (service != null) service.setHaptics(checked);
        });
    }

    private void spacingControls(LinearLayout card, NavRow keys, NavRow labels) {
        SharedPreferences prefs = getSharedPreferences("navigation", MODE_PRIVATE);
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText("Rozestup tlačítek");
        title.setTextSize(15);
        title.setTextColor(WHITE);
        title.setPadding(dp(6),0,0,0);
        header.addView(title, new LinearLayout.LayoutParams(0,-2,1));
        Button reset = compactButton("Výchozí","Obnovit výchozí rozestup",14);
        header.addView(reset, new LinearLayout.LayoutParams(-2,-2));
        put(card,header,6,-2);

        LinearLayout controls = new LinearLayout(this);
        controls.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        controls.setGravity(Gravity.CENTER_VERTICAL);
        Button minus = compactButton("−","Přiblížit tlačítka ke středu",23);
        Button plus = compactButton("+","Oddálit tlačítka od středu",23);
        SeekBar slider = new SeekBar(this);
        slider.setContentDescription("Rozestup tlačítek");
        slider.setMax(2 * NavRow.RANGE);
        slider.setProgress(NavRow.RANGE + prefs.getInt(NavRow.SETTING,0));
        slider.setProgressTintList(ColorStateList.valueOf(MINT));
        slider.setThumbTintList(ColorStateList.valueOf(MINT));
        slider.setProgressBackgroundTintList(ColorStateList.valueOf(0xFF698294));
        controls.addView(minus,new LinearLayout.LayoutParams(dp(48),dp(48)));
        controls.addView(slider,new LinearLayout.LayoutParams(0,dp(48),1));
        controls.addView(plus,new LinearLayout.LayoutParams(dp(48),dp(48)));
        put(card,controls,0,-2);

        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar view, int value, boolean fromUser) {
                int delta = value - NavRow.RANGE;
                keys.setDelta(delta);
                labels.setDelta(delta);
                NavService service = NavService.current();
                if (service != null) service.setSpacing(delta);
                prefs.edit().putInt(NavRow.SETTING,delta).apply();
            }
            @Override public void onStartTrackingTouch(SeekBar view) {}
            @Override public void onStopTrackingTouch(SeekBar view) {}
        });
        reset.setOnClickListener(v -> slider.setProgress(NavRow.RANGE));
        minus.setOnClickListener(v -> slider.incrementProgressBy(-1));
        plus.setOnClickListener(v -> slider.incrementProgressBy(1));
    }

    private Button compactButton(String caption, String description, int size) {
        Button b = new Button(this);
        b.setText(caption);
        b.setTextSize(size);
        b.setContentDescription(description);
        b.setAllCaps(false);
        b.setLetterSpacing(0);
        b.setMinWidth(dp(48));
        b.setMinHeight(dp(48));
        b.setTextColor(MINT);
        b.setPadding(dp(8),0,dp(8),0);
        b.setStateListAnimator(null);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF),
                round(0x00000000,12),round(WHITE,12)));
        return b;
    }

    private boolean suitable(NavService service) {
        return getResources().getConfiguration().orientation == Configuration.ORIENTATION_PORTRAIT
                && service.validHeight(bottom);
    }

    private void openSettings() {
        startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
    }

    private void openNavigation() {
        try {
            startActivity(new Intent("com.android.settings.NAVIGATION_MODE_SETTINGS")
                    .setPackage("com.android.settings"));
        } catch (ActivityNotFoundException | SecurityException unsupported) {
            android.widget.Toast.makeText(this, "V nastavení vyhledej Navigace systému.",
                    android.widget.Toast.LENGTH_LONG).show();
            startActivity(new Intent(Settings.ACTION_SETTINGS));
        }
    }

    private void render() {
        NavService s = NavService.current();
        boolean trial = s != null && s.secondsLeft() > 0;
        boolean active = s != null && s.confirmed();
        boolean supported = s != null && suitable(s);
        boolean gesture = bottom >= dp(18) && bottom < dp(32);
        if (active && supported) s.rememberInset(bottom);
        gestureOptions.setVisibility(gesture ? View.VISIBLE : View.GONE);
        colorOptions.setVisibility(gesture ? View.GONE : View.VISIBLE);
        mode.setText(gesture
                ? "Pro původní výšku lišty zvol v Navigaci systému tři tlačítka. Teď máš zapnutá gesta."
                : "Tlačítka se vejdou do původní lišty. Místo nad ní zůstane volné pro ikony.");
        navigation.setVisibility(trial ? View.GONE : View.VISIBLE);
        primary.setVisibility(s == null || (!active && supported) ? View.VISIBLE : View.GONE);
        restore.setVisibility(active || trial ? View.VISIBLE : View.GONE);
        settings.setVisibility(s != null ? View.VISIBLE : View.GONE);
        if (s == null) {
            status.setText("Povol službu přístupnosti");
            details.setText("Zapni T Phone Navigation a vrať se sem. Pro barvy lišty služba sleduje změny oken a název zobrazení Quickstepu. Nemá přístup k internetu.");
            primary.setText("Otevřít přístupnost");
        } else if (active) {
            status.setText(s.visible() ? "Lišta je zapnutá" : "Lišta je pozastavená");
            details.setText(!s.visible() ? "Lišta čeká na odemčení a spodní navigační oblast na výšku."
                    : gesture ? "Tlačítka reagují bez čekání. Výšku a obrys ikon můžeš změnit níže. Čárku zobrazuje Android."
                    : "Výšku určuje Android. Výchozí rozestup odpovídá T Phone 2 Pro. Podržením Domů vrátíš původní tlačítka.");
        } else if (!supported) {
            status.setText("Chybí prostor pro lištu");
            details.setText("Otoč telefon na výšku. Pokud máš skrytou čárku gest, zapni ji nebo zvol v Androidu tři tlačítka.");
        } else if (trial) {
            status.setText("Zkouška končí za " + s.secondsLeft() + " s");
            details.setText("Vidíš dole jedinou lištu se Zpět vpravo? Vyzkoušej ji. Bez potvrzení se původní tlačítka vrátí sama.");
            primary.setText("Ponechat lištu");
        } else {
            status.setText("Služba je připravená");
            details.setText(gesture ? "Pokud chceš nechat gesta, vyzkoušej tlačítka. Mohou překrývat ikony na ploše."
                    : "Volba Barvy T Phone níže rozliší plochu a menu podle názvu zobrazení Quickstepu. Bez potvrzení se lišta sama vypne.");
            primary.setText("Vyzkoušet na 30 s");
        }
    }

    @Override protected void onResume() {
        super.onResume();
        if (NavService.current() != null) NavService.current().inSetup();
        tick.run();
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) {
            focusedSetup = this;
            if (NavService.current() != null) NavService.current().inSetup();
        } else if (focusedSetup == this) {
            focusedSetup = null;
        }
    }

    @Override protected void onPause() {
        if (focusedSetup == this) focusedSetup = null;
        status.removeCallbacks(tick);
        super.onPause();
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private LinearLayout column(int horizontal, int vertical) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(horizontal),dp(vertical),dp(horizontal),dp(vertical));
        return l;
    }

    private void put(LinearLayout parent, View child, int top, int height) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1,height);
        p.topMargin = dp(top);
        parent.addView(child,p);
    }

    private TextView text(LinearLayout parent,String value,int size,int color,boolean bold,int top) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setLineSpacing(dp(2),1);
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        put(parent,t,top,-2);
        return t;
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        return g;
    }

    private Button button(LinearLayout parent,boolean main,int top) {
        Button b = new Button(this);
        b.setAllCaps(false);
        b.setTextSize(16);
        b.setLetterSpacing(0);
        b.setTextColor(main ? PAPER : WHITE);
        b.setMinHeight(dp(52));
        b.setPadding(dp(10),dp(10),dp(10),dp(10));
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF),
                round(main ? MINT : CARD,15),null));
        put(parent,b,top,-2);
        return b;
    }
}
