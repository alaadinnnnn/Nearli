package com.nearli.app;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;

final class ThemePalette {
    static final String[] NAMES={"Jade","Ocean","Sky","Indigo","Violet","Plum","Rose","Coral",
        "Copper","Amber","Olive","Forest","Teal","Slate","Graphite","Berry","Nightfall","Daylight","System Blue"};
    static final int[] COLORS={0xff28634f,0xff215d84,0xff285f9e,0xff454a92,0xff6c4391,0xff804374,0xff9a3d62,0xff9a4637,
        0xff854d32,0xff775514,0xff546329,0xff326240,0xff1b6467,0xff445c75,0xff505964,0xff863c55,0xff49777a,0xff1769c2,0xff0066cc};
    static void initializeSystemBlue(Context c){
        android.content.SharedPreferences prefs=c.getSharedPreferences("nearli",Context.MODE_PRIVATE);
        if(!prefs.getBoolean("systemBlueInitialized",false)){
            // Migrate the previous automatic default while retaining other saved colors and modes.
            android.content.SharedPreferences.Editor e=prefs.edit().putBoolean("systemBlueInitialized",true);
            if(!prefs.contains("themeColor") || prefs.getInt("themeColor",0)==17 && prefs.getBoolean("daylightInitialized",false))
                e.putInt("themeColor",18);
            e.apply();
        }
    }
    static void initializeDaylight(Context c){
        android.content.SharedPreferences prefs=c.getSharedPreferences("nearli",Context.MODE_PRIVATE);
        if(!prefs.getBoolean("daylightInitialized",false)){
            prefs.edit().putString("themeMode","light").putInt("themeColor",17)
                .putBoolean("daylightInitialized",true).apply();
        }
    }
    static void initializeNightfall(Context c){
        android.content.SharedPreferences prefs=c.getSharedPreferences("nearli",Context.MODE_PRIVATE);
        if(!prefs.getBoolean("nightfallInitialized",false)){
            prefs.edit().putString("themeMode","dark").putInt("themeColor",16)
                .putBoolean("nightfallInitialized",true).apply();
        }
    }
    static int blend(int a,int b,float f){
        return Color.rgb((int)(Color.red(a)*(1-f)+Color.red(b)*f),
            (int)(Color.green(a)*(1-f)+Color.green(b)*f),(int)(Color.blue(a)*(1-f)+Color.blue(b)*f));
    }
    static boolean dark(Context c){
        String mode=c.getSharedPreferences("nearli",Context.MODE_PRIVATE).getString("themeMode","system");
        return mode.equals("dark")||(mode.equals("system")&&
            (c.getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES);
    }
    static int index(Context c){
        int i=c.getSharedPreferences("nearli",Context.MODE_PRIVATE).getInt("themeColor",18);
        return i>=0&&i<COLORS.length?i:0;
    }
    static void apply(Context c){
        boolean dark=dark(c);int index=index(c),base=COLORS[index];
        int accent=dark?(index==16?0xffa0c5c3:blend(base,Color.WHITE,.44f)):base;
        MainActivity.TEAL=MainActivity.ACCENT=accent;
        MainActivity.ON_ACCENT=dark?0xff203034:Color.WHITE;
        if(index==18){
            MainActivity.TEAL=MainActivity.ACCENT=dark?0xff2997ff:0xff0066cc;
            MainActivity.ON_ACCENT=dark?0xff071a2e:Color.WHITE;
            MainActivity.BG=dark?0xff000000:0xfff5f5f7;
            MainActivity.SURFACE=dark?0xff272729:0xffffffff;
            MainActivity.PANEL=dark?0xff343436:0xfff0f0f2;
            MainActivity.LINE=dark?0xff48484a:0xffdedee2;
            MainActivity.TEXT=dark?0xfff5f5f7:0xff1d1d1f;
            MainActivity.MUTED=dark?0xffb8b8bd:0xff59595f;
            MainActivity.GREEN=dark?0xff63d38a:0xff237a3b;
            MainActivity.RED=dark?0xffff9a9e:0xffb32632;
            MainActivity.AMBER=dark?0xffe6c27b:0xff795a21;
            MainActivity.SOFT=dark?0xff263b50:0xffe2efff;
            return;
        }
        if(index==17){
            MainActivity.TEAL=MainActivity.ACCENT=dark?0xff8fc3ff:0xff1769c2;
            MainActivity.ON_ACCENT=dark?0xff10243b:Color.WHITE;
            MainActivity.BG=dark?0xff17191d:0xfff3f5f8;
            MainActivity.SURFACE=dark?0xff25282d:0xffffffff;
            MainActivity.PANEL=dark?0xff30343b:0xffeaf0f6;
            MainActivity.LINE=dark?0xff41464e:0xffdce2e9;
            MainActivity.TEXT=dark?0xfff3f5f8:0xff19232e;
            MainActivity.MUTED=dark?0xffb5c0cd:0xff526172;
            MainActivity.GREEN=dark?0xff8bd5a7:0xff237343;
            MainActivity.RED=dark?0xffffa4a8:0xffa52f39;
            MainActivity.AMBER=dark?0xffe6c27b:0xff795a21;
            MainActivity.SOFT=dark?0xff30445b:0xffe1efff;
            return;
        }
        if(dark&&index==16){
            MainActivity.BG=0xff1d272c;
            MainActivity.SURFACE=0xff263238;
            MainActivity.PANEL=0xff303e44;
            MainActivity.LINE=0xff43535a;
            MainActivity.TEXT=0xffedf3f2;
            MainActivity.MUTED=0xffb5c5c9;
            MainActivity.GREEN=0xff9bcdb4;
            MainActivity.RED=0xffffa4a8;
            MainActivity.AMBER=0xffe6c27b;
            MainActivity.SOFT=0xff364b50;
            return;
        }
        MainActivity.BG=blend(dark?0xff151a19:0xfff5f2ea,base,dark?.04f:.025f);
        MainActivity.SURFACE=blend(dark?0xff222928:0xfffffdf7,base,dark?.05f:.015f);
        MainActivity.PANEL=blend(dark?0xff2b3431:0xffebe9df,base,dark?.09f:.06f);
        MainActivity.LINE=blend(dark?0xff41504a:0xffd3d9cc,base,.09f);
        MainActivity.TEXT=dark?0xffedf3ef:0xff20372e;
        MainActivity.MUTED=dark?0xffb6c4bd:0xff506259;
        MainActivity.GREEN=dark?0xff91d8ae:0xff236044;
        MainActivity.RED=dark?0xffffa4a8:0xff9c3940;
        MainActivity.AMBER=dark?0xffe6c27b:0xff795a21;
        MainActivity.SOFT=blend(MainActivity.SURFACE,accent,dark?.19f:.12f);
    }
}
