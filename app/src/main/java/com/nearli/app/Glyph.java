package com.nearli.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

final class Glyph extends View {
    final String name; final int color;
    Glyph(Context c, String name, int color) { super(c); this.name=name; this.color=color; setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); }
    @Override protected void onDraw(Canvas c) {
        super.onDraw(c); float size=Math.min(getWidth(),getHeight())*.8f;
        c.save(); c.translate((getWidth()-size)/2,(getHeight()-size)/2); c.scale(size/24,size/24);
        if(name.equals("arrow") && getLayoutDirection()==LAYOUT_DIRECTION_RTL){c.translate(24,0);c.scale(-1,1);}
        draw(c,name,color); c.restore();
    }
    static void line(Canvas c, Paint p, float... xy) {
        Path path=new Path(); path.moveTo(xy[0],xy[1]);
        for(int i=2;i<xy.length;i+=2) path.lineTo(xy[i],xy[i+1]);
        c.drawPath(path,p);
    }
    static void draw(Canvas c, String name, int color) {
        Paint p=new Paint(1); p.setColor(color); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.9f);
        p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND);
        switch(name) {
            case "home": line(c,p,3,11,12,3,21,11);line(c,p,5,10,5,21,19,21,19,10);line(c,p,10,21,10,15,14,15,14,21);break;
            case "work": line(c,p,3,8,21,8,21,20,3,20,3,8);line(c,p,8,8,8,4,16,4,16,8);line(c,p,3,13,21,13);break;
            case "bookmark": line(c,p,6,3,18,3,18,21,12,17,6,21,6,3);break;
            case "call": line(c,p,5,3,9,3,11,8,8,11,13,16,16,13,21,15,21,19,18,21,12,19,5,12,3,6,5,3);break;
            case "share": line(c,p,12,15,12,2,7,7);line(c,p,12,2,17,7);line(c,p,5,10,5,21,19,21,19,10);break;
            case "close": line(c,p,7,7,17,17);line(c,p,17,7,7,17);break;
            case "turnRight": line(c,p,5,21,5,13,7,9,11,7,20,7);line(c,p,15,2,20,7,15,12);break;
            case "turnLeft": line(c,p,19,21,19,13,17,9,13,7,4,7);line(c,p,9,2,4,7,9,12);break;
            case "straight": line(c,p,12,22,12,3);line(c,p,6,9,12,3,18,9);break;
            case "map":
                line(c,p,3,6,9,3,15,6,21,3,21,18,15,21,9,18,3,21,3,6);
                line(c,p,9,3,9,18);line(c,p,15,6,15,21);break;
            case "list":
                c.drawCircle(5,6,1,p);c.drawCircle(5,12,1,p);c.drawCircle(5,18,1,p);
                line(c,p,9,6,21,6);line(c,p,9,12,21,12);line(c,p,9,18,21,18);break;
            case "settings":
                c.drawCircle(12,12,3.3f,p);
                Path gear=new Path();
                for(int i=0;i<64;i++){
                    double a=2*Math.PI*i/64-Math.PI/2;
                    float radius=(i%8>=2&&i%8<=5)?10:8;
                    float x=12+(float)Math.cos(a)*radius,y=12+(float)Math.sin(a)*radius;
                    if(i==0)gear.moveTo(x,y);else gear.lineTo(x,y);
                }
                gear.close();c.drawPath(gear,p);break;
            case "check": line(c,p,5,12,10,17,19,7);break;
            case "pin":
                Path pin=new Path(); pin.moveTo(20,9); pin.cubicTo(20,15,12,22,12,22); pin.cubicTo(12,22,4,15,4,9);
                pin.cubicTo(4,-1,20,-1,20,9); c.drawPath(pin,p); c.drawCircle(12,9,2.7f,p); break;
            case "markets":
                line(c,p,3,4,5,4,8,15,18,15,21,8,7,8); c.drawCircle(9,19,1.5f,p); c.drawCircle(17,19,1.5f,p); break;
            case "pharmacies": line(c,p,9,3,15,3,15,9,21,9,21,15,15,15,15,21,9,21,9,15,3,15,3,9,9,9,9,3); break;
            case "food": line(c,p,5,3,5,9,8,12,11,9,11,3); line(c,p,8,3,8,21); line(c,p,19,3,15,8,15,14,19,14,19,21); line(c,p,19,3,19,14); break;
            case "florists":
                for(int i=0;i<5;i++){ double a=i*2*Math.PI/5-Math.PI/2; c.drawCircle(12+(float)Math.cos(a)*4.5f,9+(float)Math.sin(a)*4.5f,3.2f,p); }
                c.drawCircle(12,9,2,p); line(c,p,12,15,12,22,17,18); break;
            case "services": line(c,p,14,4,10,5,7,8,8,12,3,18,5,21,12,14,16,15,20,12,21,7,17,11,13,7,16,3); break;
            case "hospitals": line(c,p,4,21,4,6,12,3,20,6,20,21,4,21);line(c,p,9,11,15,11);line(c,p,12,8,12,14);line(c,p,10,21,10,17,14,17,14,21);break;
            case "atms": line(c,p,3,6,21,6,21,18,3,18,3,6);line(c,p,3,10,21,10);c.drawCircle(15,14,1.5f,p);break;
            case "fuel": line(c,p,4,21,4,4,14,4,14,21);line(c,p,2,21,16,21);line(c,p,6,7,12,7,12,12,6,12,6,7);line(c,p,14,13,17,13,17,18,20,18,20,9,17,6);break;
            case "malls": line(c,p,3,21,3,8,12,3,21,8,21,21,3,21);line(c,p,7,10,7,17,10,17,10,10);line(c,p,14,10,14,17,17,17,17,10);break;
            case "shops": line(c,p,3,9,5,4,19,4,21,9,21,12,18,14,15,12,12,14,9,12,6,14,3,12,3,9,21,9);line(c,p,5,14,5,21,19,21,19,14);break;
            case "walk": c.drawCircle(14,4,2,p);line(c,p,7,11,11,8,15,9,18,13,21,13);line(c,p,11,8,10,15,6,21);line(c,p,10,15,15,17,17,21);break;
            case "drive": line(c,p,3,13,5,8,8,5,16,5,19,8,21,13,21,18,3,18,3,13);line(c,p,4,13,20,13);c.drawCircle(7,17,1.5f,p);c.drawCircle(17,17,1.5f,p);break;
            case "store": line(c,p,3,9,5,4,19,4,21,9,21,12,18,14,15,12,12,14,9,12,6,14,3,12,3,9,21,9); line(c,p,5,14,5,21,19,21,19,14); line(c,p,9,21,9,16,15,16,15,21); break;
            case "search": c.drawCircle(10,10,6.5f,p); line(c,p,15,15,21,21); break;
            case "locate": c.drawCircle(12,12,7,p); c.drawCircle(12,12,2,p); line(c,p,12,2,12,5); line(c,p,12,19,12,22); line(c,p,2,12,5,12); line(c,p,19,12,22,12); break;
            case "plus": line(c,p,12,5,12,19); line(c,p,5,12,19,12); break;
            case "minus": line(c,p,5,12,19,12); break;
            case "clock": c.drawCircle(12,12,9,p); line(c,p,12,6,12,12,16,15); break;
            case "arrow": line(c,p,5,12,19,12,13,6); line(c,p,19,12,13,18); break;
            case "chevron": line(c,p,6,9,12,15,18,9); break;
            case "brand":
                p.setStyle(Paint.Style.FILL); p.setColor(MainActivity.ON_ACCENT);
                Path b=new Path(); b.moveTo(12,2); b.cubicTo(5,2,3,7,3,11); b.cubicTo(3,17,12,23,12,23);
                b.cubicTo(12,23,21,17,21,11); b.cubicTo(21,6,17,2,12,2); c.drawPath(b,p);
                p.setColor(MainActivity.TEAL); line(c,p,7,14,11,6,13,11,17,8,13,16,11,12,7,14); break;
        }
    }
}
