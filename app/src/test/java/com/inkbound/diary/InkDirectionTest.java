package com.inkbound.diary;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class InkDirectionTest {
    @Test public void quarterTurnsPreserveTrajectoryPressureAndTime(){
        Ink.Stroke s=new Ink.Stroke();s.add(.12f,.72f,.43f,123);s.add(.4f,.62f,.92f,156);
        for(int angle:new int[]{0,90,180,270}){
            List<Ink.Stroke> restored=InkDirection.upright(InkDirection.upright(Arrays.asList(s),angle),(360-angle)%360);
            for(int i=0;i<2;i++){Ink.Point p=restored.get(0).points.get(i),original=s.points.get(i);assertEquals(original.x,p.x,.00001);assertEquals(original.y,p.y,.00001);assertEquals(original.pressure,p.pressure,0);assertEquals(original.time,p.time);}
        }
    }
}
