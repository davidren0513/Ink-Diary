package com.inkbound.diary;

import java.util.*;

/** Normalize strokes using the captured device posture; never infer posture from pen shapes. */
final class InkDirection {
    /** Undo the writing rotation before either recognition engine sees the original pen trajectory. */
    static List<Ink.Stroke> upright(List<Ink.Stroke> input,int rotation){
        List<Ink.Stroke> output=new ArrayList<>();
        for(Ink.Stroke s:input){Ink.Stroke copy=new Ink.Stroke();for(Ink.Point p:s.points){
            float x=p.x,y=p.y;
            if(rotation==90){x=p.y;y=1-p.x;}else if(rotation==180){x=1-p.x;y=1-p.y;}else if(rotation==270){x=1-p.y;y=p.x;}
            copy.add(x,y,p.pressure,p.time);
        }output.add(copy);}return output;
    }
    static float uprightAspect(float aspect,int rotation){return rotation%180==0?aspect:1/aspect;}
    private InkDirection(){}
}
