package com.nearli.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.view.View;
import java.util.HashMap;

/** Lucide 0.468.0 vectors. License: assets/licenses/lucide.txt. */
final class Glyph extends View {
    final String name;
    final int color;
    private static final HashMap<Long,Drawable> CACHE=new HashMap<>();
    Glyph(Context context,String name,int color){
        super(context);this.name=name;this.color=color;setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    private static int resource(String name){
        switch(name){
            case "map": return R.drawable.ic_lucide_map;
            case "list": return R.drawable.ic_lucide_list;
            case "settings": return R.drawable.ic_lucide_settings;
            case "pin": return R.drawable.ic_lucide_map_pin;
            case "markets": return R.drawable.ic_lucide_shopping_cart;
            case "pharmacies": return R.drawable.ic_lucide_plus;
            case "food": return R.drawable.ic_lucide_utensils;
            case "restaurants": return R.drawable.ic_lucide_utensils;
            case "florists": return R.drawable.ic_lucide_flower_2;
            case "services": return R.drawable.ic_lucide_wrench;
            case "hospitals": return R.drawable.ic_lucide_hospital;
            case "atms": return R.drawable.ic_lucide_banknote;
            case "fuel": return R.drawable.ic_lucide_fuel;
            case "malls": return R.drawable.ic_lucide_shopping_bag;
            case "shops": return R.drawable.ic_lucide_store;
            case "store": return R.drawable.ic_lucide_store;
            case "walk": return R.drawable.ic_lucide_footprints;
            case "drive": return R.drawable.ic_lucide_car_front;
            case "search": return R.drawable.ic_lucide_search;
            case "locate": return R.drawable.ic_lucide_locate_fixed;
            case "plus": return R.drawable.ic_lucide_plus;
            case "minus": return R.drawable.ic_lucide_minus;
            case "clock": return R.drawable.ic_lucide_clock;
            case "arrow": return R.drawable.ic_lucide_arrow_right;
            case "chevron": return R.drawable.ic_lucide_chevron_down;
            case "check": return R.drawable.ic_lucide_check;
            case "close": return R.drawable.ic_lucide_x;
            case "home": return R.drawable.ic_lucide_house;
            case "work": return R.drawable.ic_lucide_briefcase_business;
            case "bookmark": return R.drawable.ic_lucide_bookmark;
            case "call": return R.drawable.ic_lucide_phone;
            case "share": return R.drawable.ic_lucide_share_2;
            case "turnRight": return R.drawable.ic_lucide_corner_up_right;
            case "turnLeft": return R.drawable.ic_lucide_corner_up_left;
            case "straight": return R.drawable.ic_lucide_arrow_up;
            case "brand": return R.drawable.ic_lucide_map_pin;
            case "navigate": return R.drawable.ic_lucide_navigation;
            case "roundabout": return R.drawable.ic_lucide_rotate_cw;
            case "uturnRight": return R.drawable.ic_lucide_uturn_right;
            case "uturnLeft": return R.drawable.ic_lucide_uturn_left;
            case "ferry": return R.drawable.ic_lucide_ship;
            case "arrive": return R.drawable.ic_lucide_map_pinned;
            case "help": return R.drawable.ic_lucide_circle_help;
            default: return R.drawable.ic_lucide_circle_help;
        }
    }
    static void draw(Context context,Canvas canvas,String name,int color){
        int id=resource(name);
        long key=((long)id<<32)|(color&0xffffffffL);
        Drawable icon=CACHE.get(key);
        if(icon==null){
            icon=context.getDrawable(id).mutate();icon.setTint(color);icon.setBounds(0,0,240,240);CACHE.put(key,icon);
        }
        int save=canvas.save();canvas.scale(.1f,.1f);icon.draw(canvas);canvas.restoreToCount(save);
    }
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);
        float size=Math.min(getWidth(),getHeight())*.8f;
        int save=canvas.save();canvas.translate((getWidth()-size)/2,(getHeight()-size)/2);canvas.scale(size/24,size/24);
        if(name.equals("arrow")&&getLayoutDirection()==LAYOUT_DIRECTION_RTL){canvas.translate(24,0);canvas.scale(-1,1);}
        draw(getContext(),canvas,name,color);canvas.restoreToCount(save);
    }
}
