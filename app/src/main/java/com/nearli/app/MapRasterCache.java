package com.nearli.app;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.LruCache;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Rasterizes visible vector tiles off the UI thread. Labels remain screen-resolution text. */
final class MapRasterCache {
    private static final int RESOLUTION=512;
    private static final ExecutorService WORKERS=Executors.newFixedThreadPool(2);
    static final class Raster {
        final Bitmap ground, buildings;
        final List<VectorTile.Label> labels;
        Raster(Bitmap ground,Bitmap buildings,List<VectorTile.Label> labels){
            this.ground=ground;this.buildings=buildings;this.labels=labels;
        }
        int bytes(){return ground.getByteCount()+(buildings==null?0:buildings.getByteCount());}
    }
    private final LruCache<String,Raster> cache;
    private final Set<String> pending=ConcurrentHashMap.newKeySet();
    private final ConcurrentHashMap<String,Raster> active=new ConcurrentHashMap<>();
    private final Runnable changed;
    private final boolean dark,arabic;
    private volatile Set<String> needed=Collections.emptySet();
    MapRasterCache(boolean dark,boolean arabic,Runnable changed){
        this.dark=dark;this.arabic=arabic;this.changed=changed;
        int limit=(int)Math.max(24L*1024*1024,Math.min(96L*1024*1024,Runtime.getRuntime().maxMemory()/5));
        cache=new LruCache<String,Raster>(limit){
            @Override protected int sizeOf(String key,Raster value){return value.bytes();}
        };
    }
    synchronized void visible(Set<String> keys){
        needed=keys;active.keySet().removeIf(key->!keys.contains(key));
    }
    synchronized Raster get(String key){
        Raster r=active.get(key);if(r!=null)return r;
        r=cache.get(key);if(r!=null&&needed.contains(key))active.put(key,r);return r;
    }
    void request(String key,VectorTile tile,int z,int x,int y,int sourceZ){
        if(cache.get(key)!=null||!pending.add(key))return;
        WORKERS.execute(()->{
            try{
                if(!needed.contains(key))return;
                int difference=z-sourceZ, divisions=1<<difference;
                float offsetX=(x&(divisions-1))*256f,offsetY=(y&(divisions-1))*256f;
                float size=256f*divisions;
                Bitmap ground=Bitmap.createBitmap(RESOLUTION,RESOLUTION,Bitmap.Config.ARGB_8888);
                ground.eraseColor(dark?0xff263238:0xffeeeee8);
                Canvas c=new Canvas(ground);c.scale(RESOLUTION/256f,RESOLUTION/256f);
                Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
                tile.draw(c,paint,-offsetX,-offsetY,size,z,dark,false);
                Bitmap buildings=null;
                if(z>=13&&tile.hasBuildings()){
                    double lat=Math.atan(Math.sinh(Math.PI*(1-2*(y+.5)/(1<<z))));
                    float ppm=(float)(256.0*(1<<z)/(40075016.7*Math.cos(lat)));
                    if(tile.hasBuildings(offsetX/divisions,offsetY/divisions,(offsetX+256)/divisions,
                        (offsetY+256)/divisions,ppm*.85f/divisions)){
                        buildings=Bitmap.createBitmap(RESOLUTION,RESOLUTION,Bitmap.Config.ARGB_8888);
                        Canvas b=new Canvas(buildings);b.scale(RESOLUTION/256f,RESOLUTION/256f);
                        tile.drawBuildings(b,paint,-offsetX,-offsetY,size,ppm,dark);
                    }
                }
                ArrayList<VectorTile.Label> labels=new ArrayList<>();
                tile.labels(labels,-offsetX,-offsetY,size,z,arabic);
                labels.removeIf(label->label.x<0||label.x>=256||label.y<0||label.y>=256);
                Raster raster=new Raster(ground,buildings,labels);cache.put(key,raster);
                synchronized(this){if(needed.contains(key))active.put(key,raster);}
            }finally{
                pending.remove(key);
                if(needed.contains(key))changed.run();
            }
        });
    }
}
