package com.nearli.app;

import java.util.Locale;

/** Geographic bounds with longitudes kept continuous across the date line. */
final class MapBounds {
    final double south,west,north,east;
    MapBounds(double south,double west,double north,double east){
        this.south=south;this.west=west;this.north=north;this.east=east;
    }
    static double wrap(double lng){return ((lng+180)%360+360)%360-180;}
    private double near(double lng){return lng+360*Math.rint(((west+east)/2-lng)/360);}
    boolean contains(double lat,double lng){
        double x=near(lng);return lat>=south&&lat<=north&&x>=west&&x<=east;
    }
    boolean covers(MapBounds other){
        if(other==null)return false;
        if(other.north-other.south<(north-south)*.6||other.east-other.west<(east-west)*.6)return false;
        double shift=360*Math.rint(((west+east)-(other.west+other.east))/720);
        double dy=(north-south)*.15,dx=(east-west)*.15;
        return other.south>=south-dy&&other.north<=north+dy&&
            other.west+shift>=west-dx&&other.east+shift<=east+dx;
    }
    boolean reasonable(){return north-south<=.20&&east-west<=.30&&north>south&&east>west;}
    String key(){return String.format(Locale.US,"%.4f,%.4f,%.4f,%.4f",south,west,north,east);}
    private String box(double w,double e){return String.format(Locale.US,"(%.6f,%.6f,%.6f,%.6f)",south,w,north,e);}
    String[] queryBoxes(){
        double w=wrap(west),span=east-west,e=w+span;
        if(e<=180)return new String[]{box(w,e)};
        return new String[]{box(w,180),box(-180,e-360)};
    }
}
