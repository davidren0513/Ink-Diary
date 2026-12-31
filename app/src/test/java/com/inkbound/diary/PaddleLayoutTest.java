package com.inkbound.diary;

import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
public class PaddleLayoutTest {
    private Ink.Stroke stroke(float x,float y,float xx,float yy){Ink.Stroke s=new Ink.Stroke();s.add(x,y,.6f,0);s.add(xx,yy,.6f,10);return s;}
    @Test public void horizontalStrokesOfOneCharacterStayTogether(){
        List<Ink.Stroke> strokes=Arrays.asList(stroke(.2f,.2f,.3f,.2f),stroke(.18f,.23f,.32f,.23f));
        assertEquals(1,PaddleHandwriting.lines(strokes,1).size());
    }
    @Test public void separatesRowsEvenWhenTheirStrokesArriveOutOfOrder(){
        Ink.Stroke top=stroke(.2f,.2f,.2f,.3f),bottom=stroke(.2f,.45f,.2f,.55f),crossbar=stroke(.2f,.25f,.3f,.25f);
        List<List<Ink.Stroke>> rows=PaddleHandwriting.lines(Arrays.asList(bottom,top,crossbar),1);
        assertEquals(2,rows.size());assertTrue(rows.get(0).contains(top));assertTrue(rows.get(0).contains(crossbar));assertEquals(bottom,rows.get(1).get(0));
    }
    @Test public void trajectoryLinesMergeLateConnectionsAndKeepOriginalPenOrder(){
        Ink.Stroke top=stroke(.2f,.2f,.3f,.2f),bottom=stroke(.2f,.3f,.3f,.3f),connector=stroke(.25f,.2f,.25f,.3f);
        List<Ink.Stroke> original=Arrays.asList(bottom,top,connector);
        List<List<Ink.Stroke>> rows=Handwriting.orderedLines(original,1);
        assertEquals(1,rows.size());assertEquals(original,rows.get(0));
    }
}
