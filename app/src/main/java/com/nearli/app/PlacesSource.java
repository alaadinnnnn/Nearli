package com.nearli.app;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class PlacesSource {
    interface Callback {void done(List<Place> places,String error);}
    private static final ExecutorService WORK=Executors.newSingleThreadExecutor();
    private static final class Entry {
        final long time=SystemClock.elapsedRealtime();final List<Place> places;
        Entry(List<Place> places){this.places=places;}
    }
    private final Handler main=new Handler(Looper.getMainLooper());
    private final LinkedHashMap<String,Entry> cache=new LinkedHashMap<String,Entry>(24,.75f,true){
        @Override protected boolean removeEldestEntry(java.util.Map.Entry<String,PlacesSource.Entry> e){return size()>24;}
    };
    private final Context context;
    private final File savedPlaces;
    private Runnable pending;
    private volatile int generation;
    private long lastRequest=-30000;
    PlacesSource(Context c){context=c.getApplicationContext();savedPlaces=new File(context.getCacheDir(),"place-results");}
    String endpoint(){return context.getSharedPreferences("nearli",Context.MODE_PRIVATE).getString("placesEndpoint",context.getString(R.string.place_data_endpoint));}
    void setEndpoint(String s){context.getSharedPreferences("nearli",Context.MODE_PRIVATE).edit().putString("placesEndpoint",s).apply();cache.clear();cancel();}
    void cancel(){generation++;if(pending!=null)main.removeCallbacks(pending);pending=null;}
    void lookup(MapBounds bounds,int category,String query,Callback cb){
        cancel();final int request=generation;
        String endpoint=endpoint();
        String key=endpoint+"|"+category+"|"+bounds.key()+"|"+query+"|"+Words.arabic;
        Entry hit=cache.get(key);
        if(hit!=null&&SystemClock.elapsedRealtime()-hit.time<600000){cb.done(hit.places,null);return;}
        long delay=Math.max(0,5000-(SystemClock.elapsedRealtime()-lastRequest));
        pending=()->{
            if(request!=generation)return;
            lastRequest=SystemClock.elapsedRealtime();pending=null;final boolean ar=Words.arabic;
            WORK.execute(()->{
                if(request!=generation)return;
                File file=new File(savedPlaces,Integer.toHexString(key.hashCode())+".json");
                List<Place> saved=readSaved(file,key);
                if(saved!=null&&System.currentTimeMillis()-file.lastModified()<600000){
                    final List<Place> fresh=saved;
                    main.post(()->{
                        if(request!=generation)return;
                        cache.put(key,new Entry(fresh));cb.done(fresh,null);
                    });
                    return;
                }
                if(saved==null)saved=readNearbySaved(endpoint,bounds,category,query,ar);
                final List<Place> cached=saved;
                if(cached!=null)main.post(()->{
                    if(request==generation)cb.done(cached,"Showing saved results while updating…");
                });
                List<Place> result=null;String error=null;
                try{result=fetch(endpoint,bounds,category,query,ar);writeSaved(file,key,result,bounds,category,query,endpoint,ar);}
                catch(Busy e){error="Place service is busy. Try again shortly.";}
                catch(Exception e){error="Could not load places. Check your connection and try again.";}
                if(result==null&&cached!=null){result=cached;error="Showing saved results. Check your connection to refresh.";}
                final List<Place> places=result;final String failure=error;
                main.post(()->{
                    if(request!=generation)return;
                    if("Place service is busy. Try again shortly.".equals(failure))lastRequest=SystemClock.elapsedRealtime();
                    if(places!=null&&failure==null)cache.put(key,new Entry(places));cb.done(places,failure);
                });
            });
        };
        main.postDelayed(pending,delay);
    }
    private static JSONObject readRoot(File file){
        if(!file.isFile())return null;
        try(FileInputStream in=new FileInputStream(file)){
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();byte[] buf=new byte[8192];int n;
            while((n=in.read(buf))!=-1){if(bytes.size()+n>5*1024*1024)return null;bytes.write(buf,0,n);}
            return new JSONObject(bytes.toString("UTF-8"));
        }catch(Exception e){return null;}
    }
    private static List<Place> readSaved(File file,String key){
        try{
            JSONObject root=readRoot(file);
            if(root==null||!key.equals(root.getString("query")))return null;
            JSONArray a=root.getJSONArray("places");List<Place> out=new ArrayList<>();
            for(int i=0;i<a.length();i++)out.add(new Place(a.getJSONObject(i)));
            return out;
        }catch(Exception e){return null;}
    }
    private List<Place> readNearbySaved(String endpoint,MapBounds bounds,int category,String query,boolean ar){
        File[] files=savedPlaces.listFiles();if(files==null)return null;
        java.util.Arrays.sort(files,(a,b)->Long.compare(b.lastModified(),a.lastModified()));
        ArrayList<Place> found=new ArrayList<>();java.util.HashSet<Double> ids=new java.util.HashSet<>();
        String[] words=query.toLowerCase(Locale.ROOT).split("\\s+");
        for(File file:files){
            try{
                JSONObject root=readRoot(file);
                if(root==null||!endpoint.equals(root.optString("endpoint"))||ar!=root.optBoolean("arabic"))continue;
                int savedCategory=root.optInt("category",-2);
                if(category>=0&&savedCategory>=0&&category!=savedCategory)continue;
                String term=root.optString("term","");
                if(!term.isEmpty()&&!term.equalsIgnoreCase(query))continue;
                JSONArray a=root.getJSONArray("places");
                for(int i=0;i<a.length()&&found.size()<250;i++){
                    Place p=new Place(a.getJSONObject(i));
                    if(!bounds.contains(p.lat,p.lng)||(category>=0&&p.categoryIndex()!=category)||ids.contains(p.id))continue;
                    String text=(p.name+" "+p.address).toLowerCase(Locale.ROOT);boolean match=true;
                    for(String word:words)if(!text.contains(word)){match=false;break;}
                    if(match){ids.add(p.id);found.add(p);}
                }
                if(found.size()>=250)break;
            }catch(Exception ignored){}
        }
        return found.isEmpty()?null:found;
    }
    private static void writeSaved(File file,String key,List<Place> places,MapBounds bounds,int category,String query,String endpoint,boolean ar){
        try{
            File parent=file.getParentFile();if(parent!=null)parent.mkdirs();
            JSONArray a=new JSONArray();
            for(Place p:places)a.put(new JSONObject().put("id",p.id).put("name",p.name).put("category",p.category)
                .put("address",p.address).put("lat",p.lat).put("lng",p.lng).put("status","unknown")
                .put("osm",true).put("osmLink",p.osmLink).put("hoursText",p.hoursText)
                .put("phone",p.phone).put("website",p.website));
            byte[] bytes=new JSONObject().put("query",key).put("places",a).put("endpoint",endpoint)
                .put("category",category).put("term",query).put("arabic",ar)
                .put("south",bounds.south).put("west",bounds.west).put("north",bounds.north).put("east",bounds.east)
                .toString().getBytes(StandardCharsets.UTF_8);
            try(FileOutputStream out=new FileOutputStream(file)){out.write(bytes);}
            if(parent!=null){
                File[] files=parent.listFiles();
                if(files!=null&&files.length>32){
                    java.util.Arrays.sort(files,java.util.Comparator.comparingLong(File::lastModified));
                    for(int i=0;i<files.length-32;i++)files[i].delete();
                }
            }
        }catch(Exception ignored){}
    }
    private static final class Busy extends Exception {}
    private static final String[][] FILTERS={
            {"[\"shop\"~\"^(supermarket|convenience|grocery|general)$\"]"},
            {"[\"amenity\"=\"pharmacy\"]","[\"healthcare\"=\"pharmacy\"]"},
            {"[\"amenity\"~\"^(restaurant|cafe|fast_food|ice_cream)$\"]","[\"shop\"=\"bakery\"]"},
            {"[\"shop\"=\"florist\"]"},
            {"[\"shop\"~\"^(laundry|dry_cleaning|repair|hairdresser|beauty|car_repair|tailor)$\"]"},
            {"[\"amenity\"~\"^(hospital|clinic)$\"]","[\"healthcare\"~\"^(hospital|clinic)$\"]"},
            {"[\"amenity\"=\"atm\"]"},
            {"[\"amenity\"=\"fuel\"]"},
            {"[\"shop\"~\"^(mall|department_store|shopping_centre)$\"]"},
            {"[\"shop\"]"}
        };
    private static String textFilter(String query){
        if(query.isEmpty())return "";
        StringBuilder filters=new StringBuilder();char slash=(char)92;
        for(String word:query.split("\\s+")){
            if(word.isEmpty())continue;
            StringBuilder regex=new StringBuilder();
            for(char ch:word.toCharArray()){
                if(".^$|?*+()[]{}".indexOf(ch)>=0||ch==slash)regex.append(slash);
                regex.append(ch);
            }
            String escaped=regex.toString().replace(String.valueOf(slash),""+slash+slash)
                .replace("\"",""+slash+"\"");
            filters.append("[~\"^(name|name:ar|name:en|brand|addr:street|addr:city|addr:housenumber)$\"~\"")
                .append(escaped).append("\",i]");
        }
        return filters.toString();
    }
    private static int categoryFor(JSONObject tags){
        String amenity=tags.optString("amenity",""),shop=tags.optString("shop",""),health=tags.optString("healthcare","");
        if(amenity.equals("pharmacy")||health.equals("pharmacy"))return 1;
        if(amenity.equals("hospital")||amenity.equals("clinic")||health.equals("hospital")||health.equals("clinic"))return 5;
        if(amenity.equals("atm"))return 6;
        if(amenity.equals("fuel"))return 7;
        if(shop.equals("florist"))return 3;
        if(shop.matches("mall|department_store|shopping_centre"))return 8;
        if(shop.equals("bakery")||amenity.matches("restaurant|cafe|fast_food|ice_cream"))return 2;
        if(shop.matches("supermarket|convenience|grocery|general"))return 0;
        if(shop.matches("laundry|dry_cleaning|repair|hairdresser|beauty|car_repair|tailor"))return 4;
        return 9;
    }
    private static List<Place> fetch(String endpoint,MapBounds bounds,int category,String query,boolean ar)throws Exception{
        StringBuilder q=new StringBuilder("[out:json][timeout:20];(");
        String match=textFilter(query);
        for(String box:bounds.queryBoxes()){
            for(int i=0;i<FILTERS.length;i++){
                if(category>=0&&category!=i)continue;
                for(String f:FILTERS[i])q.append("nwr").append(f).append(match).append(box).append(";");
            }
        }
        q.append(");out center 250;");
        byte[] body=("data="+URLEncoder.encode(q.toString(),"UTF-8")).getBytes(StandardCharsets.UTF_8);
        HttpURLConnection c=(HttpURLConnection)new URL(endpoint).openConnection();
        try{
            c.setRequestMethod("POST");c.setDoOutput(true);c.setConnectTimeout(12000);c.setReadTimeout(30000);
            c.setRequestProperty("User-Agent","Nearli/4.0 (com.nearli.app; Android)");
            c.setRequestProperty("Content-Type","application/x-www-form-urlencoded; charset=UTF-8");
            try(OutputStream out=c.getOutputStream()){out.write(body);}
            int code=c.getResponseCode();if(code==429||code==406)throw new Busy();
            if(code!=200)throw new java.io.IOException();
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            try(InputStream in=c.getInputStream()){
                byte[] buf=new byte[8192];int n;
                while((n=in.read(buf))!=-1){if(bytes.size()+n>5*1024*1024)throw new java.io.IOException();bytes.write(buf,0,n);}
            }
            JSONObject response=new JSONObject(bytes.toString("UTF-8"));
            if(response.has("remark"))throw new Busy();
            JSONArray elements=response.getJSONArray("elements");
            List<Place> result=new ArrayList<>();java.util.HashSet<Double> ids=new java.util.HashSet<>();
            for(int i=0;i<elements.length();i++){
                JSONObject e=elements.optJSONObject(i);if(e==null)continue;
                JSONObject tags=e.optJSONObject("tags");if(tags==null)continue;
                String name=tags.optString(ar?"name:ar":"name:en","");
                if(name.isEmpty())name=tags.optString("name","");
                if(name.isEmpty())name=tags.optString(ar?"name:en":"name:ar","");
                if(name.isEmpty())name=tags.optString("brand","");
                int foundCategory=category>=0?category:categoryFor(tags);
                if(name.isEmpty())name=Words.t(Place.GENERIC_NAMES[foundCategory],ar);
                JSONObject pos=e.optJSONObject("center");if(pos==null)pos=e;
                double la=pos.optDouble("lat",Double.NaN),lo=pos.optDouble("lon",Double.NaN);
                if(!Double.isFinite(la)||!Double.isFinite(lo))continue;
                String type=e.optString("type"),id=e.optString("id");
                int kind=type.equals("node")?0:type.equals("way")?1:2;
                double placeId=-(e.getLong("id")*3.0+kind);
                if(!ids.add(placeId))continue;
                String street=(tags.optString("addr:housenumber","")+" "+tags.optString("addr:street","")).trim();
                String city=tags.optString("addr:city","");
                String address=street.isEmpty()?city:city.isEmpty()?street:street+", "+city;
                JSONObject o=new JSONObject().put("id",placeId).put("name",name).put("category",Place.KEYS[foundCategory])
                    .put("lat",la).put("lng",lo).put("address",address).put("status","unknown").put("osm",true)
                    .put("osmLink","https://www.openstreetmap.org/"+type+"/"+id)
                    .put("hoursText",tags.optString("opening_hours",""))
                    .put("phone",tags.optString("contact:phone",tags.optString("phone","")))
                    .put("website",tags.optString("contact:website",tags.optString("website","")));
                result.add(new Place(o));
            }
            return result;
        }finally{c.disconnect();}
    }
}
