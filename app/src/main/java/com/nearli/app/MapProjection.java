package com.nearli.app;

import android.graphics.Matrix;

/** Perspective projection of the map plane, in density independent screen units. */
final class MapProjection {
    private float k,cos=1;
    private float w=1,h=1;
    private boolean tilted=true;
    private final float[] values=new float[9];
    final Matrix matrix=new Matrix();
    void update(float width,float height,float strength){
        w=Math.max(1,width);h=Math.max(1,height);
        strength=Math.max(0,Math.min(1,strength));tilted=strength>.001f;
        k=.62f*strength;cos=1-.28f*strength;
        if(!tilted){matrix.reset();return;}
        values[0]=1;values[1]=-w*k/(2*h);values[2]=w*k/4;
        values[3]=0;values[4]=cos-k/2;values[5]=h/2*(1+k/2-cos);
        values[6]=0;values[7]=-k/h;values[8]=1+k/2;
        matrix.setValues(values);
    }
    float screenX(float x,float y){return tilted?w/2+(x-w/2)/(1-k*(y-h/2)/h):x;}
    float screenY(float y){return tilted?h/2+cos*(y-h/2)/(1-k*(y-h/2)/h):y;}
    float planeY(float y){return tilted?h/2+(y-h/2)/(cos+k*(y-h/2)/h):y;}
    float planeX(float x,float y){return tilted?w/2+(x-w/2)*(1-k*(planeY(y)-h/2)/h):x;}
    boolean tilted(){return tilted;}
}
