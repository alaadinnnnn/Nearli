package com.nearli.app;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.animation.PathInterpolator;
import android.widget.OverScroller;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class NearliMap extends View {
    interface Listener {
        void selected(Place p);
        void cluster(List<Place> places);
        void picked(double lat,double lng);
        void interactionStarted();
        void moved(boolean user);
        void tileState(boolean loaded,boolean failed);
    }
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final RectF dest=new RectF();
    private final RectF planeRect=new RectF();
    private android.graphics.RenderNode glassMapNode;
    @android.annotation.TargetApi(31)
    android.graphics.RenderNode glassMapNode(){
        if(android.os.Build.VERSION.SDK_INT<31)return null;
        if(glassMapNode==null){glassMapNode=new android.graphics.RenderNode("Map backdrop");glassMapNode.setClipToBounds(false);}
        return glassMapNode;
    }
    private final android.graphics.Rect bitmapCrop=new android.graphics.Rect();
    private final Paint bitmapPaint=new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Listener listener;
    private final float density,slop,minFling,maxFling;
    private final VectorMapData vector;
    private final MapRasterCache rasters;
    private final MapProjection projection=new MapProjection();
    private boolean perspective;
    private float tiltProgress;
    private ValueAnimator tiltAnimation;
    private final Paint mapPaint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
    private final Paint routePaint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final android.graphics.PorterDuffColorFilter accentIconTint=
        new android.graphics.PorterDuffColorFilter(MainActivity.ON_ACCENT,android.graphics.PorterDuff.Mode.SRC_IN);
    private final android.graphics.PorterDuffColorFilter markerTint=
        new android.graphics.PorterDuffColorFilter(MainActivity.ACCENT,android.graphics.PorterDuff.Mode.SRC_IN);
    private final android.graphics.PorterDuffColorFilter darkMarkerTint=
        new android.graphics.PorterDuffColorFilter(0xff9ecbff,android.graphics.PorterDuff.Mode.SRC_IN);
    private final android.graphics.Path routePath=new android.graphics.Path();
    private double routeOriginX,routeOriginY;
    private boolean hasRoute;
    private final boolean darkMap;
    private final ScaleGestureDetector scale;
    private final OverScroller scroller;
    private volatile Set<String> needed=Collections.emptySet();
    private final HashMap<String,Bitmap> icons=new HashMap<>();
    private final ArrayList<Marker> markers=new ArrayList<>();
    private final ArrayList<Cluster> clusters=new ArrayList<>();
    private final ArrayList<Cluster> clusterPool=new ArrayList<>();
    private final HashMap<Long,Cluster> clusterGrid=new HashMap<>();
    private List<Place> displayed=Collections.emptyList();
    private final ArrayList<Tile> tiles=new ArrayList<>();
    private final ArrayList<Tile> depthTiles=new ArrayList<>();
    private Place selected;
    // World coordinates at zoom zero, where the world is 256 units wide.
    private double cx,cy,zoom=7;
    private double userX,userY,userAccuracy;
    private boolean hasUser,picking,dragging,scaled;
    private float downX,downY,lastX,lastY;
    private long lastTap;
    private float tapX,tapY;
    private int tileZ=-1,tileSourceZ=-1,minX,maxX,minY,maxY,lastState=-1,flingX,flingY;
    private VelocityTracker velocity;
    private ValueAnimator camera;
    private ValueAnimator selectionAnimation;
    private float selectionProgress=1;
    private boolean flingActive;

    private static final class Marker {
        final Place place; final double x,y; final Bitmap icon;
        Marker(Place p,double x,double y,Bitmap icon){place=p;this.x=x;this.y=y;this.icon=icon;}
    }
    private static final class Cluster {
        final ArrayList<Marker> members=new ArrayList<>();
        float x,y;
        void add(Marker m,float sx,float sy){
            int n=members.size();x=(x*n+sx)/(n+1);y=(y*n+sy)/(n+1);members.add(m);
        }
    }
    private static final class Tile {
        final int x,y,tx,z;
        final String key,sourceKey;
        final int sourceZ;
        MapRasterCache.Raster raster;
        Tile(int x,int y,int z,int sourceZ){
            this.x=x;this.y=y;this.z=z;int n=1<<z;tx=((x%n)+n)%n;key=z+"/"+tx+"/"+y;
            this.sourceZ=sourceZ;int d=z-sourceZ;sourceKey=sourceZ+"/"+(tx>>d)+"/"+(y>>d);
        }
    }
    NearliMap(Context c,Listener listener){
        super(c);this.listener=listener;density=getResources().getDisplayMetrics().density;
        darkMap=ThemePalette.dark(c);vector=new VectorMapData(c,this::postInvalidateOnAnimation);
        rasters=new MapRasterCache(darkMap,Words.arabic,this::postInvalidateOnAnimation);
        perspective=c.getSharedPreferences("nearli",Context.MODE_PRIVATE).getBoolean("map3d",true);
        tiltProgress=perspective?1:0;
        ViewConfiguration vc=ViewConfiguration.get(c);
        slop=vc.getScaledTouchSlop()/density;minFling=vc.getScaledMinimumFlingVelocity();
        maxFling=vc.getScaledMaximumFlingVelocity();scroller=new OverScroller(c);
        double[] initial=project(35.1,38.5,0);cx=initial[0];cy=initial[1];zoom=6;
        setContentDescription(Words.t("Neighborhood map. Drag to move or use the zoom buttons."));
        scale=new ScaleGestureDetector(c,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
            @Override public boolean onScaleBegin(ScaleGestureDetector d){
                scaled=true;cancelCamera();stopFling();return true;
            }
            @Override public boolean onScale(ScaleGestureDetector d){
                zoomAround(zoom+Math.log(d.getScaleFactor())/Math.log(2),d.getFocusX()/density,d.getFocusY()/density);
                return true;
            }
        });
    }
    static double[] project(double lat,double lng,double z){
        double size=256*Math.pow(2,z),s=Math.sin(Math.toRadians(Math.max(-85,Math.min(85,lat))));
        return new double[]{(lng+180)/360*size,(.5-Math.log((1+s)/(1-s))/(4*Math.PI))*size};
    }
    static double[] unproject(double x,double y,double z){
        double size=256*Math.pow(2,z),lon=((x/size*360)%360+360)%360-180;
        double lat=Math.toDegrees(Math.atan(Math.sinh(Math.PI*(1-2*Math.max(0,Math.min(size,y))/size))));
        return new double[]{lat,lon};
    }
    private double factor(){return Math.pow(2,zoom);}
    private double wrap(double x){return ((x%256)+256)%256;}
    private double dx(double x){double d=x-cx;return d-Math.rint(d/256)*256;}
    private double clampZoom(double z){return Math.max(3,Math.min(18,z));}
    private void position(double x,double y){cx=wrap(x);cy=Math.max(0,Math.min(256,y));}
    private void syncProjection(){
        float zoomStrength=(float)Math.max(0,Math.min(1,(zoom-12)/2));
        projection.update(getWidth()/density,getHeight()/density,tiltProgress*zoomStrength);
    }
    private RectF planeBounds(){
        syncProjection();float w=getWidth()/density,h=getHeight()/density;
        float left=Math.min(projection.planeX(0,0),projection.planeX(0,h));
        float right=Math.max(projection.planeX(w,0),projection.planeX(w,h));
        planeRect.set(left,projection.planeY(0),right,projection.planeY(h));return planeRect;
    }
    boolean is3D(){return perspective;}
    void toggle3D(){
        perspective=!perspective;
        getContext().getSharedPreferences("nearli",Context.MODE_PRIVATE).edit().putBoolean("map3d",perspective).apply();
        if(tiltAnimation!=null)tiltAnimation.cancel();
        float target=perspective?1:0;
        if(ValueAnimator.areAnimatorsEnabled()&&!getContext().getSharedPreferences("nearli",Context.MODE_PRIVATE).getBoolean("reduceMotion",false)){
            tiltAnimation=ValueAnimator.ofFloat(tiltProgress,target);
            tiltAnimation.setDuration(400);tiltAnimation.setInterpolator(new PathInterpolator(.2f,0,0,1));
            tiltAnimation.addUpdateListener(a->{tiltProgress=(Float)a.getAnimatedValue();postInvalidateOnAnimation();});
            tiltAnimation.addListener(new AnimatorListenerAdapter(){
                @Override public void onAnimationEnd(Animator a){if(tiltAnimation==a){tiltAnimation=null;listener.moved(true);}}
            });
            tiltAnimation.start();
        }else{tiltProgress=target;invalidate();listener.moved(true);}
        if(perspective&&zoom<13)animateCamera(cx,cy,15,450,true);
    }
    double latitude(){return unproject(cx,cy,0)[0];}
    double longitude(){return unproject(cx,cy,0)[1];}
    boolean localZoom(){return zoom>=13;}
    VectorMapData offlineSource(){return vector;}
    MapBounds bounds(){
        RectF b=planeBounds();double w=getWidth()/density,h=getHeight()/density,f=factor();
        double north=unproject(cx,cy+(b.top-h/2)/f,0)[0],south=unproject(cx,cy+(b.bottom-h/2)/f,0)[0];
        return new MapBounds(south,(cx+(b.left-w/2)/f)/256*360-180,north,(cx+(b.right-w/2)/f)/256*360-180);
    }
    void setUserLocation(double lat,double lng,float accuracy){
        double[] xy=project(lat,lng,0);userX=xy[0];userY=xy[1];userAccuracy=Math.max(0,accuracy);hasUser=true;invalidate();
    }
    void clearUserLocation(){hasUser=false;invalidate();}
    void clearRoute(){hasRoute=false;routePath.reset();invalidate();}
    void showRoute(List<double[]> points){
        if(points.size()<2){clearRoute();return;}
        routePath.reset();
        double minX=Double.POSITIVE_INFINITY,maxX=Double.NEGATIVE_INFINITY,minY=minX,maxY=maxX,previous=0;
        for(int i=0;i<points.size();i++){
            double[] p=points.get(i),xy=project(p[0],p[1],0);
            double x=xy[0],y=xy[1];
            if(i==0){routeOriginX=x;routeOriginY=y;}
            else x+=256*Math.rint((previous-x)/256);
            previous=x;minX=Math.min(minX,x);maxX=Math.max(maxX,x);minY=Math.min(minY,y);maxY=Math.max(maxY,y);
            if(i==0)routePath.moveTo(0,0);
            else routePath.lineTo((float)(x-routeOriginX),(float)(y-routeOriginY));
        }
        hasRoute=true;
        double w=Math.max(80,getWidth()/density-64),h=Math.max(80,getHeight()/density-260);
        double fit=Math.min(w/Math.max(1e-9,maxX-minX),h/Math.max(1e-9,maxY-minY));
        double z=Math.min(16,Math.log(fit)/Math.log(2));
        animateCamera((minX+maxX)/2,(minY+maxY)/2,z,480,false);
    }
    private void drawRoute(Canvas c,float w,float h,double f){
        if(!hasRoute)return;
        c.save();
        c.translate((float)(w/2+dx(routeOriginX)*f),(float)(h/2+(routeOriginY-cy)*f));
        c.scale((float)f,(float)f);
        routePaint.setStyle(Paint.Style.STROKE);routePaint.setStrokeCap(Paint.Cap.ROUND);routePaint.setStrokeJoin(Paint.Join.ROUND);
        routePaint.setColor(darkMap?0xff263238:0xfff9f8f2);routePaint.setStrokeWidth((float)(9/f));c.drawPath(routePath,routePaint);
        routePaint.setColor(MainActivity.TEAL);routePaint.setStrokeWidth((float)(5/f));c.drawPath(routePath,routePaint);
        c.restore();
    }
    void setPlaces(List<Place> list,Place selected){
        boolean changed=this.selected!=selected;this.selected=selected;
        if(changed&&selected!=null){
            if(selectionAnimation!=null)selectionAnimation.cancel();
            boolean animate=ValueAnimator.areAnimatorsEnabled()&&!getContext().getSharedPreferences("nearli",Context.MODE_PRIVATE).getBoolean("reduceMotion",false);
            selectionProgress=animate?0:1;
            if(animate){
                selectionAnimation=ValueAnimator.ofFloat(0,1);selectionAnimation.setDuration(220);
                selectionAnimation.setInterpolator(new PathInterpolator(.2f,0,0,1));
                selectionAnimation.addUpdateListener(a->{selectionProgress=(Float)a.getAnimatedValue();postInvalidateOnAnimation();});
                selectionAnimation.start();
            }
        }
        if(displayed.equals(list)){if(changed)invalidate();return;}
        displayed=new ArrayList<>(list);markers.clear();
        for(Place p:list){
            double[] xy=project(p.lat,p.lng,0);
            Bitmap icon=icons.get(p.category);
            if(icon==null){
                icon=Bitmap.createBitmap(32,32,Bitmap.Config.ARGB_8888);
                Canvas c=new Canvas(icon);c.scale(32/24f,32/24f);Glyph.draw(getContext(),c,p.category,Color.WHITE);
                icons.put(p.category,icon);
            }
            markers.add(new Marker(p,xy[0],xy[1],icon));
        }
        invalidate();
    }
    void center(double lat,double lng){
        cancelCamera();stopFling();double[] xy=project(lat,lng,0);position(xy[0],xy[1]);
        if(zoom<14)zoom=15;invalidate();
    }
    void focus(double lat,double lng,double targetZoom){
        double[] xy=project(lat,lng,0);animateCamera(xy[0],xy[1],targetZoom,620,false);
    }
    void zoom(int delta){
        animateCamera(cx,cy,clampZoom(zoom+delta),300,true);
    }
    void setPicking(boolean value){picking=value;invalidate();}
    void retry(){vector.retry();lastState=-1;invalidate();}
    private void cancelCamera(){if(camera!=null){ValueAnimator a=camera;camera=null;a.cancel();}}
    private void stopFling(){if(flingActive){scroller.forceFinished(true);flingActive=false;}}
    private void animateCamera(double x,double y,double z,long duration,boolean user){
        cancelCamera();stopFling();
        final double sx=cx,sy=cy,sz=zoom,delta=x-cx-Math.rint((x-cx)/256)*256,ez=clampZoom(z);
        boolean motion=ValueAnimator.areAnimatorsEnabled() &&
            !getContext().getSharedPreferences("nearli",Context.MODE_PRIVATE).getBoolean("reduceMotion",false);
        if(!motion){position(x,y);zoom=ez;invalidate();listener.moved(user);return;}
        ValueAnimator a=ValueAnimator.ofFloat(0,1);camera=a;
        a.setDuration(duration);a.setInterpolator(new PathInterpolator(.2f,0f,0f,1f));
        a.addUpdateListener(v->{
            double t=(Float)v.getAnimatedValue();position(sx+delta*t,sy+(y-sy)*t);zoom=sz+(ez-sz)*t;
            postInvalidateOnAnimation();
        });
        a.addListener(new AnimatorListenerAdapter(){
            private boolean canceled;
            @Override public void onAnimationCancel(Animator animation){canceled=true;}
            @Override public void onAnimationEnd(Animator animation){
                if(camera==animation)camera=null;
                if(!canceled){position(x,y);zoom=ez;invalidate();listener.moved(user);}
            }
        });a.start();
    }
    private void zoomAround(double next,float x,float y){
        syncProjection();
        double old=factor(),z=clampZoom(next),f=Math.pow(2,z);
        double ox=projection.planeX(x,y)-getWidth()/density/2,oy=projection.planeY(y)-getHeight()/density/2;
        position(cx+ox/old-ox/f,cy+oy/old-oy/f);zoom=z;postInvalidateOnAnimation();
    }
    private void updateTiles(int z,int x0,int x1,int y0,int y1){
        int sourceZ=Math.min(z,vector.maxZoom());
        if(z==tileZ&&sourceZ==tileSourceZ&&x0==minX&&x1==maxX&&y0==minY&&y1==maxY)return;
        tileSourceZ=sourceZ;
        tileZ=z;minX=x0;maxX=x1;minY=y0;maxY=y1;tiles.clear();
        HashSet<String> keys=new HashSet<>(),sourceKeys=new HashSet<>();int n=1<<z;
        for(int x=x0;x<=x1;x++)for(int y=Math.max(0,y0);y<=Math.min(n-1,y1);y++){
            Tile t=new Tile(x,y,z,sourceZ);tiles.add(t);keys.add(t.key);sourceKeys.add(t.sourceKey);
        }
        final double tx=cx*Math.pow(2,z)/256,ty=cy*Math.pow(2,z)/256;
        tiles.sort((a,b)->Double.compare(Math.hypot(a.x+.5-tx,a.y+.5-ty),Math.hypot(b.x+.5-tx,b.y+.5-ty)));
        needed=keys;vector.visible(sourceKeys);rasters.visible(keys);
        depthTiles.clear();depthTiles.addAll(tiles);
        depthTiles.sort((a,b)->Integer.compare(a.y,b.y));
    }
    private final ArrayList<VectorTile.Label> mapLabels=new ArrayList<>();
    private final ArrayList<VectorTile.Label> labelPool=new ArrayList<>();
    private final ArrayList<RectF> labelBounds=new ArrayList<>();
    private final ArrayList<RectF> boundsPool=new ArrayList<>();
    private int boundsUsed;
    private RectF labelBox(float l,float t,float r,float b){
        if(boundsUsed==boundsPool.size())boundsPool.add(new RectF());
        RectF box=boundsPool.get(boundsUsed++);box.set(l,t,r,b);return box;
    }
    private void addLabel(VectorTile.Label source,float x,float y,float scale,RectF plane){
        float px=x+source.x*scale,py=y+source.y*scale;
        if(!plane.contains(px,py))return;
        int i=mapLabels.size();
        if(i==labelPool.size())labelPool.add(new VectorTile.Label("",0,0,0,0,false));
        VectorTile.Label label=labelPool.get(i);
        label.text=source.text;label.x=projection.screenX(px,py);label.y=projection.screenY(py);
        label.size=source.size;label.priority=source.priority;label.road=source.road;mapLabels.add(label);
    }
    private final android.graphics.Typeface mapFont=android.graphics.Typeface.create("sans-serif-medium",android.graphics.Typeface.NORMAL);
    private void buildClusters(float w,float h,double f){
        for(Cluster group:clusters){group.members.clear();clusterPool.add(group);}
        clusters.clear();clusterGrid.clear();
        if(picking)return;
        for(Marker m:markers){
            float px=(float)(w/2+dx(m.x)*f),py=(float)(h/2+(m.y-cy)*f);
            if(py< -2*h||py>2*h||px< -2*w||px>3*w)continue;
            float x=projection.screenX(px,py),y=projection.screenY(py);
            if(x< -32||x>w+32||y< -32||y>h+32)continue;
            if(selected!=null&&selected.id==m.place.id){
                Cluster single=takeCluster();single.add(m,x,y);clusters.add(single);continue;
            }
            long gx=(long)Math.floor(x/52),gy=(long)Math.floor(y/52);
            long key=(gx<<32)^(gy&0xffffffffL);
            Cluster group=clusterGrid.get(key);
            if(group==null){group=takeCluster();clusterGrid.put(key,group);clusters.add(group);}
            group.add(m,x,y);
        }
    }
    private Cluster takeCluster(){return clusterPool.isEmpty()?new Cluster():clusterPool.remove(clusterPool.size()-1);}
    private void drawLabels(Canvas c,float w,float h){
        mapLabels.sort((a,b)->Integer.compare(a.priority,b.priority));
        labelBounds.clear();boundsUsed=0;
        for(Cluster group:clusters)labelBounds.add(labelBox(group.x-21,group.y-21,group.x+21,group.y+21));
        mapPaint.setTypeface(mapFont);mapPaint.setTextAlign(Paint.Align.CENTER);
        mapPaint.setStrokeJoin(Paint.Join.ROUND);
        for(VectorTile.Label label:mapLabels){
            if(label.x<8||label.x>w-8||label.y<8||label.y>h-8)continue;
            mapPaint.setTextSize(label.size);
            float width=mapPaint.measureText(label.text);
            if(width>Math.min(200,w-12))continue;
            float halfH=(mapPaint.descent()-mapPaint.ascent())/2;
            RectF box=labelBox(label.x-width/2-4,label.y-halfH-3,label.x+width/2+4,label.y+halfH+3);
            if(box.left<2||box.right>w-2)continue;
            boolean overlap=false;
            for(RectF other:labelBounds)if(RectF.intersects(box,other)){overlap=true;break;}
            if(overlap)continue;
            labelBounds.add(box);
            float baseline=label.y-(mapPaint.ascent()+mapPaint.descent())/2;
            mapPaint.setStyle(Paint.Style.STROKE);mapPaint.setStrokeWidth(3.2f);
            mapPaint.setColor(darkMap?0xff283439:0xfff5f2e9);
            c.drawText(label.text,label.x,baseline,mapPaint);
            mapPaint.setStyle(Paint.Style.FILL);
            mapPaint.setColor(darkMap?0xffc7d4d7:label.road?0xff5e5b51:0xff39473e);
            c.drawText(label.text,label.x,baseline,mapPaint);
        }
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);
        if(android.os.Build.VERSION.SDK_INT>=31&&c.isHardwareAccelerated()&&getWidth()>0&&getHeight()>0){
            android.graphics.RenderNode node=glassMapNode();
            node.setPosition(0,0,getWidth(),getHeight());
            android.graphics.RecordingCanvas recording=node.beginRecording();
            try{drawMap(recording);}finally{node.endRecording();}
            c.drawRenderNode(node);
        }else drawMap(c);
    }
    private void drawMap(Canvas c){
        float w=getWidth()/density,h=getHeight()/density;if(w<=0||h<=0)return;
        RectF plane=planeBounds();
        c.drawColor(darkMap?0xff263238:0xffeeeee8);c.save();c.scale(density,density);
        // Draw cached tiles on the GPU; vector geometry is prepared off the UI thread.
        int z=Math.min(18,(int)Math.floor(zoom));
        double base=Math.pow(2,z),f=factor(),s=f/base;
        double left=cx*base-w/(2*s),top=cy*base-h/(2*s);
        updateTiles(z,(int)Math.floor((left+plane.left/s)/256),(int)Math.floor((left+plane.right/s)/256),
            (int)Math.floor((top+plane.top/s)/256),(int)Math.floor((top+plane.bottom/s)/256));
        boolean loaded=false,bad=vector.sourceFailed();
        mapLabels.clear();
        boolean extruded=projection.tilted()&&zoom>=13;
        c.save();c.concat(projection.matrix);c.clipRect(plane);
        for(Tile t:tiles){
            float x=(float)((t.x*256-left)*s),y=(float)((t.y*256-top)*s),size=(float)(256*s);
            t.raster=rasters.get(t.key);
            if(t.raster!=null){
                dest.set(x,y,x+size,y+size);c.drawBitmap(t.raster.ground,null,dest,bitmapPaint);
                for(VectorTile.Label label:t.raster.labels)addLabel(label,x,y,(float)s,plane);
                loaded=true;continue;
            }
            VectorTile tile=vector.get(t.sourceKey);
            if(tile!=null)rasters.request(t.key,tile,z,t.tx,t.y,t.sourceZ);
            else if(camera==null&&!scaled)vector.request(t.sourceKey);
            if(vector.failed(t.sourceKey))bad=true;
            // Reuse a lower zoom tile while the sharper tile is being prepared.
            for(int d=1;d<=4&&z>=d;d++){
                String parent=(z-d)+"/"+(t.tx>>d)+"/"+(t.y>>d);
                MapRasterCache.Raster fallback=rasters.get(parent);if(fallback==null)continue;
                int count=1<<d,step=fallback.ground.getWidth()/count;
                int bx=(t.tx&(count-1))*step,by=(t.y&(count-1))*step;
                bitmapCrop.set(bx,by,bx+step,by+step);dest.set(x,y,x+size,y+size);
                c.drawBitmap(fallback.ground,bitmapCrop,dest,bitmapPaint);loaded=true;break;
            }
        }
        if(extruded){
            bitmapPaint.setAlpha((int)(255*tiltProgress*Math.max(0,Math.min(1,zoom-13))));
            for(Tile t:depthTiles){
                if(t.raster==null||t.raster.buildings==null)continue;
                float x=(float)((t.x*256-left)*s),y=(float)((t.y*256-top)*s),size=(float)(256*s);
                dest.set(x,y,x+size,y+size);c.drawBitmap(t.raster.buildings,null,dest,bitmapPaint);
            }
            bitmapPaint.setAlpha(255);
        }
        drawRoute(c,w,h,f);c.restore();
        buildClusters(w,h,f);drawLabels(c,w,h);
        int state=(loaded?1:0)|(bad?2:0);
        if(state!=lastState){lastState=state;final boolean l=loaded,b=bad;post(()->listener.tileState(l,b));}
        if(hasUser){
            float px=(float)(w/2+dx(userX)*f),py=(float)(h/2+(userY-cy)*f);
            float x=projection.screenX(px,py),y=projection.screenY(py);
            if(x>-100&&x<w+100&&y>-100&&y<h+100){
                double lat=unproject(userX,userY,0)[0];
                float radius=(float)Math.min(Math.max(w,h)*2,Math.max(14,userAccuracy*256*f/(40075016.7*Math.cos(Math.toRadians(lat)))));
                paint.setColor(0x33256b9b);c.drawCircle(x,y,radius,paint);
                paint.setColor(Color.WHITE);c.drawCircle(x,y,9,paint);paint.setColor(0xff256b9b);c.drawCircle(x,y,6,paint);
            }
        }
        if(!picking)for(Cluster group:clusters){
            float x=group.x,y=group.y;
            if(group.members.size()>1){
                paint.setStyle(Paint.Style.FILL);paint.setColor(0xfffffdf7);c.drawCircle(x,y,20,paint);
                paint.setColor(MainActivity.TEAL);c.drawCircle(x,y,17.5f,paint);
                paint.setColor(MainActivity.ON_ACCENT);paint.setTextAlign(Paint.Align.CENTER);paint.setTypeface(mapFont);
                paint.setTextSize(14);float baseline=y-(paint.ascent()+paint.descent())/2;
                c.drawText(Integer.toString(group.members.size()),x,baseline,paint);continue;
            }
            Marker m=group.members.get(0);
            boolean active=selected!=null&&selected.id==m.place.id;float r=active?17+3*selectionProgress:16;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0x33000000);c.drawRoundRect(x-r-1,y-r+2,x+r+1,y+r+3,10,10,paint);
            paint.setColor(darkMap?0xff344b60:0xffdcecff);c.drawRoundRect(x-r,y-r,x+r,y+r,10,10,paint);
            if(active){paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1.7f);
                paint.setColor(darkMap?0xff9ecbff:Color.WHITE);c.drawRoundRect(x-r,y-r,x+r,y+r,10,10,paint);paint.setStyle(Paint.Style.FILL);}
            paint.setColorFilter(darkMap?darkMarkerTint:markerTint);
            dest.set(x-r*.60f,y-r*.60f,x+r*.60f,y+r*.60f);paint.setColor(Color.WHITE);c.drawBitmap(m.icon,null,dest,paint);
            paint.setColorFilter(null);
            if(active){
                paint.setTypeface(mapFont);paint.setTextAlign(Paint.Align.CENTER);paint.setTextSize(12);
                String name=m.place.displayName();float labelY=y+r+15;
                paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(3);paint.setColor(darkMap?0xff263238:0xfff5f4ed);
                c.drawText(name,x,labelY,paint);paint.setStyle(Paint.Style.FILL);paint.setColor(darkMap?0xff9ecbff:MainActivity.ACCENT);
                c.drawText(name,x,labelY,paint);
            }
        }
        if(picking){paint.setColor(MainActivity.ACCENT);paint.setStrokeWidth(3);c.drawLine(w/2-9,h/2,w/2+9,h/2,paint);c.drawLine(w/2,h/2-9,w/2,h/2+9,paint);}
        c.restore();
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        float x=e.getX()/density,y=e.getY()/density;
        if(e.getActionMasked()==MotionEvent.ACTION_DOWN){
            cancelCamera();stopFling();listener.interactionStarted();
            downX=lastX=x;downY=lastY=y;dragging=false;scaled=false;
            if(velocity!=null)velocity.recycle();velocity=VelocityTracker.obtain();
            getParent().requestDisallowInterceptTouchEvent(true);
        }
        if(velocity!=null)velocity.addMovement(e);
        scale.onTouchEvent(e);
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_MOVE:
                if(e.getPointerCount()>1||scaled)return true;
                if(!dragging&&Math.hypot(x-downX,y-downY)>slop)dragging=true;
                if(dragging){
                    syncProjection();
                    float ax=projection.planeX(lastX,lastY),ay=projection.planeY(lastY);
                    float bx=projection.planeX(x,y),by=projection.planeY(y);
                    position(cx-(bx-ax)/factor(),cy-(by-ay)/factor());postInvalidateOnAnimation();
                }
                lastX=x;lastY=y;return true;
            case MotionEvent.ACTION_UP:
                getParent().requestDisallowInterceptTouchEvent(false);
                if(dragging&&!scaled&&velocity!=null){
                    velocity.computeCurrentVelocity(1000,maxFling);
                    float vx=-velocity.getXVelocity(),vy=-velocity.getYVelocity();
                    if(Math.hypot(vx,vy)>minFling&&ValueAnimator.areAnimatorsEnabled()&&
                       !getContext().getSharedPreferences("nearli",Context.MODE_PRIVATE).getBoolean("reduceMotion",false)){
                        flingX=flingY=0;flingActive=true;
                        scroller.fling(0,0,(int)vx,(int)vy,-100000,100000,-100000,100000);postInvalidateOnAnimation();
                    }else listener.moved(true);
                }else if(dragging||scaled){listener.moved(true);postInvalidateOnAnimation();}
                else {
                    long now=SystemClock.uptimeMillis();
                    if(now-lastTap<300&&Math.hypot(x-tapX,y-tapY)<32){
                        zoomAround(zoom+1,x,y);listener.moved(true);lastTap=0;
                    }else{
                        lastTap=now;tapX=x;tapY=y;float w=getWidth()/density,h=getHeight()/density;
                        if(picking){
                            syncProjection();
                            double[] ll=unproject(cx+(projection.planeX(x,y)-w/2)/factor(),
                                cy+(projection.planeY(y)-h/2)/factor(),0);listener.picked(ll[0],ll[1]);
                        }
                        else{
                            Cluster hit=null;double best=27;
                            for(Cluster group:clusters){
                                double d=Math.hypot(group.x-x,group.y-y);
                                if(d<best){best=d;hit=group;}
                            }
                            if(hit!=null){
                                if(hit.members.size()==1)listener.selected(hit.members.get(0).place);
                                else if(zoom<17.5){
                                    syncProjection();
                                    double targetX=cx+(projection.planeX(hit.x,hit.y)-w/2)/factor(),
                                        targetY=cy+(projection.planeY(hit.y)-h/2)/factor();
                                    animateCamera(targetX,targetY,zoom+2,360,true);
                                }else{
                                    ArrayList<Place> places=new ArrayList<>();
                                    for(Marker m:hit.members)places.add(m.place);listener.cluster(places);
                                }
                            }
                        }
                        performClick();
                    }
                }
                scaled=false;
                if(velocity!=null){velocity.recycle();velocity=null;}return true;
            case MotionEvent.ACTION_CANCEL:
                getParent().requestDisallowInterceptTouchEvent(false);
                if(velocity!=null){velocity.recycle();velocity=null;}if(dragging||scaled)listener.moved(true);
                scaled=false;return true;
        }
        return true;
    }
    @Override public void computeScroll(){
        if(!flingActive)return;
        if(scroller.computeScrollOffset()){
            int x=scroller.getCurrX(),y=scroller.getCurrY();
            double pitch=projection.tilted()?.72:1;
            position(cx+(x-flingX)/density/factor(),cy+(y-flingY)/density/factor()/pitch);flingX=x;flingY=y;
            postInvalidateOnAnimation();
        }else{flingActive=false;listener.moved(true);}
    }
    @Override protected void onDetachedFromWindow(){
        cancelCamera();stopFling();if(selectionAnimation!=null)selectionAnimation.cancel();
        if(tiltAnimation!=null){ValueAnimator a=tiltAnimation;tiltAnimation=null;a.cancel();}
        needed=Collections.emptySet();tileZ=-1;super.onDetachedFromWindow();
    }
    @Override public boolean performClick(){super.performClick();return true;}
}
