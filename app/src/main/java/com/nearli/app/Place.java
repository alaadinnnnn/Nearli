package com.nearli.app;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class Place {
    static final String[] KEYS={"markets","pharmacies","food","florists","services","hospitals","atms","fuel","malls","shops"};
    static final String[] LABELS={"Markets","Pharmacies","Restaurants","Florists","Services","Hospitals","ATMs","Fuel stations","Shopping malls","Shops"};
    static final String[] GENERIC_NAMES={"Market","Pharmacy","Food and drink","Florist","Service","Hospital or clinic","ATM","Fuel station","Shopping mall","Shop"};
    static final String[] DAYS={"Monday","Tuesday","Wednesday","Thursday","Friday","Saturday","Sunday"};
    double id,lat,lng,confirmed;
    String name,category,address,status,osmLink="",hoursText="",phone="",website="",zone="Asia/Damascus";
    boolean osm,hasPhoto;
    JSONArray hours,exceptions;

    Place(JSONObject o)throws JSONException{
        id=o.getDouble("id");name=o.getString("name");category=o.getString("category");
        address=o.optString("address","");lat=o.getDouble("lat");lng=o.getDouble("lng");
        confirmed=o.optDouble("confirmed",0);status=o.optString("status","unknown");
        hours=o.optJSONArray("hours");if(hours==null)hours=new JSONArray();
        osm=o.optBoolean("osm");osmLink=o.optString("osmLink","");hoursText=o.optString("hoursText","");
        phone=o.optString("phone","");website=o.optString("website","");
        exceptions=o.optJSONArray("exceptions");if(exceptions==null)exceptions=new JSONArray();
        zone=o.optString("zone","Asia/Damascus");hasPhoto=o.optBoolean("hasPhoto");
    }
    String communityKey(){
        if(!osm)return id>0&&id<1e12?"shop:"+(long)id:"";
        String[] parts=osmLink.split("/");
        if(parts.length<2)return "";
        String type=parts[parts.length-2],number=parts[parts.length-1];
        return type.matches("node|way|relation")&&number.matches("[1-9][0-9]{0,17}")?"osm:"+type+":"+number:"";
    }
    int categoryIndex(){
        for(int i=0;i<KEYS.length;i++)if(KEYS[i].equals(category))return i;
        return 0;
    }
    static int searchCategory(String query){
        String q=query.trim().toLowerCase(java.util.Locale.ROOT);
        String[] aliases={"market|markets|supermarket|grocery|سوق|أسواق|بقالة",
            "pharmacy|pharmacies|صيدلية|صيدليات","restaurant|restaurants|cafe|مطعم|مطاعم",
            "florist|florists|flowers|محل زهور|محلات زهور","service|services|خدمات",
            "hospital|hospitals|clinic|مستشفى|مستشفيات|عيادة","atm|atms|صراف آلي|صرافات آلية",
            "fuel|fuel station|fuel stations|gas station|محطة وقود|محطات وقود",
            "mall|malls|shopping mall|shopping malls|مركز تسوق|مراكز تسوق","shop|shops|محل|محلات"};
        for(int i=0;i<aliases.length;i++)for(String alias:aliases[i].split("\\|"))if(alias.equals(q))return i;
        return -1;
    }
    String liveStatus(){
        return osm||confirmed<=0||System.currentTimeMillis()/1000.0-confirmed>10800||
            !(status.equals("open")||status.equals("closed"))?"unknown":status;
    }
    /** Returns a schedule estimate in the shop's time zone, or null if hours are incomplete. */
    Boolean scheduledOpen(java.time.Instant instant){
        if(osm||hours.length()!=7)return null;
        try{
            java.time.ZonedDateTime now=instant.atZone(java.time.ZoneId.of(zone));
            java.time.LocalDate date=now.toLocalDate();
            int minute=now.getHour()*60+now.getMinute();
            JSONObject special=null;
            for(int i=0;i<exceptions.length();i++){
                JSONObject h=exceptions.optJSONObject(i);
                if(h!=null&&date.toString().equals(h.optString("date")))special=h;
            }
            JSONObject today=special!=null?special:hours.getJSONObject(now.getDayOfWeek().getValue()-1);
            if(!today.optBoolean("closed")){
                int a=minuteOfDay(today.getString("open")),b=minuteOfDay(today.getString("close"));
                if(a==b||b>a&&minute>=a&&minute<b||b<a&&minute>=a)return true;
            }
            if(special!=null)return false;
            java.time.LocalDate yesterday=date.minusDays(1);
            JSONObject prev=null;
            for(int i=0;i<exceptions.length();i++){
                JSONObject h=exceptions.optJSONObject(i);
                if(h!=null&&yesterday.toString().equals(h.optString("date")))prev=h;
            }
            if(prev==null)prev=hours.getJSONObject(yesterday.getDayOfWeek().getValue()-1);
            if(!prev.optBoolean("closed")){
                int a=minuteOfDay(prev.getString("open")),b=minuteOfDay(prev.getString("close"));
                if(b<a&&minute<b)return true;
            }
            return false;
        }catch(Exception e){return null;}
    }
    private static int minuteOfDay(String s){
        java.time.LocalTime t=java.time.LocalTime.parse(s);return t.getHour()*60+t.getMinute();
    }
    String displayName(){return name;}
    String displayAddress(){return address.isEmpty()?Words.t("Address not listed"):address;}
    String statusLabel(){
        switch(liveStatus()){
            case "open":return Words.t("Open now");
            case "closed":return Words.t("Closed");
            default:return Words.t("Unconfirmed");
        }
    }
    String age(){
        if(osm)return Words.t("From OpenStreetMap");
        long mins=Math.max(0,(long)((System.currentTimeMillis()/1000.0-confirmed)/60));
        return Words.age(mins);
    }
    static double distance(double lat1,double lng1,double lat2,double lng2){
        double r=Math.PI/180,a=Math.sin((lat2-lat1)*r/2),b=Math.sin((lng2-lng1)*r/2);
        double h=a*a+Math.cos(lat1*r)*Math.cos(lat2*r)*b*b;
        return 6371*2*Math.atan2(Math.sqrt(Math.max(0,h)),Math.sqrt(Math.max(0,1-h)));
    }
    static JSONArray defaultHours(String open,String close){
        JSONArray a=new JSONArray();
        try{for(int i=0;i<7;i++)a.put(new JSONObject().put("closed",false).put("open",open).put("close",close));}
        catch(JSONException ignored){}
        return a;
    }
}
