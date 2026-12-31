package com.inkbound.diary;

import android.graphics.*;
import java.util.*;

/** Smooth, filled nib silhouettes. Original touch samples remain untouched for recognition. */
final class QuillInk {
    private static final class Shape {
        int count;float width,height,nib;boolean finished;Path path;
    }
    private final IdentityHashMap<Ink.Stroke,Shape> cache=new IdentityHashMap<>();
    void clear(){cache.clear();}
    void draw(Canvas canvas,Ink.Stroke stroke,float width,float height,float nib,float density,boolean finished,Paint ink){
        Shape shape=cache.get(stroke);
        if(shape==null||shape.count!=stroke.points.size()||shape.width!=width||shape.height!=height||shape.nib!=nib||shape.finished!=finished){
            shape=new Shape();shape.count=stroke.points.size();shape.width=width;shape.height=height;shape.nib=nib;shape.finished=finished;
            shape.path=outline(stroke,width,height,nib,density,finished);cache.put(stroke,shape);
        }
        Paint.Style style=ink.getStyle();ink.setStyle(Paint.Style.FILL);canvas.drawPath(shape.path,ink);ink.setStyle(style);
    }
    private static Path outline(Ink.Stroke stroke,float width,float height,float nib,float density,boolean finished){
        ArrayList<float[]> raw=new ArrayList<>();float radius=nib*.5f;
        Ink.Point previous=null;
        for(Ink.Point p:stroke.points){
            float x=p.x*width,y=p.y*height;
            if(previous!=null&&Math.hypot(x-previous.x*width,y-previous.y*height)<.25f)continue;
            float speed=previous==null?0:(float)Math.hypot(x-previous.x*width,y-previous.y*height)/density/Math.max(4,p.time-previous.time);
            float pressure=Math.max(.12f,Math.min(1.2f,p.pressure));
            float target=nib*.5f*(.65f+pressure*.65f)*(.76f+.32f/(1+speed*.65f));
            radius=raw.isEmpty()?target:radius*.68f+target*.32f;
            raw.add(new float[]{x,y,radius});previous=p;
        }
        Path path=new Path();if(raw.isEmpty())return path;
        if(raw.size()==1){float[] dot=raw.get(0);path.addCircle(dot[0],dot[1],dot[2]*.8f,Path.Direction.CW);return path;}
        ArrayList<float[]> points=new ArrayList<>();points.add(raw.get(0));
        float[] from=raw.get(0);
        for(int i=1;i<raw.size();i++){
            float[] a=raw.get(i-1),b=raw.get(i);float[] end={(a[0]+b[0])*.5f,(a[1]+b[1])*.5f,(a[2]+b[2])*.5f};
            for(int k=1;k<=3;k++){float t=k/3f,u=1-t;points.add(new float[]{u*u*from[0]+2*u*t*a[0]+t*t*end[0],u*u*from[1]+2*u*t*a[1]+t*t*end[1],u*from[2]+t*end[2]});}
            from=end;
        }
        points.add(raw.get(raw.size()-1));
        int n=points.size();float[] distance=new float[n],leftX=new float[n],leftY=new float[n],rightX=new float[n],rightY=new float[n];
        for(int i=1;i<n;i++)distance[i]=distance[i-1]+(float)Math.hypot(points.get(i)[0]-points.get(i-1)[0],points.get(i)[1]-points.get(i-1)[1]);
        for(int i=0;i<n;i++){
            float[] p=points.get(i),a=points.get(Math.max(0,i-1)),b=points.get(Math.min(n-1,i+1));
            float dx=b[0]-a[0],dy=b[1]-a[1],length=Math.max(.001f,(float)Math.hypot(dx,dy));
            float start=.58f+.42f*Math.min(1,distance[i]/Math.max(1,nib*1.8f));
            float end=finished?.28f+.72f*Math.min(1,(distance[n-1]-distance[i])/Math.max(1,nib*2.6f)):1;
            float angle=(float)Math.atan2(dy,dx),chisel=.82f+.18f*Math.abs((float)Math.sin(angle+Math.PI/4));
            float r=p[2]*Math.min(start,end)*chisel,nx=-dy/length*r,ny=dx/length*r;
            leftX[i]=p[0]+nx;leftY[i]=p[1]+ny;rightX[i]=p[0]-nx;rightY[i]=p[1]-ny;
        }
        path.moveTo(leftX[0],leftY[0]);for(int i=1;i<n;i++)path.lineTo(leftX[i],leftY[i]);
        for(int i=n-1;i>=0;i--)path.lineTo(rightX[i],rightY[i]);path.close();return path;
    }
}
