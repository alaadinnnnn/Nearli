package com.nearli.app;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.RectF;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;

/** OpenMapTiles vector geometry, kept in 256-unit tile coordinates. */
final class VectorTile {
    static final class Feature {
        String layer, kind, name, arabic, english;
        int type, rank;
        Path path;
        float labelX, labelY;
        float height=10,baseHeight,centerY;
        boolean hide3d;
        final RectF bounds=new RectF();
        final ArrayList<float[]> edges=new ArrayList<>();
    }
    static final class Label {
        String text;
        float x,y,size;
        int priority;
        boolean road;
        Label(String text,float x,float y,float size,int priority,boolean road){
            this.text=text;this.x=x;this.y=y;this.size=size;this.priority=priority;this.road=road;
        }
    }
    final ArrayList<Feature> features=new ArrayList<>();
    private static final class Reader {
        final byte[] data; final int end; int pos;
        Reader(byte[] data,int start,int end){this.data=data;this.pos=start;this.end=end;}
        boolean more(){return pos<end;}
        long number() throws IOException {
            long n=0;
            for(int shift=0;shift<64;shift+=7){
                if(pos>=end)throw new IOException("Truncated vector tile");
                int b=data[pos++]&255;n|=(long)(b&127)<<shift;
                if((b&128)==0)return n;
            }
            throw new IOException("Invalid vector tile");
        }
        int integer() throws IOException {return (int)number();}
        long fixed(int bytes) throws IOException {
            if(end-pos<bytes)throw new IOException("Truncated vector value");
            long value=0;
            for(int i=0;i<bytes;i++)value|=(long)(data[pos++]&255)<<(8*i);
            return value;
        }
        Reader block() throws IOException {
            long len=number();
            if(len<0||len>end-pos)throw new IOException("Invalid vector block");
            Reader r=new Reader(data,pos,pos+(int)len);pos+=(int)len;return r;
        }
        String string() throws IOException {
            Reader r=block();return new String(data,r.pos,r.end-r.pos,StandardCharsets.UTF_8);
        }
        void skip(int wire) throws IOException {
            switch(wire){
                case 0:number();return;
                case 1:pos+=8;break;
                case 2:block();return;
                case 5:pos+=4;break;
                default:throw new IOException("Unsupported vector field");
            }
            if(pos>end)throw new IOException("Invalid vector field");
        }
    }
    private static int rank(String layer){
        switch(layer){
            case "landcover":return 10;
            case "landuse":case "park":return 20;
            case "water":return 30;
            case "waterway":return 35;
            case "aeroway":return 40;
            case "building":return 50;
            case "transportation":return 60;
            case "boundary":return 70;
            default:return 0;
        }
    }
    static VectorTile decode(byte[] bytes) throws IOException {
        VectorTile tile=new VectorTile();Reader r=new Reader(bytes,0,bytes.length);
        while(r.more()){
            int tag=r.integer();
            if((tag>>>3)==3&&(tag&7)==2)tile.layer(r.block());
            else r.skip(tag&7);
        }
        Collections.sort(tile.features,(a,b)->Integer.compare(a.rank,b.rank));
        return tile;
    }
    private void layer(Reader r) throws IOException {
        String name="";int extent=4096;
        ArrayList<String> keys=new ArrayList<>(),values=new ArrayList<>();
        ArrayList<Reader> items=new ArrayList<>();
        while(r.more()){
            int t=r.integer(),field=t>>>3;
            if(field==1)name=r.string();
            else if(field==2)items.add(r.block());
            else if(field==3)keys.add(r.string());
            else if(field==4)values.add(value(r.block()));
            else if(field==5)extent=r.integer();
            else r.skip(t&7);
        }
        if(extent<=0)return;
        int order=rank(name);
        if(order==0&&!name.equals("place")&&!name.equals("transportation_name")&&
            !name.equals("water_name")&&!name.equals("waterway_name"))return;
        for(Reader item:items){
            Feature f=feature(item,name,order,extent,keys,values);
            if(f!=null)features.add(f);
        }
    }
    private static String value(Reader r) throws IOException {
        String v="";
        while(r.more()){
            int t=r.integer();
            if((t>>>3)==1&&(t&7)==2)v=r.string();
            else if((t>>>3)==2&&(t&7)==5)v=Float.toString(Float.intBitsToFloat((int)r.fixed(4)));
            else if((t>>>3)==3&&(t&7)==1)v=Double.toString(Double.longBitsToDouble(r.fixed(8)));
            else if((t>>>3)>=4&&(t>>>3)<=7&&(t&7)==0){
                long n=r.number();v=Long.toString((t>>>3)==6?(n>>>1)^-(n&1):n);
            }
            else r.skip(t&7);
        }
        return v;
    }
    private static int delta(int n){return (n>>>1)^-(n&1);}
    private static Feature feature(Reader r,String layer,int rank,int extent,
                                   List<String> keys,List<String> values) throws IOException {
        ArrayList<Integer> tags=new ArrayList<>();Reader geometry=null;int type=0;
        while(r.more()){
            int t=r.integer();
            switch(t>>>3){
                case 2:Reader a=r.block();while(a.more())tags.add(a.integer());break;
                case 3:type=r.integer();break;
                case 4:geometry=r.block();break;
                default:r.skip(t&7);
            }
        }
        if(geometry==null||type<1||type>3)return null;
        HashMap<String,String> attrs=new HashMap<>();
        for(int i=0;i+1<tags.size();i+=2){
            int k=tags.get(i),v=tags.get(i+1);
            if(k>=0&&k<keys.size()&&v>=0&&v<values.size())attrs.put(keys.get(k),values.get(v));
        }
        Feature f=new Feature();f.layer=layer;f.type=type;f.rank=rank;
        if(layer.equals("building")){
            float levels=height(attrs,"building:levels",height(attrs,"levels",0));
            f.height=height(attrs,"render_height",height(attrs,"height",levels>0?levels*3:5));
            f.baseHeight=Math.min(f.height,height(attrs,"render_min_height",height(attrs,"min_height",0)));
            String hidden=attrs.getOrDefault("hide_3d","");
            f.hide3d=hidden.equals("1")||hidden.equals("true");
        }
        f.kind=attrs.getOrDefault("class","");f.name=attrs.getOrDefault("name","");
        f.arabic=attrs.getOrDefault("name:ar","");f.english=attrs.getOrDefault("name:en","");
        if(f.name.isEmpty())f.name=attrs.getOrDefault("name:latin","");
        Path path=new Path();path.setFillType(Path.FillType.EVEN_ODD);
        int x=0,y=0;boolean started=false;float unit=256f/extent;
        boolean edges=layer.equals("building")&&type==3;
        float firstX=0,firstY=0,lastX=0,lastY=0;
        while(geometry.more()){
            int cmd=geometry.integer(),id=cmd&7,count=cmd>>>3;
            if(count==0||count>1000000)throw new IOException("Invalid geometry");
            if(id==7){
                if(edges)f.edges.add(new float[]{lastX,lastY,firstX,firstY});
                for(int i=0;i<count;i++)path.close();continue;
            }
            if(id!=1&&id!=2)throw new IOException("Invalid geometry command");
            for(int i=0;i<count;i++){
                x+=delta(geometry.integer());y+=delta(geometry.integer());
                if(edges){
                    float px=x*unit,py=y*unit;
                    if(id==1){firstX=px;firstY=py;}
                    else f.edges.add(new float[]{lastX,lastY,px,py});
                    lastX=px;lastY=py;
                }
                if(id==1||!started){path.moveTo(x*unit,y*unit);started=true;}
                else path.lineTo(x*unit,y*unit);
                if(type==1){f.labelX=x*unit;f.labelY=y*unit;}
            }
        }
        if(!started)return null;
        f.path=path;
        if(edges){path.computeBounds(f.bounds,true);f.centerY=f.bounds.centerY();}
        boolean labelLayer=rank==0;
        if(labelLayer&&type==2){
            PathMeasure measure=new PathMeasure(path,false);float[] point=new float[2];
            if(measure.getPosTan(measure.getLength()/2,point,null)){f.labelX=point[0];f.labelY=point[1];}
        }else if(labelLayer&&type==3){
            RectF bounds=new RectF();path.computeBounds(bounds,true);
            f.labelX=bounds.centerX();f.labelY=bounds.centerY();
        }
        return f;
    }
    private static float height(HashMap<String,String> attrs,String key,float fallback){
        try{
            float value=Float.parseFloat(attrs.get(key));
            return Float.isFinite(value)&&value>=0?Math.min(value,300):fallback;
        }catch(Exception e){return fallback;}
    }

    private static boolean is(String s,String... choices){
        for(String choice:choices)if(choice.equals(s))return true;return false;
    }
    private static int color(boolean dark,int light,int night){return dark?night:light;}
    private static void fill(Paint p,int color){p.setStyle(Paint.Style.FILL);p.setColor(color);}
    private static void stroke(Paint p,int color,float width){
        p.setStyle(Paint.Style.STROKE);p.setColor(color);p.setStrokeWidth(width);
        p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
    }
    private static float roadWidth(String kind,float z){
        float base=is(kind,"motorway","trunk")?3.8f:is(kind,"primary")?3.1f:
            is(kind,"secondary")?2.6f:is(kind,"tertiary")?2.2f:
            is(kind,"minor","residential","service","street")?1.65f:1.05f;
        return Math.max(.55f,Math.min(34,base*(float)Math.pow(2,Math.max(-4,z-14))));
    }
    /** Paint geometry in tile space. Widths are specified in screen dp. */
    void draw(Canvas c,Paint p,float x,float y,float size,float z,boolean dark,boolean extruded){
        float scale=size/256f;if(scale<=0)return;
        c.save();c.clipRect(x,y,x+size,y+size);c.translate(x,y);c.scale(scale,scale);
        for(Feature f:features){
            if(f.rank==0||f.rank>=60)continue;
            int col;
            switch(f.layer){
                case "landcover":
                    col=is(f.kind,"wood","forest","grass","grassland","farmland")?
                        color(dark,0xffd6e6cf,0xff30473e):color(dark,0xffe9ece3,0xff2b383b);break;
                case "landuse":
                    col=is(f.kind,"forest","grass","meadow","recreation_ground","cemetery")?
                        color(dark,0xffd6e8cd,0xff30473e):
                        is(f.kind,"industrial","commercial","retail")?color(dark,0xffe8e5de,0xff343b40):
                        color(dark,0xffeeeee8,0xff303a3e);break;
                case "park":col=color(dark,0xffcde4c8,0xff304b40);break;
                case "water":col=color(dark,0xffadd5e9,0xff263f4c);break;
                case "building":
                    if(extruded)continue;
                    if(z<13)continue;col=color(dark,0xffd6d3ca,0xff3d494e);break;
                case "waterway":
                    stroke(p,color(dark,0xff9ecedc,0xff355b69),1.1f/scale);c.drawPath(f.path,p);continue;
                case "aeroway":
                    if(f.type==2){stroke(p,color(dark,0xffc8c5bb,0xff565750),2.5f/scale);c.drawPath(f.path,p);continue;}
                    col=color(dark,0xffdedbd2,0xff44453f);break;
                default:continue;
            }
            fill(p,col);c.drawPath(f.path,p);
        }
        // Draw road casings before their interiors to keep intersections readable.
        for(int pass=0;pass<2;pass++)for(Feature f:features){
            if(!f.layer.equals("transportation")||f.type!=2)continue;
            boolean minor=is(f.kind,"minor","residential","service","street","path","track","footway","cycleway");
            if(z<11&&minor)continue;
            float width=roadWidth(f.kind,z);
            int interior=is(f.kind,"motorway","trunk")?color(dark,0xffe8bb75,0xff80765d):
                is(f.kind,"primary")?color(dark,0xfff1d39b,0xff6d6c5e):
                is(f.kind,"secondary","tertiary")?color(dark,0xfff8e6bd,0xff566167):
                color(dark,0xffffffff,0xff46545b);
            if(pass==0){stroke(p,color(dark,0xffd3d1c9,0xff242e33),(width+Math.max(.35f,width*.4f))/scale);}
            else stroke(p,interior,width/scale);
            c.drawPath(f.path,p);
        }
        for(Feature f:features)if(f.layer.equals("boundary")&&f.type==2){
            stroke(p,color(dark,0xffb7a9b8,0xff665c69),1f/scale);c.drawPath(f.path,p);
        }
        c.restore();
    }
    private final Path wallPath=new Path(), shadedWallPath=new Path();
    private ArrayList<Feature> buildings;
    private final android.graphics.Rect clip=new android.graphics.Rect();
    private synchronized void prepareBuildings(){
        if(buildings!=null)return;
        buildings=new ArrayList<>();
        for(Feature f:features)if(f.layer.equals("building")&&!f.hide3d&&!f.edges.isEmpty())buildings.add(f);
        buildings.sort((a,b)->Float.compare(a.centerY,b.centerY));
    }
    boolean hasBuildings(){prepareBuildings();return !buildings.isEmpty();}
    boolean hasBuildings(float left,float top,float right,float bottom,float liftScale){
        prepareBuildings();
        for(Feature f:buildings){
            if(f.bounds.right>=left&&f.bounds.left<=right&&f.bounds.bottom>=top&&
                f.bounds.top-f.height*liftScale<=bottom)return true;
        }
        return false;
    }
    /** Draw polygon walls and roofs above the projected street layer. */
    synchronized void drawBuildings(Canvas c,Paint p,float x,float y,float size,float pixelsPerMeter,boolean dark){
        prepareBuildings();
        float scale=size/256f;
        if(scale<=0)return;
        c.save();c.translate(x,y);c.scale(scale,scale);
        c.getClipBounds(clip);
        for(Feature f:buildings){
            float lift=f.height*pixelsPerMeter*.85f/scale;
            float base=f.baseHeight*pixelsPerMeter*.85f/scale;
            if(lift<.35f||lift<=base||f.bounds.right<clip.left||f.bounds.left>clip.right||
                f.bounds.bottom<clip.top||f.bounds.top-lift>clip.bottom)continue;
            wallPath.reset();shadedWallPath.reset();
            for(float[] e:f.edges){
                Path side=e[2]-e[0]>=0?wallPath:shadedWallPath;
                side.moveTo(e[0],e[1]-base);side.lineTo(e[2],e[3]-base);
                side.lineTo(e[2],e[3]-lift);side.lineTo(e[0],e[1]-lift);side.close();
            }
            fill(p,dark?0xff45565d:0xffc1beb4);c.drawPath(wallPath,p);
            fill(p,dark?0xff384950:0xffb3b0a7);c.drawPath(shadedWallPath,p);
            c.save();c.translate(0,-lift);
            fill(p,dark?0xff596c73:0xffe7e3da);c.drawPath(f.path,p);
            stroke(p,dark?0xff65777e:0xffd2cfc5,.55f/scale);c.drawPath(f.path,p);
            c.restore();
        }
        c.restore();
    }
    void labels(List<Label> out,float x,float y,float size,float z,boolean arabic){
        float scale=size/256f;
        for(Feature f:features){
            boolean place=f.layer.equals("place"),road=f.layer.equals("transportation_name");
            boolean water=f.layer.equals("water_name")||f.layer.equals("waterway_name");
            if(!place&&!road&&!water)continue;
            if(road&&z<14)continue;
            String name=arabic&&!f.arabic.isEmpty()?f.arabic:!arabic&&!f.english.isEmpty()?f.english:f.name;
            if(name==null||name.isEmpty())continue;
            if(f.labelX<0||f.labelX>=256||f.labelY<0||f.labelY>=256)continue;
            int priority;float textSize;
            if(place){
                priority=is(f.kind,"city","state","country")?0:is(f.kind,"town")?1:2;
                if(z<9&&priority==2)continue;
                textSize=priority==0?16:priority==1?14:13;
            }else {priority=road?4:3;textSize=road?12:13;}
            out.add(new Label(name,x+f.labelX*scale,y+f.labelY*scale,textSize,priority,road));
        }
    }
}
