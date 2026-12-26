package com.nearli.app;

import android.net.Uri;
import java.util.Locale;

/** Google Maps URLs for opening live search and navigation on the device. */
final class GoogleMapsLinks {
    private static String coordinates(double lat,double lng){
        return String.format(Locale.US,"%.7f,%.7f",lat,lng);
    }
    static String search(String term,Double lat,Double lng){
        String query=term;
        if(lat!=null&&lng!=null)query+=" near "+coordinates(lat,lng);
        return new Uri.Builder().scheme("https").authority("www.google.com")
            .appendPath("maps").appendPath("search").appendPath("")
            .appendQueryParameter("api","1").appendQueryParameter("query",query).build().toString();
    }
    static String place(double lat,double lng){return search(coordinates(lat,lng),null,null);}
    static String navigate(double lat,double lng,String mode){
        Uri.Builder url=new Uri.Builder().scheme("https").authority("www.google.com")
            .appendPath("maps").appendPath("dir").appendPath("")
            .appendQueryParameter("api","1").appendQueryParameter("destination",coordinates(lat,lng))
            .appendQueryParameter("dir_action","navigate");
        if(mode!=null)url.appendQueryParameter("travelmode",mode);
        return url.build().toString();
    }
}
