package com.nearli.app;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;

final class ThemePalette {
    static final String[] NAMES={"Jade","Ocean","Sky","Indigo","Violet","Plum","Rose","Coral",
        "Copper","Amber","Olive","Forest","Teal","Slate","Graphite","Berry"};
    static final int[] COLORS={0xff28634f,0xff215d84,0xff285f9e,0xff454a92,0xff6c4391,0xff804374,0xff9a3d62,0xff9a4637,
        0xff854d32,0xff775514,0xff546329,0xff326240,0xff1b6467,0xff445c75,0xff505964,0xff863c55};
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
        int i=c.getSharedPreferences("nearli",Context.MODE_PRIVATE).getInt("themeColor",0);
        return i>=0&&i<COLORS.length?i:0;
    }
    static void apply(Context c){
        boolean dark=dark(c);int base=COLORS[index(c)],accent=dark?blend(base,Color.WHITE,.44f):base;
        MainActivity.TEAL=MainActivity.ACCENT=accent;
        MainActivity.ON_ACCENT=dark?0xff15201b:Color.WHITE;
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
