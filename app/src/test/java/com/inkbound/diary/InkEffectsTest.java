package com.inkbound.diary;

import android.graphics.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import java.util.Arrays;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class InkEffectsTest {
    private Bitmap glyph(InkLettering ink,float progress){Bitmap b=Bitmap.createBitmap(220,220,Bitmap.Config.ARGB_8888);Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setColor(Color.BLACK);p.setTypeface(Typeface.createFromAsset(RuntimeEnvironment.getApplication().getAssets(),"fonts/LongCang-Regular.ttf"));p.setTextSize(180);ink.draw(new Canvas(b),"书",20,180,p,progress);return b;}
    private int count(Bitmap b){int total=0;for(int y=0;y<b.getHeight();y++)for(int x=0;x<b.getWidth();x++)if(Color.alpha(b.getPixel(x,y))>100)total++;return total;}
    @Test public void handwritingMasksAccumulateInkInsteadOfFadingTheWholeGlyph(){
        InkLettering ink=new InkLettering(RuntimeEnvironment.getApplication().getAssets());Bitmap a=glyph(ink,.2f),b=glyph(ink,.6f),full=glyph(ink,1);
        assertTrue("early="+count(a)+" middle="+count(b)+" full="+count(full),count(a)>0&&count(b)>count(a)&&count(full)>count(b));
        // An early frame has opaque ink in only a subset of the completed strokes.
        int opaque=0;for(int y=0;y<220;y++)for(int x=0;x<220;x++)if(Color.alpha(a.getPixel(x,y))>240)opaque++;assertTrue(opaque>10);
        a.recycle();b.recycle();full.recycle();
    }
    @Test public void completedReplyUsesExactlyTheSameHandwritingFontAsOtherPages(){
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setTypeface(Typeface.createFromAsset(RuntimeEnvironment.getApplication().getAssets(),"fonts/LongCang-Regular.ttf"));p.setTextSize(180);p.setColor(Color.BLACK);
        Bitmap expected=Bitmap.createBitmap(220,220,Bitmap.Config.ARGB_8888);new Canvas(expected).drawText("书",20,180,p);
        Bitmap actual=glyph(new InkLettering(RuntimeEnvironment.getApplication().getAssets()),1);
        assertTrue("Reply must not switch to the stroke guide's different glyph style",expected.sameAs(actual));expected.recycle();actual.recycle();
    }
    @Test public void dustMovesBeyondOriginalInkAndVanishesAtCompletion(){
        Bitmap source=Bitmap.createBitmap(200,200,Bitmap.Config.ARGB_8888);Paint p=new Paint();p.setColor(Color.BLACK);new Canvas(source).drawRect(80,95,120,105,p);InkDust dust=new InkDust();dust.capture(source,1,1);
        Bitmap middle=Bitmap.createBitmap(200,200,Bitmap.Config.ARGB_8888);dust.draw(new Canvas(middle),.65f);boolean moved=false;
        for(int y=0;y<90;y++)for(int x=0;x<200;x++)if(Color.alpha(middle.getPixel(x,y))>0)moved=true;assertTrue(moved);
        Bitmap end=Bitmap.createBitmap(200,200,Bitmap.Config.ARGB_8888);dust.draw(new Canvas(end),1);assertEquals(0,count(end));source.recycle();middle.recycle();end.recycle();
    }
    @Test public void bundledRecognizerInputContainsOnlyBlackInkOnWhite(){
        Ink.Stroke s=new Ink.Stroke();s.add(.2f,.3f,.6f,0);s.add(.5f,.5f,.6f,20);
        Bitmap b=PaddleHandwriting.rasterize(Arrays.asList(s),1.4f);assertNotNull(b);assertEquals(Color.WHITE,b.getPixel(0,0));boolean black=false;
        for(int y=0;y<b.getHeight();y++)for(int x=0;x<b.getWidth();x++){int c=b.getPixel(x,y);assertEquals(Color.red(c),Color.green(c));assertEquals(Color.green(c),Color.blue(c));if(Color.red(c)<40)black=true;}
        assertTrue(black);b.recycle();
    }
    @Test public void handwritingSizeIsNormalizedForTheNewLineRecognizer(){
        Ink.Stroke small=new Ink.Stroke(),large=new Ink.Stroke();small.add(.2f,.3f,.6f,0);small.add(.3f,.4f,.6f,20);large.add(.2f,.3f,.6f,0);large.add(.4f,.5f,.6f,20);
        Bitmap a=PaddleHandwriting.rasterize(Arrays.asList(small),1),b=PaddleHandwriting.rasterize(Arrays.asList(large),1);
        assertTrue(Math.abs(a.getHeight()-b.getHeight())<=1);assertTrue(Math.abs(a.getWidth()-b.getWidth())<=1);assertTrue(a.getHeight()<=130);a.recycle();b.recycle();
    }
}
