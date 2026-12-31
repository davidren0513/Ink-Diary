package com.inkbound.diary;

import java.util.ArrayList;
import java.util.List;

/** Small deterministic gesture vocabulary, recognized only in the bottom corner. */
public final class Symbols {
    public enum Kind { NONE, HISTORY, SETTINGS, GUIDE }
    public static float[][] template(Kind kind) {
        List<float[]> p=new ArrayList<>();
        if(kind==Kind.HISTORY) {
            for(int i=0;i<=90;i++) { double t=i/90.0*Math.PI*3.4, r=.45*(1-i/105.0); p.add(new float[]{.5f+(float)(r*Math.cos(t)),.5f+(float)(r*Math.sin(t))}); }
        } else if(kind==Kind.SETTINGS) {
            p.add(new float[]{.5f,.04f}); p.add(new float[]{.96f,.92f}); p.add(new float[]{.04f,.92f}); p.add(new float[]{.5f,.04f});
        } else if(kind==Kind.GUIDE) {
            // A closed, one-stroke pentagram cannot be mistaken for a question hook.
            for(int i=0;i<=5;i++){double angle=-Math.PI/2+i*4*Math.PI/5;
                p.add(new float[]{.5f+.46f*(float)Math.cos(angle),.5f+.46f*(float)Math.sin(angle)});}
        }
        return p.toArray(new float[0][]);
    }
    public static boolean inCorner(float x,float y,boolean left){return y>=.62f&&(left?x<=.45f:x>=.55f);}
    public static Kind recognize(List<Ink.Stroke> strokes, float aspect, boolean leftHanded) {
        if(strokes.isEmpty())return Kind.NONE;
        // A command may follow ordinary writing. Only inspect the newest corner strokes.
        List<Ink.Stroke> recent=new ArrayList<>();
        for(int i=strokes.size()-1;i>=0&&recent.size()<3;i--){
            Ink.Stroke s=strokes.get(i);if(s.points.isEmpty())continue;
            float sx=0,sy=0;for(Ink.Point p:s.points){sx+=p.x;sy+=p.y;}
            if(!inCorner(sx/s.points.size(),sy/s.points.size(),leftHanded))break;
            recent.add(0,s);
        }
        // Prefer the complete shape; also tolerate a preceding stray corner stroke.
        for(int from=0;from<recent.size();from++){
            Kind result=classify(recent.subList(from,recent.size()),aspect,leftHanded);
            if(result!=Kind.NONE)return result;
        }
        return Kind.NONE;
    }
    private static Kind classify(List<Ink.Stroke> strokes,float aspect,boolean left){
        List<float[]> points=new ArrayList<>();float minX=1,minY=1,maxX=0,maxY=0;
        Ink.Stroke longest=strokes.get(0);float longestLength=-1,total=0;
        for(Ink.Stroke s:strokes){float length=0;Ink.Point prev=null;
            for(Ink.Point p:s.points){
                if(p.y<.56f||(left?p.x>.5f:p.x<.5f))return Kind.NONE;
                minX=Math.min(minX,p.x);maxX=Math.max(maxX,p.x);minY=Math.min(minY,p.y);maxY=Math.max(maxY,p.y);
                points.add(new float[]{p.x*aspect,p.y});
                if(prev!=null)length+=(float)Math.hypot((p.x-prev.x)*aspect,p.y-prev.y);prev=p;
            }total+=length;if(length>longestLength){longestLength=length;longest=s;}
        }
        float w=(maxX-minX)*aspect,h=maxY-minY,scale=Math.max(w,h);
        if(w<.018f||h<.018f||points.size()<3)return Kind.NONE;
        if(triangle(points,strokes,aspect,scale,total))return Kind.SETTINGS;
        // Commands are continuous; reject unrelated extra strokes.
        if(total-longestLength>scale*.35f)return Kind.NONE;
        List<float[]> path=new ArrayList<>();for(Ink.Point p:longest.points)path.add(new float[]{p.x*aspect,p.y});
        if(path.size()<3)return Kind.NONE;
        float[][] normalized=normalize(path.toArray(new float[0][]));Kind best=Kind.NONE;float bestScore=Float.MAX_VALUE;
        for(Kind kind:new Kind[]{Kind.HISTORY,Kind.GUIDE})for(int mirror:new int[]{1,-1})for(int reverse:new int[]{1,-1}){
            if(kind==Kind.GUIDE&&dist(path.get(0),path.get(path.size()-1))>scale*.20f)continue;
            float[][] source=template(kind),candidate=new float[source.length][2];
            for(int i=0;i<source.length;i++){float[] a=source[reverse==1?i:source.length-1-i];candidate[i]=new float[]{a[0]*mirror,a[1]};}
            float[][] target=normalize(candidate);
            for(int rotation=kind==Kind.GUIDE?-180:-20;rotation<=(kind==Kind.GUIDE?180:20);rotation+=10){double angle=Math.toRadians(rotation);float score=0;
                for(int i=0;i<64;i++){float tx=(float)(target[i][0]*Math.cos(angle)-target[i][1]*Math.sin(angle)),ty=(float)(target[i][0]*Math.sin(angle)+target[i][1]*Math.cos(angle));score+=(float)Math.hypot(normalized[i][0]-tx,normalized[i][1]-ty);}
                score/=64;if(score<bestScore){bestScore=score;best=kind;}
            }
        }
        return bestScore<.15f?best:Kind.NONE;
    }
    private static boolean triangle(List<float[]> points,List<Ink.Stroke> strokes,float aspect,float scale,float total){
        // Fit a triangle to the convex hull; independent of starting vertex, rotation and stroke order.
        List<float[]> sorted=new ArrayList<>(points);java.util.Collections.sort(sorted,(a,b)->a[0]==b[0]?Float.compare(a[1],b[1]):Float.compare(a[0],b[0]));
        List<float[]> hull=new ArrayList<>();
        for(float[] p:sorted){while(hull.size()>1&&cross(hull.get(hull.size()-2),hull.get(hull.size()-1),p)<=0)hull.remove(hull.size()-1);hull.add(p);}
        int lower=hull.size();
        for(int i=sorted.size()-2;i>=0;i--){float[] p=sorted.get(i);while(hull.size()>lower&&cross(hull.get(hull.size()-2),hull.get(hull.size()-1),p)<=0)hull.remove(hull.size()-1);hull.add(p);}
        if(hull.size()>1)hull.remove(hull.size()-1);if(hull.size()<3)return false;
        float area=area(hull);if(area<scale*scale*.14f)return false;
        while(hull.size()>3){int least=0;float loss=Float.MAX_VALUE;
            for(int i=0;i<hull.size();i++){float v=Math.abs(cross(hull.get((i+hull.size()-1)%hull.size()),hull.get(i),hull.get((i+1)%hull.size())));if(v<loss){loss=v;least=i;}}
            hull.remove(least);
        }
        if(area(hull)/area<.78f)return false;
        float perimeter=dist(hull.get(0),hull.get(1))+dist(hull.get(1),hull.get(2))+dist(hull.get(2),hull.get(0));
        if(total<perimeter*.77f||total>perimeter*1.35f)return false;
        for(float[] p:points){float d=Float.MAX_VALUE;for(int i=0;i<3;i++)d=Math.min(d,segmentDistance(p,hull.get(i),hull.get((i+1)%3)));if(d>scale*.12f)return false;}
        // Every pen-up endpoint needs a mate. This rejects an open V or unfinished triangle.
        List<float[]> ends=new ArrayList<>();for(Ink.Stroke s:strokes){if(s.points.size()<2)return false;Ink.Point a=s.points.get(0),b=s.points.get(s.points.size()-1);ends.add(new float[]{a.x*aspect,a.y});ends.add(new float[]{b.x*aspect,b.y});}
        return paired(ends,new boolean[ends.size()],scale*.23f);
    }
    private static boolean paired(List<float[]> ends,boolean[] used,float tolerance){int first=0;while(first<used.length&&used[first])first++;if(first==used.length)return true;used[first]=true;
        for(int i=first+1;i<used.length;i++)if(!used[i]&&dist(ends.get(first),ends.get(i))<tolerance){used[i]=true;if(paired(ends,used,tolerance))return true;used[i]=false;}used[first]=false;return false;}
    private static float cross(float[] a,float[] b,float[] c){return (b[0]-a[0])*(c[1]-a[1])-(b[1]-a[1])*(c[0]-a[0]);}
    private static float area(List<float[]> h){float a=0;for(int i=0;i<h.size();i++){float[] p=h.get(i),q=h.get((i+1)%h.size());a+=p[0]*q[1]-q[0]*p[1];}return Math.abs(a)/2;}
    private static float segmentDistance(float[] p,float[] a,float[] b){float dx=b[0]-a[0],dy=b[1]-a[1],t=Math.max(0,Math.min(1,((p[0]-a[0])*dx+(p[1]-a[1])*dy)/Math.max(.000001f,dx*dx+dy*dy)));return (float)Math.hypot(p[0]-a[0]-t*dx,p[1]-a[1]-t*dy);}
    static float[][] normalize(float[][] path) {
        float total=0;
        for(int i=1;i<path.length;i++) total+=(float)Math.hypot(path[i][0]-path[i-1][0],path[i][1]-path[i-1][1]);
        float[][] out=new float[64][2]; int segment=1; float used=0;
        for(int i=0;i<64;i++) {
            float target=total*i/63;
            while(segment<path.length-1 && used+dist(path[segment-1],path[segment])<target) { used+=dist(path[segment-1],path[segment]);segment++; }
            float t=Math.min(1,Math.max(0,(target-used)/Math.max(.00001f,dist(path[segment-1],path[segment]))));
            out[i][0]=path[segment-1][0]+(path[segment][0]-path[segment-1][0])*t;
            out[i][1]=path[segment-1][1]+(path[segment][1]-path[segment-1][1])*t;
        }
        float minX=Float.MAX_VALUE,minY=minX,maxX=-minX,maxY=-minX;
        for(float[] p:out) {minX=Math.min(minX,p[0]);minY=Math.min(minY,p[1]);maxX=Math.max(maxX,p[0]);maxY=Math.max(maxY,p[1]);}
        float scale=Math.max(.00001f,Math.max(maxX-minX,maxY-minY));
        for(float[] p:out) {p[0]=(p[0]-(minX+maxX)/2)/scale;p[1]=(p[1]-(minY+maxY)/2)/scale;}
        return out;
    }
    private static float dist(float[] a,float[] b) {return (float)Math.hypot(a[0]-b[0],a[1]-b[1]);}
    private Symbols() {}
}
