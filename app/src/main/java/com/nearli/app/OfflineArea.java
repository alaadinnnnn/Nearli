package com.nearli.app;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.concurrent.atomic.AtomicBoolean;

/** One explicitly downloaded area. Tiles are kept outside the evictable map cache. */
final class OfflineArea {
    interface Progress {void update(int done,int total);}
    private final File root;
    private final AtomicBoolean cancelled=new AtomicBoolean();
    private static volatile JSONObject cached;
    private static volatile boolean loaded;
    OfflineArea(Context c){root=new File(c.getFilesDir(),"offline-map");}
    void cancel(){cancelled.set(true);}
    private JSONObject read(File file)throws Exception{
        try(FileInputStream in=new FileInputStream(file)){
            ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[8192];int n;
            while((n=in.read(buf))!=-1){if(out.size()+n>4*1024*1024)throw new IOException();out.write(buf,0,n);}
            return new JSONObject(out.toString("UTF-8"));
        }
    }
    private void write(File file,JSONObject data)throws Exception{
        try(FileOutputStream out=new FileOutputStream(file)){out.write(data.toString().getBytes(StandardCharsets.UTF_8));}
    }
    JSONObject current(){
        if(!loaded)synchronized(OfflineArea.class){
            if(!loaded){try{cached=read(new File(root,"current.json"));}catch(Exception ignored){}loaded=true;}
        }
        return cached;
    }
    private File area(JSONObject info){
        String id=info.optString("directory","");
        if(!id.matches("area-[a-f0-9-]{36}"))return null;
        return new File(root,id);
    }
    File tile(String template,String key){
        JSONObject info=current();if(info==null||!template.equals(info.optString("template")))return null;
        File dir=area(info);if(dir==null||!key.matches("\\d+/\\d+/\\d+"))return null;
        File f=new File(dir,key.replace('/','_')+".pbf");return f.isFile()?f:null;
    }
    JSONObject metadata(String source){
        JSONObject info=current();
        return info!=null&&source.equals(info.optString("source"))?info.optJSONObject("tilejson"):null;
    }
    MapBounds bounds(JSONObject info){
        JSONObject b=info.optJSONObject("bounds");
        return b==null?null:new MapBounds(b.optDouble("south"),b.optDouble("west"),b.optDouble("north"),b.optDouble("east"));
    }
    JSONArray placesIn(MapBounds view){
        JSONObject info=current();if(info==null||view==null)return null;
        MapBounds b=bounds(info);if(b==null)return null;
        double shift=360*Math.rint(((b.west+b.east)-(view.west+view.east))/720);
        if(view.south<b.south||view.north>b.north||view.west+shift<b.west||view.east+shift>b.east)return null;
        return info.optJSONArray("places");
    }
    private static int x(double lon,int z){return (int)Math.floor((lon+180)/360*(1<<z));}
    private static int y(double lat,int z){
        double r=Math.toRadians(Math.max(-85.0511,Math.min(85.0511,lat)));
        return Math.max(0,Math.min((1<<z)-1,(int)Math.floor((1-Math.log(Math.tan(r)+1/Math.cos(r))/Math.PI)/2*(1<<z))));
    }
    private static void remove(File f){
        if(f==null)return;
        if(f.isDirectory()){File[] list=f.listFiles();if(list!=null)for(File child:list)remove(child);}
        f.delete();
    }
    void clear(){
        JSONObject info=current();if(info!=null)remove(area(info));
        new File(root,"current.json").delete();
        cached=null;loaded=true;
    }
    void download(String source,JSONObject tilejson,MapBounds bounds,JSONArray places,Progress progress)throws Exception{
        if(bounds==null||!bounds.reasonable())throw new IOException("Zoom in before downloading.");
        String template=tilejson.getJSONArray("tiles").getString(0);
        URL base=new URL(template);
        if(!base.getProtocol().equals("https")||!base.getHost().equals("tiles.openfreemap.org"))
            throw new IOException("Offline downloads are unavailable for this map provider.");
        int max=Math.min(14,tilejson.optInt("maxzoom",14));
        if(max<12)throw new IOException("Map source has insufficient detail.");
        LinkedHashSet<String> keys=new LinkedHashSet<>();
        for(int z=12;z<=max;z++){
            int n=1<<z,west=x(bounds.west,z),east=x(bounds.east,z),north=y(bounds.north,z),south=y(bounds.south,z);
            for(int xx=west;xx<=east;xx++)for(int yy=north;yy<=south;yy++){
                keys.add(z+"/"+Math.floorMod(xx,n)+"/"+yy);
                if(keys.size()>250)throw new IOException("Zoom in to download a smaller area.");
            }
        }
        if(keys.isEmpty())throw new IOException("No map area selected.");
        root.mkdirs();File dir=new File(root,"area-"+java.util.UUID.randomUUID());dir.mkdirs();
        JSONObject previous=current();boolean committed=false;long total=0;int done=0;
        try{
            boolean tms="tms".equals(tilejson.optString("scheme"));
            for(String key:keys){
                if(cancelled.get())throw new IOException("Download cancelled.");
                String[] parts=key.split("/");int z=Integer.parseInt(parts[0]),xx=Integer.parseInt(parts[1]),yy=Integer.parseInt(parts[2]);
                String url=template.replace("{z}",parts[0]).replace("{x}",parts[1])
                    .replace("{y}",Integer.toString(tms?(1<<z)-1-yy:yy));
                HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();
                c.setConnectTimeout(12000);c.setReadTimeout(15000);c.setInstanceFollowRedirects(false);
                c.setRequestProperty("User-Agent","Nearli-Android/2.0 (user-initiated offline area)");
                File tile=new File(dir,key.replace('/','_')+".pbf");
                try{
                    if(c.getResponseCode()!=200)throw new IOException("Map service unavailable. Try again later.");
                    String control=c.getHeaderField("Cache-Control");
                    if(control!=null&&control.toLowerCase(java.util.Locale.ROOT).contains("no-store"))
                        throw new IOException("This map source does not permit storage.");
                    try(InputStream in=c.getInputStream();FileOutputStream out=new FileOutputStream(tile)){
                        byte[] buf=new byte[8192];int count;
                        while((count=in.read(buf))!=-1){
                            total+=count;if(total>30L*1024*1024)throw new IOException("Area exceeds 30 MB.");
                            out.write(buf,0,count);
                        }
                    }
                }finally{c.disconnect();}
                progress.update(++done,keys.size());
            }
            if(cancelled.get())throw new IOException("Download cancelled.");
            JSONObject b=new JSONObject().put("south",bounds.south).put("west",bounds.west)
                .put("north",bounds.north).put("east",bounds.east);
            JSONObject info=new JSONObject().put("directory",dir.getName()).put("source",source)
                .put("template",template).put("tilejson",tilejson).put("bounds",b).put("places",places);
            File temp=new File(root,"current.tmp");write(temp,info);
            if(!temp.renameTo(new File(root,"current.json")))throw new IOException("Could not save map.");
            cached=info;loaded=true;committed=true;if(previous!=null)remove(area(previous));
        }finally{if(!committed)remove(dir);}
    }
}
