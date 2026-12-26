package eu.tphone.navigation;

import android.app.Activity;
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
import android.widget.TextView;

public final class MainActivity extends Activity {
    private static final int PAPER = 0xFF10181F, CARD = 0xFF1E2A34, WHITE = 0xFFF2F7FC;
    private static final int GREY = 0xFFB7C7D3, MINT = 0xFF66E3CD;
    private TextView status, details;
    private Button primary, restore, settings;
    private int bottom;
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
        getWindow().setNavigationBarColor(PAPER);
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
        LinearLayout content = column(22, 24);
        scroll.addView(content, new ScrollView.LayoutParams(-1,-2));
        text(content,"T PHONE NAVIGATION     /     1.1",12,MINT,true,0).setLetterSpacing(.08f);
        text(content,"Zpět vpravo",32,WHITE,true,8);
        text(content,"Vlastní lišta překryje tři tlačítka Androidu na výšku. Po otočení telefonu zůstane původní ovládání.",15,GREY,false,6);

        LinearLayout card = column(6,14);
        card.setBackground(round(CARD,20));
        put(content,card,20,-2);
        LinearLayout keys = new LinearLayout(this), labels = new LinearLayout(this);
        keys.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        labels.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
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
        status = text(content,"",19,WHITE,true,24);
        details = text(content,"",15,GREY,false,6);
        primary = button(content,true,16);
        restore = button(content,false,10);
        restore.setText("Vrátit původní tlačítka");
        settings = button(content,false,10);
        settings.setText("Nastavení přístupnosti");
        text(content,"Rychlé vypnutí",16,WHITE,true,22);
        text(content,"Podrž prostřední tlačítko Domů na nové liště. Službu můžeš kdykoliv vypnout v Přístupnosti.",14,GREY,false,4);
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
        setContentView(scroll);
    }

    private boolean suitable(NavService service) {
        return getResources().getConfiguration().orientation == Configuration.ORIENTATION_PORTRAIT
                && service.validHeight(bottom);
    }

    private void openSettings() {
        startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
    }

    private void render() {
        NavService s = NavService.current();
        boolean trial = s != null && s.secondsLeft() > 0;
        boolean active = s != null && s.confirmed();
        boolean supported = s != null && suitable(s);
        primary.setVisibility(s == null || (!active && supported) ? View.VISIBLE : View.GONE);
        restore.setVisibility(active || trial ? View.VISIBLE : View.GONE);
        settings.setVisibility(s != null ? View.VISIBLE : View.GONE);
        if (s == null) {
            status.setText("Povol službu přístupnosti");
            details.setText("Vyber T Phone Navigation a zapni službu. Pak se vrať sem. Služba provádí jen povely tlačítek. Nečte obrazovku a nemá přístup k internetu.");
            primary.setText("Otevřít přístupnost");
        } else if (active) {
            status.setText(s.visible() ? "Lišta je zapnutá" : "Lišta je pozastavená");
            details.setText(s.visible() ? "Přehled je vlevo, Domů uprostřed a Zpět vpravo."
                    : "Vrať telefon na výšku a použij systémovou navigaci třemi tlačítky.");
        } else if (!supported) {
            status.setText("Potřebuješ tři tlačítka");
            details.setText("Otoč telefon na výšku a v nastavení Androidu vyber navigaci třemi tlačítky. Potom se sem vrať.");
        } else if (trial) {
            status.setText("Zkouška končí za " + s.secondsLeft() + " s");
            details.setText("Vidíš dole jedinou lištu se Zpět vpravo? Vyzkoušej ji. Bez potvrzení se původní tlačítka vrátí sama.");
            primary.setText("Ponechat lištu");
        } else {
            status.setText("Služba je připravená");
            details.setText("Spusť zkoušku a zkontroluj tlačítka dole na displeji. Pokud změnu nepotvrdíš, sama se zruší.");
            primary.setText("Vyzkoušet na 30 s");
        }
    }

    @Override protected void onResume() {
        super.onResume();
        tick.run();
    }

    @Override protected void onPause() {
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
