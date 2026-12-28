package com.nearli.app;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Requests a route from the deployment's Valhalla service. */
final class RouteSource {
    interface Callback {void done(Result result);}
    static final class Step {
        final String instruction;
        final int type, pointIndex;
        final double kilometers;
        Step(String instruction,int type,int pointIndex,double kilometers){
            this.instruction=instruction;this.type=type;this.pointIndex=pointIndex;this.kilometers=kilometers;
        }
    }
    static final class Result {
        final List<double[]> points;final List<Step> steps;final double kilometers,seconds;
        final String language;
        Result(List<double[]> points,List<Step> steps,double kilometers,double seconds,String language){
            this.points=points;this.steps=steps;this.kilometers=kilometers;this.seconds=seconds;this.language=language;
        }
    }
    private static final ExecutorService WORK=Executors.newSingleThreadExecutor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private final String endpoint;
    private final boolean liveTraffic;
    private volatile int generation;
    RouteSource(Context c){
        endpoint=c.getString(R.string.valhalla_route_url).trim();
        liveTraffic=c.getResources().getBoolean(R.bool.valhalla_live_traffic);
    }
    boolean trafficEnabled(){return liveTraffic;}
    boolean configured(){return endpoint.startsWith("https://");}
    String host(){String host=android.net.Uri.parse(endpoint).getHost();return host==null?"":host;}
    void cancel(){generation++;}
    void request(double fromLat,double fromLng,double toLat,double toLng,boolean walking,Callback callback){
        final int request=++generation;
        final String language=Words.arabic?"ar-SA":"en-US";
        WORK.execute(()->{
            if(request!=generation)return;
            Result result=null;HttpURLConnection conn=null;
            try{
                JSONObject body=new JSONObject();
                JSONArray locations=new JSONArray();
                locations.put(new JSONObject().put("lat",fromLat).put("lon",fromLng));
                locations.put(new JSONObject().put("lat",toLat).put("lon",toLng));
                body.put("locations",locations).put("costing",walking?"pedestrian":"auto")
                    .put("directions_options",new JSONObject().put("units","kilometers").put("language",language));
                if(liveTraffic&&!walking){
                    JSONArray speeds=new JSONArray().put("current").put("predicted").put("constrained").put("freeflow");
                    body.put("date_time",new JSONObject().put("type",0));
                    body.put("costing_options",new JSONObject().put("auto",new JSONObject().put("speed_types",speeds)));
                }
                conn=(HttpURLConnection)new URL(endpoint).openConnection();
                conn.setRequestMethod("POST");conn.setDoOutput(true);
                conn.setConnectTimeout(12000);conn.setReadTimeout(20000);
                conn.setRequestProperty("Content-Type","application/json");
                conn.setRequestProperty("X-Client-Id","Nearli-Android");
                byte[] bytes=body.toString().getBytes(StandardCharsets.UTF_8);
                try(OutputStream out=conn.getOutputStream()){out.write(bytes);}
                if(conn.getResponseCode()!=200)throw new java.io.IOException("Route unavailable");
                ByteArrayOutputStream out=new ByteArrayOutputStream();
                try(InputStream in=conn.getInputStream()){
                    byte[] buf=new byte[8192];int n;
                    while((n=in.read(buf))!=-1){
                        if(out.size()+n>4*1024*1024)throw new java.io.IOException("Route too large");
                        out.write(buf,0,n);
                    }
                }
                JSONObject trip=new JSONObject(out.toString("UTF-8")).getJSONObject("trip");
                JSONObject summary=trip.getJSONObject("summary");
                List<double[]> points=new ArrayList<>();List<Step> steps=new ArrayList<>();
                JSONArray legs=trip.getJSONArray("legs");
                for(int i=0;i<legs.length();i++){
                    JSONObject leg=legs.getJSONObject(i);int offset=points.size();
                    List<double[]> part=decode(leg.getString("shape"));points.addAll(part);
                    JSONArray maneuvers=leg.optJSONArray("maneuvers");
                    if(maneuvers!=null)for(int j=0;j<maneuvers.length();j++){
                        JSONObject m=maneuvers.getJSONObject(j);int index=m.optInt("begin_shape_index",-1);
                        String instruction=m.optString("instruction","").trim();
                        if(index>=0&&index<part.size()&&!instruction.isEmpty())
                            steps.add(new Step(instruction,m.optInt("type",0),offset+index,m.optDouble("length",Double.NaN)));
                    }
                }
                double km=summary.getDouble("length"),seconds=summary.getDouble("time");
                if(points.size()<2||!Double.isFinite(km)||!Double.isFinite(seconds)||km<0||seconds<0)
                    throw new java.io.IOException("Invalid route");
                result=new Result(points,steps,km,seconds,trip.optString("language","en-US"));
            }catch(Exception ignored){}finally{if(conn!=null)conn.disconnect();}
            final Result value=result;
            main.post(()->{if(request==generation)callback.done(value);});
        });
    }
    // Valhalla's default shape encoding uses six decimal places.
    static List<double[]> decode(String shape){
        ArrayList<double[]> points=new ArrayList<>();long lat=0,lon=0;int[] cursor={0};
        while(cursor[0]<shape.length()){
            lat+=component(shape,cursor);lon+=component(shape,cursor);
            double a=lat/1e6,b=lon/1e6;
            if(Math.abs(a)>90||Math.abs(b)>180)throw new IllegalArgumentException("Invalid coordinate");
            points.add(new double[]{a,b});
        }
        return points;
    }
    private static long component(String s,int[] cursor){
        long value=0;int shift=0;
        while(cursor[0]<s.length()&&shift<35){
            int b=s.charAt(cursor[0]++)-63;
            if(b<0||b>63)throw new IllegalArgumentException("Invalid shape");
            value|=(long)(b&31)<<shift;
            if(b<32)return (value&1)!=0?~(value>>1):value>>1;
            shift+=5;
        }
        throw new IllegalArgumentException("Incomplete shape");
    }
}
