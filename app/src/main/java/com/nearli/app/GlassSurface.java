package com.nearli.app;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.view.View;
import java.util.function.BooleanSupplier;

/** A tinted surface over a blurred copy of the map on Android 12 and newer. */
final class GlassSurface extends Drawable {
    private final View owner;
    private final NearliMap map;
    private final BooleanSupplier showMap;
    private final int tint;
    private final float radius,blur;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect=new RectF();
    private final Path clip=new Path();
    private final int[] ownerPos=new int[2],mapPos=new int[2];
    private android.graphics.RenderNode blurNode;
    private int lastX=Integer.MIN_VALUE,lastY,lastW,lastH;
    GlassSurface(View owner,NearliMap map,int color,float radius,BooleanSupplier showMap){
        this.owner=owner;this.map=map;this.tint=color;this.radius=radius;this.showMap=showMap;
        blur=14*owner.getResources().getDisplayMetrics().density;
    }
    @Override public void draw(Canvas c){
        rect.set(getBounds());if(rect.isEmpty())return;
        int save=c.save();clip.reset();clip.addRoundRect(rect,radius,radius,Path.Direction.CW);c.clipPath(clip);
        boolean blurred=false;
        if(Build.VERSION.SDK_INT>=31&&c.isHardwareAccelerated()&&showMap.getAsBoolean()&&map.isShown()){
            android.graphics.RenderNode source=map.glassMapNode();
            if(source!=null&&source.hasDisplayList()){
                owner.getLocationInWindow(ownerPos);map.getLocationInWindow(mapPos);
                int x=mapPos[0]-ownerPos[0],y=mapPos[1]-ownerPos[1];
                int w=getBounds().width(),h=getBounds().height(),pad=(int)Math.ceil(blur*3);
                if(blurNode==null){
                    blurNode=new android.graphics.RenderNode("Frosted map");
                    blurNode.setRenderEffect(android.graphics.RenderEffect.createBlurEffect(blur,blur,android.graphics.Shader.TileMode.CLAMP));
                }
                if(x!=lastX||y!=lastY||w!=lastW||h!=lastH||!blurNode.hasDisplayList()){
                    blurNode.setPosition(-pad,-pad,w+pad,h+pad);
                    android.graphics.RecordingCanvas recording=blurNode.beginRecording();
                    try{recording.translate(x+pad,y+pad);recording.drawRenderNode(source);}
                    finally{blurNode.endRecording();}
                    lastX=x;lastY=y;lastW=w;lastH=h;
                }
                c.drawRenderNode(blurNode);blurred=true;
            }
        }
        paint.setStyle(Paint.Style.FILL);
        int alpha=blurred?205:238;
        paint.setColor((tint&0x00ffffff)|(alpha<<24));c.drawRect(rect,paint);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1);
        paint.setColor((Color.luminance(tint)>.5?0x50ffffff:0x35ffffff));
        rect.inset(.5f,.5f);c.drawRoundRect(rect,radius,radius,paint);c.restoreToCount(save);
    }
    @Override public void setAlpha(int alpha){}
    @Override public void getOutline(android.graphics.Outline outline){
        outline.setRoundRect(getBounds(),radius);
    }
    @Override public void setColorFilter(ColorFilter filter){}
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
