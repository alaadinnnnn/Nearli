package com.nearli.app;

import android.content.Context;
import android.os.SystemClock;
import android.util.LruCache;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.GZIPInputStream;

/** Loads OpenFreeMap TileJSON and only the vector tiles currently visible. */
final class VectorMapData {
    private static final ExecutorService NETWORK=Executors.newFixedThreadPool(4);
    private static final LruCache<String,VectorTile> CACHE=new LruCache<>(160);
    private final Set<String> loading=ConcurrentHashMap.newKeySet();
    private final ConcurrentHashMap<String,Long> failures=new ConcurrentHashMap<>();
    private final String metadata;
    private final File root;
    private final Runnable changed;
    private final OfflineArea offline;
    private volatile String template;
    private volatile JSONObject tilejson;
    private volatile File directory;
    private volatile int maxZoom=14;
    private volatile boolean starting,sourceFailed,tms;
    private volatile Set<String> needed=java.util.Collections.emptySet();
    VectorMapData(Context c,Runnable changed){
        metadata=c.getString(R.string.map_tile_metadata);
        root=new File(c.getCacheDir(),"vector-map");this.changed=changed;offline=new OfflineArea(c);
        try{JSONObject saved=offline.metadata(metadata);if(saved!=null)activate(saved);}catch(Exception ignored){}
        start();
    }
    private static HttpURLConnection connect(String address) throws IOException {
        HttpURLConnection c=(HttpURLConnection)new URL(address).openConnection();
        c.setConnectTimeout(12000);c.setReadTimeout(15000);
        c.setRequestProperty("User-Agent","Nearli/6.0 (Android neighborhood map)");
        int code=c.getResponseCode();
        if(code!=200){c.disconnect();throw new IOException("Map service returned "+code);}
        return c;
    }
    private static byte[] read(InputStream input,int limit) throws IOException {
        try(InputStream raw=input){
            java.io.PushbackInputStream in=new java.io.PushbackInputStream(raw,2);
            int a=in.read(),b=in.read();
            if(b>=0)in.unread(b);if(a>=0)in.unread(a);
            InputStream stream=a==31&&b==139?new GZIPInputStream(in):in;
            ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[8192];int count;
            while((count=stream.read(buf))!=-1){
                if(out.size()+count>limit)throw new IOException("Map response too large");
                out.write(buf,0,count);
            }
            return out.toByteArray();
        }
    }
    private synchronized void start(){
        if(starting)return;
        starting=true;sourceFailed=false;
        NETWORK.execute(()->{
            HttpURLConnection conn=null;
            File saved=new File(root,"tilejson-"+Integer.toHexString(metadata.hashCode())+".json");
            try{
                if(template==null&&saved.isFile()){
                    try{
                        JSONObject old=new JSONObject(new String(read(new FileInputStream(saved),1024*1024),StandardCharsets.UTF_8));
                        activate(old);changed.run();
                    }catch(Exception ignored){}
                }
                conn=connect(metadata);
                byte[] bytes=read(conn.getInputStream(),1024*1024);
                activate(new JSONObject(new String(bytes,StandardCharsets.UTF_8)));
                root.mkdirs();
                try(FileOutputStream out=new FileOutputStream(saved)){out.write(bytes);}catch(IOException ignored){}
                trim(root);
            }catch(Exception e){sourceFailed=template==null;}
            finally{if(conn!=null)conn.disconnect();starting=false;changed.run();}
        });
    }
    private void activate(JSONObject info)throws Exception{
        JSONArray tiles=info.getJSONArray("tiles");String url=tiles.getString(0);
        if(!url.startsWith("https://")||!url.contains("{z}")||!url.contains("{x}")||!url.contains("{y}"))
            throw new IOException("Invalid map metadata");
        maxZoom=Math.max(0,Math.min(18,info.optInt("maxzoom",14)));
        tms="tms".equals(info.optString("scheme","xyz"));
        File dir=new File(root,Integer.toHexString(url.hashCode()));dir.mkdirs();directory=dir;template=url;
        tilejson=info;
    }
    String source(){return metadata;}
    JSONObject snapshot(){return tilejson;}
    private byte[] previousTile(File current,String name){
        File[] dirs=root.listFiles();if(dirs==null)return null;
        File best=null;
        for(File dir:dirs){
            if(!dir.isDirectory()||dir.equals(current))continue;
            File f=new File(dir,name);
            if(f.isFile()&&(best==null||f.lastModified()>best.lastModified()))best=f;
        }
        if(best!=null)try{return read(new FileInputStream(best),24*1024*1024);}catch(IOException ignored){}
        return null;
    }
    private static void trim(File dir){
        // Bound the disk cache without prefetching map areas.
        try{
            File[] dirs=dir.listFiles();if(dirs==null)return;
            java.util.ArrayList<File> files=new java.util.ArrayList<>();long total=0;
            for(File d:dirs){File[] list=d.listFiles();if(list!=null)for(File f:list){files.add(f);total+=f.length();}}
            if(total<64L*1024*1024)return;
            files.sort(Comparator.comparingLong(File::lastModified));
            for(File f:files){if(total<48L*1024*1024)break;long length=f.length();if(f.delete())total-=length;}
        }catch(Exception ignored){}
    }
    int maxZoom(){return maxZoom;}
    boolean sourceFailed(){return sourceFailed;}
    boolean ready(){return template!=null;}
    void visible(Set<String> keys){needed=keys;}
    private String cacheKey(String key){return template+"|"+key;}
    VectorTile get(String key){return template==null?null:CACHE.get(cacheKey(key));}
    boolean failed(String key){return failures.containsKey(key)&&!loading.contains(key);}
    void request(String key){
        String url=template;File dir=directory;
        if(url==null||dir==null||CACHE.get(cacheKey(key))!=null)return;
        Long time=failures.get(key);
        if(time!=null&&SystemClock.elapsedRealtime()-time<60000)return;
        if(!loading.add(key))return;
        NETWORK.execute(()->{
            HttpURLConnection conn=null;
            try{
                if(!needed.contains(key))return;
                String[] parts=key.split("/");int z=Integer.parseInt(parts[0]),x=Integer.parseInt(parts[1]),y=Integer.parseInt(parts[2]);
                int ty=tms?(1<<z)-1-y:y;
                String address=url.replace("{z}",parts[0]).replace("{x}",Integer.toString(x)).replace("{y}",Integer.toString(ty));
                String name=z+"_"+x+"_"+y+".pbf";
                File file=new File(dir,name);byte[] bytes=null;
                File pinned=offline.tile(url,key);
                if(pinned!=null)try{bytes=read(new FileInputStream(pinned),24*1024*1024);}catch(IOException ignored){}
                if(bytes==null&&file.isFile()){
                    try{bytes=read(new FileInputStream(file),24*1024*1024);}catch(IOException ignored){}
                }
                if(bytes==null){
                    // Older viewed tiles remain usable while a newer map edition downloads.
                    byte[] previous=previousTile(dir,name);
                    if(previous!=null){
                        try{CACHE.put(url+"|"+key,VectorTile.decode(previous));changed.run();}catch(IOException ignored){}
                    }
                    conn=connect(address);bytes=read(conn.getInputStream(),24*1024*1024);
                    String control=conn.getHeaderField("Cache-Control");
                    if(control==null||!control.toLowerCase(java.util.Locale.ROOT).contains("no-store")){
                        try(FileOutputStream out=new FileOutputStream(file)){out.write(bytes);}catch(IOException ignored){}
                    }
                }
                VectorTile tile=VectorTile.decode(bytes);CACHE.put(url+"|"+key,tile);failures.remove(key);
            }catch(Exception e){
                try{
                    JSONObject saved=offline.metadata(metadata);
                    if(saved!=null&&!url.equals(saved.getJSONArray("tiles").getString(0))){activate(saved);changed.run();}
                }catch(Exception ignored){}
                if(CACHE.get(url+"|"+key)==null)failures.put(key,SystemClock.elapsedRealtime());
            }
            finally{
                if(conn!=null)conn.disconnect();loading.remove(key);
                if(needed.contains(key))changed.run();
            }
        });
    }
    void retry(){failures.clear();start();changed.run();}
}
