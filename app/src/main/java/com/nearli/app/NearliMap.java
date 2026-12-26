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
    private final Listener listener;
    private final float density,slop,minFling,maxFling;
    private final VectorMapData vector;
    private final Paint mapPaint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
    private final Paint routePaint=new Paint(Paint.ANTI_ALIAS_FLAG);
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
    private Place selected;
    // World coordinates at zoom zero, where the world is 256 units wide.
    private double cx,cy,zoom=7;
    private double userX,userY,userAccuracy;
    private boolean hasUser,picking,dragging,scaled;
    private float downX,downY,lastX,lastY;
    private long lastTap;
    private float tapX,tapY;
    private int tileZ=-1,minX,maxX,minY,maxY,lastState=-1,flingX,flingY;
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
        final String key;
        final String[] parents=new String[5];
        final int[] parentX=new int[5],parentY=new int[5];
        Tile(int x,int y,int z){
            this.x=x;this.y=y;this.z=z;int n=1<<z;tx=((x%n)+n)%n;key=z+"/"+tx+"/"+y;
            for(int i=0;i<5&&z-i-1>=0;i++){
                int d=i+1,px=tx>>d,py=y>>d;
                parents[i]=(z-d)+"/"+px+"/"+py;parentX[i]=tx&((1<<d)-1);parentY[i]=y&((1<<d)-1);
            }
        }
    }
    NearliMap(Context c,Listener listener){
        super(c);this.listener=listener;density=getResources().getDisplayMetrics().density;
        darkMap=ThemePalette.dark(c);vector=new VectorMapData(c,this::postInvalidateOnAnimation);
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
    double latitude(){return unproject(cx,cy,0)[0];}
    double longitude(){return unproject(cx,cy,0)[1];}
    boolean localZoom(){return zoom>=13;}
    MapBounds bounds(){
        double halfW=Math.max(1,getWidth()/density)/2/factor(),halfH=Math.max(1,getHeight()/density)/2/factor();
        double north=unproject(cx,cy-halfH,0)[0],south=unproject(cx,cy+halfH,0)[0];
        return new MapBounds(south,(cx-halfW)/256*360-180,north,(cx+halfW)/256*360-180);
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
        routePaint.setColor(0xfff9f8f2);routePaint.setStrokeWidth((float)(9/f));c.drawPath(routePath,routePaint);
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
                Canvas c=new Canvas(icon);c.scale(32/24f,32/24f);Glyph.draw(c,p.category,Color.WHITE);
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
        double old=factor(),z=clampZoom(next),f=Math.pow(2,z);
        double ox=x-getWidth()/density/2,oy=y-getHeight()/density/2;
        position(cx+ox/old-ox/f,cy+oy/old-oy/f);zoom=z;postInvalidateOnAnimation();
    }
    private void updateTiles(int z,int x0,int x1,int y0,int y1){
        if(z==tileZ&&x0==minX&&x1==maxX&&y0==minY&&y1==maxY)return;
        tileZ=z;minX=x0;maxX=x1;minY=y0;maxY=y1;tiles.clear();
        HashSet<String> keys=new HashSet<>();int n=1<<z;
        for(int x=x0;x<=x1;x++)for(int y=Math.max(0,y0);y<=Math.min(n-1,y1);y++){
            Tile t=new Tile(x,y,z);tiles.add(t);keys.add(t.key);
        }
        final double tx=cx*Math.pow(2,z)/256,ty=cy*Math.pow(2,z)/256;
        tiles.sort((a,b)->Double.compare(Math.hypot(a.x+.5-tx,a.y+.5-ty),Math.hypot(b.x+.5-tx,b.y+.5-ty)));
        needed=keys;vector.visible(keys);
    }
    private final ArrayList<VectorTile.Label> mapLabels=new ArrayList<>();
    private final ArrayList<RectF> labelBounds=new ArrayList<>();
    private final android.graphics.Typeface mapFont=android.graphics.Typeface.create("sans-serif-medium",android.graphics.Typeface.NORMAL);
    private void buildClusters(float w,float h,double f){
        for(Cluster group:clusters){group.members.clear();clusterPool.add(group);}
        clusters.clear();clusterGrid.clear();
        if(picking)return;
        for(Marker m:markers){
            float x=(float)(w/2+dx(m.x)*f),y=(float)(h/2+(m.y-cy)*f);
            if(x< -32||x>w+32||y< -32||y>h+32)continue;
            if(selected!=null&&selected.id==m.place.id){
                Cluster single=takeCluster();single.add(m,x,y);clusters.add(single);continue;
            }
            long gx=(long)Math.floor((cx+dx(m.x))*f/52),gy=(long)Math.floor(m.y*f/52);
            long key=(gx<<32)^(gy&0xffffffffL);
            Cluster group=clusterGrid.get(key);
            if(group==null){group=takeCluster();clusterGrid.put(key,group);clusters.add(group);}
            group.add(m,x,y);
        }
    }
    private Cluster takeCluster(){return clusterPool.isEmpty()?new Cluster():clusterPool.remove(clusterPool.size()-1);}
    private void drawLabels(Canvas c,float w,float h){
        mapLabels.sort((a,b)->Integer.compare(a.priority,b.priority));
        labelBounds.clear();
        for(Cluster group:clusters)labelBounds.add(new RectF(group.x-21,group.y-21,group.x+21,group.y+21));
        mapPaint.setTypeface(mapFont);mapPaint.setTextAlign(Paint.Align.CENTER);
        mapPaint.setStrokeJoin(Paint.Join.ROUND);
        for(VectorTile.Label label:mapLabels){
            if(label.x<8||label.x>w-8||label.y<8||label.y>h-8)continue;
            mapPaint.setTextSize(label.size);
            float width=mapPaint.measureText(label.text);
            if(width>Math.min(200,w-12))continue;
            float halfH=(mapPaint.descent()-mapPaint.ascent())/2;
            RectF box=new RectF(label.x-width/2-4,label.y-halfH-3,label.x+width/2+4,label.y+halfH+3);
            if(box.left<2||box.right>w-2)continue;
            boolean overlap=false;
            for(RectF other:labelBounds)if(RectF.intersects(box,other)){overlap=true;break;}
            if(overlap)continue;
            labelBounds.add(box);
            float baseline=label.y-(mapPaint.ascent()+mapPaint.descent())/2;
            mapPaint.setStyle(Paint.Style.STROKE);mapPaint.setStrokeWidth(3.2f);
            mapPaint.setColor(darkMap?0xff242d29:0xfff5f2e9);
            c.drawText(label.text,label.x,baseline,mapPaint);
            mapPaint.setStyle(Paint.Style.FILL);
            mapPaint.setColor(darkMap?0xffe0e5de:label.road?0xff5e5b51:0xff39473e);
            c.drawText(label.text,label.x,baseline,mapPaint);
        }
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);float w=getWidth()/density,h=getHeight()/density;if(w<=0||h<=0)return;
        c.drawColor(darkMap?0xff202825:0xffe7e8df);c.save();c.scale(density,density);
        // Vector geometry and labels are rendered at the current screen resolution.
        int z=Math.min(vector.maxZoom(),(int)Math.floor(zoom)),n=1<<z;
        double base=Math.pow(2,z),f=factor(),s=f/base;
        double left=cx*base-w/(2*s),top=cy*base-h/(2*s);
        updateTiles(z,(int)Math.floor(left/256),(int)Math.floor((left+w/s)/256),
            (int)Math.floor(top/256),(int)Math.floor((top+h/s)/256));
        boolean loaded=false,bad=vector.sourceFailed();
        mapLabels.clear();
        boolean arabic=Words.arabic;
        for(Tile t:tiles){
            float x=(float)((t.x*256-left)*s),y=(float)((t.y*256-top)*s),size=(float)(256*s);
            VectorTile tile=vector.get(t.key);
            if(tile!=null){
                tile.draw(c,mapPaint,x,y,size,(float)zoom,darkMap);
                tile.labels(mapLabels,x,y,size,(float)zoom,arabic);
                loaded=true;continue;
            }
            if(camera==null&&!scaled)vector.request(t.key);
            if(vector.failed(t.key))bad=true;
            for(int i=0;i<t.parents.length;i++){
                if(t.parents[i]==null)break;
                tile=vector.get(t.parents[i]);if(tile==null)continue;
                int divisions=1<<(i+1);
                c.save();c.clipRect(x,y,x+size,y+size);
                tile.draw(c,mapPaint,x-t.parentX[i]*size,y-t.parentY[i]*size,size*divisions,(float)zoom,darkMap);
                c.restore();loaded=true;break;
            }
        }
        buildClusters(w,h,f);drawLabels(c,w,h);drawRoute(c,w,h,f);
        int state=(loaded?1:0)|(bad?2:0);
        if(state!=lastState){lastState=state;final boolean l=loaded,b=bad;post(()->listener.tileState(l,b));}
        if(hasUser){
            float x=(float)(w/2+dx(userX)*f),y=(float)(h/2+(userY-cy)*f);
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
                paint.setColor(Color.WHITE);paint.setTextAlign(Paint.Align.CENTER);paint.setTypeface(mapFont);
                paint.setTextSize(14);float baseline=y-(paint.ascent()+paint.descent())/2;
                c.drawText(Integer.toString(group.members.size()),x,baseline,paint);continue;
            }
            Marker m=group.members.get(0);
            boolean active=selected!=null&&selected.id==m.place.id;float r=active?15+4*selectionProgress:15;
            paint.setStyle(Paint.Style.FILL);
            if(active){paint.setColor(0x5528634f);c.drawCircle(x,y,25,paint);}
            paint.setColor(0xfffffdf7);c.drawCircle(x,y,r+2,paint);
            paint.setColor(m.place.liveStatus().equals("open")?MainActivity.TEAL:0xff52675e);c.drawCircle(x,y,r,paint);
            dest.set(x-r*.67f,y-r*.67f,x+r*.67f,y+r*.67f);paint.setColor(Color.WHITE);c.drawBitmap(m.icon,null,dest,paint);
        }
        if(picking){paint.setColor(0xff28634f);paint.setStrokeWidth(3);c.drawLine(w/2-9,h/2,w/2+9,h/2,paint);c.drawLine(w/2,h/2-9,w/2,h/2+9,paint);}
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
                if(dragging){position(cx-(x-lastX)/factor(),cy-(y-lastY)/factor());postInvalidateOnAnimation();}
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
                        if(picking){double[] ll=unproject(cx+(x-w/2)/factor(),cy+(y-h/2)/factor(),0);listener.picked(ll[0],ll[1]);}
                        else{
                            Cluster hit=null;double best=27;
                            for(Cluster group:clusters){
                                double d=Math.hypot(group.x-x,group.y-y);
                                if(d<best){best=d;hit=group;}
                            }
                            if(hit!=null){
                                if(hit.members.size()==1)listener.selected(hit.members.get(0).place);
                                else if(zoom<17.5){
                                    double targetX=cx+(hit.x-w/2)/factor(),targetY=cy+(hit.y-h/2)/factor();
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
            position(cx+(x-flingX)/density/factor(),cy+(y-flingY)/density/factor());flingX=x;flingY=y;
            postInvalidateOnAnimation();
        }else{flingActive=false;listener.moved(true);}
    }
    @Override protected void onDetachedFromWindow(){cancelCamera();stopFling();if(selectionAnimation!=null)selectionAnimation.cancel();needed=Collections.emptySet();tileZ=-1;super.onDetachedFromWindow();}
    @Override public boolean performClick(){super.performClick();return true;}
}
