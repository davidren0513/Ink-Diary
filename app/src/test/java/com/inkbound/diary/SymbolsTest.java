package com.inkbound.diary;
import org.junit.Test;
import java.util.Collections;
import static org.junit.Assert.*;

public class SymbolsTest {
    private Ink.Stroke gesture(Symbols.Kind kind,boolean left,float aspect){
        float[][] p=Symbols.template(kind);Ink.Stroke s=new Ink.Stroke();
        for(int i=1;i<p.length;i++)for(int j=0;j<10;j++){
            float t=j/10f,x=p[i-1][0]*(1-t)+p[i][0]*t,y=p[i-1][1]*(1-t)+p[i][1]*t;
            s.add((left?.08f:.75f)+x*.12f/aspect,.76f+y*.12f,.6f,i*10+j);
        }float[] last=p[p.length-1];s.add((left?.08f:.75f)+last[0]*.12f/aspect,.76f+last[1]*.12f,.6f,999);
        return s;
    }
    @Test public void recognizesAllSymbolsOnPhoneAndTablet(){
        for(float aspect:new float[]{.5f,1.5f})for(Symbols.Kind kind:new Symbols.Kind[]{Symbols.Kind.HISTORY,Symbols.Kind.SETTINGS,Symbols.Kind.GUIDE})
            assertEquals(kind,Symbols.recognize(Collections.singletonList(gesture(kind,false,aspect)),aspect,false));
    }
    @Test public void supportsLeftHandCorner(){assertEquals(Symbols.Kind.SETTINGS,Symbols.recognize(Collections.singletonList(gesture(Symbols.Kind.SETTINGS,true,1)),1,true));}
    @Test public void ordinaryWritingOutsideCornerIsNeverACommand(){Ink.Stroke s=new Ink.Stroke();for(Ink.Point p:gesture(Symbols.Kind.SETTINGS,false,1).points)s.add(p.x-.4f,p.y-.5f,.5f,p.time);assertEquals(Symbols.Kind.NONE,Symbols.recognize(Collections.singletonList(s),1,false));}
    @Test public void straightLineIsNotASymbol(){Ink.Stroke s=new Ink.Stroke();for(int i=0;i<40;i++)s.add(.75f+i*.003f,.78f+i*.002f,.6f,i);assertEquals(Symbols.Kind.NONE,Symbols.recognize(Collections.singletonList(s),1,false));}
    private Ink.Stroke stroke(float... xy){Ink.Stroke s=new Ink.Stroke();for(int i=0;i<xy.length;i+=2)s.add(xy[i],xy[i+1],.6f,i*20);return s;}
    @Test public void fastTriangleNeedsOnlyItsVertices(){assertEquals(Symbols.Kind.SETTINGS,Symbols.recognize(java.util.Arrays.asList(stroke(.70f,.68f,.94f,.89f,.63f,.91f,.71f,.69f)),1,false));}
    @Test public void threePenStrokesInAnyOrderAndDirection(){
        Ink.Stroke a=stroke(.70f,.68f,.63f,.91f),b=stroke(.94f,.89f,.70f,.68f),c=stroke(.63f,.91f,.94f,.89f);
        assertEquals(Symbols.Kind.SETTINGS,Symbols.recognize(java.util.Arrays.asList(c,a,b),1,false));
        assertEquals(Symbols.Kind.SETTINGS,Symbols.recognize(java.util.Arrays.asList(b,c,a),1,false));
    }
    @Test public void triangleAfterOrdinaryTextStillWorks(){assertEquals(Symbols.Kind.SETTINGS,Symbols.recognize(java.util.Arrays.asList(stroke(.2f,.2f,.3f,.3f),stroke(.70f,.68f,.94f,.89f,.63f,.91f,.70f,.68f)),1,false));}
    @Test public void rotatedTriangleAndSmallClosingGap(){assertEquals(Symbols.Kind.SETTINGS,Symbols.recognize(java.util.Arrays.asList(stroke(.63f,.71f,.91f,.80f,.71f,.94f,.64f,.72f)),1,false));}
    @Test public void rectangleCircleAndOpenVDoNotOpenSettings(){
        assertNotEquals(Symbols.Kind.SETTINGS,Symbols.recognize(java.util.Arrays.asList(stroke(.66f,.71f,.91f,.71f,.91f,.94f,.66f,.94f,.66f,.71f)),1,false));
        assertNotEquals(Symbols.Kind.SETTINGS,Symbols.recognize(java.util.Arrays.asList(stroke(.66f,.71f,.8f,.94f,.93f,.71f)),1,false));
        Ink.Stroke circle=new Ink.Stroke();for(int i=0;i<=60;i++)circle.add(.8f+.11f*(float)Math.cos(i*Math.PI/30),.8f+.11f*(float)Math.sin(i*Math.PI/30),.5f,i);
        assertNotEquals(Symbols.Kind.SETTINGS,Symbols.recognize(java.util.Arrays.asList(circle),1,false));
    }
    @Test public void questionHookWithOrWithoutDotNeverOpensGuide(){
        Ink.Stroke hook=stroke(.72f,.77f,.73f,.74f,.78f,.72f,.83f,.74f,.85f,.77f,.84f,.8f,.8f,.83f,.78f,.86f,.78f,.89f);
        Ink.Stroke dot=stroke(.78f,.93f,.781f,.931f);
        assertEquals(Symbols.Kind.NONE,Symbols.recognize(java.util.Arrays.asList(hook),1,false));
        assertEquals(Symbols.Kind.NONE,Symbols.recognize(java.util.Arrays.asList(hook,dot),1,false));
        assertEquals(Symbols.Kind.NONE,Symbols.recognize(java.util.Arrays.asList(stroke(.2f,.4f,.4f,.5f),hook,dot),1,false));
    }
    @Test public void closedStarWorksInBothCornersAndLandscape(){
        for(boolean left:new boolean[]{true,false})for(float aspect:new float[]{.6f,1.78f}){
            Ink.Stroke star=gesture(Symbols.Kind.GUIDE,left,aspect);
            for(int i=0;i<star.points.size();i++){Ink.Point p=star.points.get(i);star.points.set(i,new Ink.Point(p.x+(float)Math.sin(i)*.001f,p.y+(float)Math.cos(i)*.001f,p.pressure,p.time));}
            assertEquals(Symbols.Kind.GUIDE,Symbols.recognize(Collections.singletonList(star),aspect,left));
        }
    }
}
