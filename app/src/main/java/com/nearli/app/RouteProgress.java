package com.nearli.app;

import java.util.List;

/** Estimates progress along the returned route while keeping the step index monotonic. */
final class RouteProgress {
    static final class Snapshot {
        final int step;
        final double metersToStep;
        final boolean offRoute, arrived;
        Snapshot(int step,double metersToStep,boolean offRoute,boolean arrived){
            this.step=step;this.metersToStep=metersToStep;this.offRoute=offRoute;this.arrived=arrived;
        }
    }
    private final List<double[]> points;
    private final List<RouteSource.Step> steps;
    private final double[] distance;
    private int segment,step;
    private double traveled;
    RouteProgress(RouteSource.Result route){
        points=route.points;steps=route.steps;distance=new double[points.size()];
        for(int i=1;i<points.size();i++){
            double[] a=points.get(i-1),b=points.get(i);
            distance[i]=distance[i-1]+meters(a[0],a[1],b[0],b[1]);
        }
    }
    static double meters(double a,double b,double c,double d){
        double r=Math.PI/180,dy=(c-a)*r,dx=wrap(d-b)*r;
        double h=Math.sin(dy/2)*Math.sin(dy/2)+Math.cos(a*r)*Math.cos(c*r)*Math.sin(dx/2)*Math.sin(dx/2);
        return 12742000*Math.asin(Math.sqrt(Math.max(0,Math.min(1,h))));
    }
    private static double wrap(double d){return ((d+540)%360)-180;}
    Snapshot update(double lat,double lng,double accuracy,boolean walking){
        double best=Double.POSITIVE_INFINITY,along=traveled;int nearest=segment;
        double cos=Math.max(.01,Math.cos(Math.toRadians(lat)));
        for(int i=Math.max(0,segment-2);i<Math.min(points.size()-1,segment+500);i++){
            double[] a=points.get(i),b=points.get(i+1);
            double ax=wrap(a[1]-lng)*cos,ay=a[0]-lat;
            double bx=ax+wrap(b[1]-a[1])*cos,by=b[0]-lat;
            double vx=bx-ax,vy=by-ay,den=vx*vx+vy*vy;
            double t=den==0?0:Math.max(0,Math.min(1,-(ax*vx+ay*vy)/den));
            double off=Math.hypot(ax+t*vx,ay+t*vy)*111195;
            double at=distance[i]+t*(distance[i+1]-distance[i]);
            if(at+35<traveled)continue;
            if(off+0.75<best){best=off;along=at;nearest=i;}
        }
        boolean offRoute=best>Math.max(80,accuracy*1.5);
        if(!offRoute&&accuracy<=100){
            segment=Math.max(segment,nearest);traveled=Math.max(traveled,along);
            double threshold=walking?12:25;
            while(step+1<steps.size()&&distance[steps.get(step+1).pointIndex]<=traveled+threshold)step++;
        }
        double total=distance[distance.length-1];
        boolean arrived=accuracy<=100&&traveled>=total*.9&&
            meters(lat,lng,points.get(points.size()-1)[0],points.get(points.size()-1)[1])<25;
        double remaining=steps.isEmpty()?0:Math.max(0,distance[steps.get(step).pointIndex]-traveled);
        return new Snapshot(step,remaining,offRoute,arrived);
    }
}
