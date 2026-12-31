package com.inkbound.diary;

import android.graphics.*;
import android.os.SystemClock;
import java.lang.reflect.Field;
import java.time.Duration;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="xhdpi",shadows=CompatibleBluetoothShadow.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ReplyLifetimeTest {
    @Test public void postureCaptureNeverRotatesExistingReplyAndAppliesOnlyToNextReply()throws Exception{
        DiaryView v=view();v.diary("还想探索哪里？",false);v.deviceDirection(90);
        long now=SystemClock.uptimeMillis();android.view.MotionEvent e=android.view.MotionEvent.obtain(now,now,android.view.MotionEvent.ACTION_DOWN,200,500,0);v.onTouchEvent(e);e.recycle();
        e=android.view.MotionEvent.obtain(now,now,android.view.MotionEvent.ACTION_UP,230,530,0);v.onTouchEvent(e);e.recycle();v.stopTimers();
        assertEquals(90,v.writingRotation());v.deviceDirection(0);assertEquals(90,v.writingRotation());
        v.nextReplyRotation(v.writingRotation());assertEquals(0,v.replyRotation());assertTrue(v.replyBudgetHint().contains("约可容纳60字"));
        v.clearInk();v.setAnswer("打开月光温室？",true);assertEquals(90,v.replyRotation());v.deviceDirection(270);assertEquals(90,v.replyRotation());
        v.diary("",false);assertEquals(0,v.writingRotation());v.dispose();
    }
    @Test public void closingQuestionKeepsChoicesButNotTheStory(){
        assertEquals("你想打开信封， 还是先问猫头鹰？",ReplyEnding.closingQuestion("猫头鹰停在窗台上。你想打开信封，\n还是先问猫头鹰？"));
        assertEquals("想先问问题， 还是去星灯学院看看？",ReplyEnding.closingQuestion("书页认得你了。\n想先问问题，\n还是去星灯学院看看？"));
        assertEquals("你想去哪？",ReplyEnding.closingQuestion("他说：“你想去哪？”"));
        assertEquals("你想了解“月光草”吗？",ReplyEnding.closingQuestion("门开了。你想了解“月光草”吗？"));
        assertEquals("",ReplyEnding.closingQuestion("我们下次继续。"));
    }
    @Test public void questionBreathesOnlyAfterDustAndDisappearsOnFirstTouch()throws Exception{
        DiaryView v=view();v.setAnswer("门打开了。想进去看看吗？",false);v.completeReply();frame(v,1);
        assertEquals("",v.visibleQuestionHint());frame(v,3000);frame(v,1399);assertEquals("",v.visibleQuestionHint());
        frame(v,1);assertEquals("想进去看看吗？",v.visibleQuestionHint());frame(v,3500);
        assertEquals(78,((Paint)get(v,"hintPaint")).getAlpha());frame(v,3500);assertEquals(25,((Paint)get(v,"hintPaint")).getAlpha());
        android.view.MotionEvent e=android.view.MotionEvent.obtain(0,0,android.view.MotionEvent.ACTION_DOWN,200,500,0);v.onTouchEvent(e);e.recycle();
        assertEquals("",v.visibleQuestionHint());v.clearInk();frame(v,10000);assertEquals("",v.visibleQuestionHint());
        v.diary("新问题？",false);v.completeReply();frame(v,1);frame(v,3000);frame(v,1400);assertEquals("新问题？",v.visibleQuestionHint());
        v.guide();assertEquals("",v.visibleQuestionHint());v.diary("",false);frame(v,10000);assertEquals("",v.visibleQuestionHint());v.dispose();
    }
    private DiaryView view(){DiaryView v=new DiaryView(RuntimeEnvironment.getApplication(),new DiaryView.Host(){
        public void ink(List<Ink.Stroke> s,int n){} public void symbol(Symbols.Kind k){} public void edge(int d){} public void action(String id){}
        public boolean canWrite(){return true;} public float stopSeconds(){return 3.5f;}public boolean leftHanded(){return false;}public float penWidth(){return 1.7f;}
    });v.layout(0,0,720,1280);return v;}
    private Object get(DiaryView v,String key)throws Exception{Field f=DiaryView.class.getDeclaredField(key);f.setAccessible(true);return f.get(v);}
    private void frame(DiaryView v,long advance){org.robolectric.shadows.ShadowSystemClock.advanceBy(Duration.ofMillis(advance));Bitmap b=Bitmap.createBitmap(720,1280,Bitmap.Config.ARGB_8888);v.draw(new Canvas(b));b.recycle();}
    @Test public void streamPauseDoesNotExpireAndThreeSecondsBeginAfterLastLetter()throws Exception{
        DiaryView v=view();v.setAnswer("你好",true);frame(v,1000);frame(v,5000);assertEquals(0L,get(v,"fadeStart"));
        v.updateAnswer("你好，纸页的主人。");v.completeReply();frame(v,500);assertEquals(0L,get(v,"answerHoldStart"));
        frame(v,4000);long hold=(long)get(v,"answerHoldStart");assertTrue(hold>0);frame(v,2999);assertEquals(0L,get(v,"fadeStart"));
        frame(v,1);assertEquals(hold+3000,get(v,"fadeStart"));frame(v,1401);assertEquals(0f,(Float)get(v,"answerOpacity"),.001);v.dispose();
    }
    @Test public void firstMeetingHoldsFiveSecondsAfterWritingThenDissolves()throws Exception{
        DiaryView v=view();v.setAnswer("如何称呼？",true);v.completeReply(5000);frame(v,1000);assertEquals(0L,get(v,"answerHoldStart"));
        frame(v,2000);long hold=(long)get(v,"answerHoldStart");assertTrue(hold>0);
        frame(v,4999);assertEquals(0L,get(v,"fadeStart"));frame(v,1);assertEquals(hold+5000,get(v,"fadeStart"));
        frame(v,1401);assertEquals(0f,(Float)get(v,"answerOpacity"),.001);
        v.setAnswer("普通回答",false);v.completeReply();frame(v,1);frame(v,3000);assertTrue((long)get(v,"fadeStart")>0);v.dispose();
    }
    @Test public void longReplyDissolvesBeforeNextSegmentAndKeepsWholeAnswer()throws Exception{
        DiaryView v=view();String all="我推开温室的门，银叶草探出了叶尖。".repeat(12)+"你想先看看哪一盆？";
        v.setAnswer(all,true);v.completeReply();frame(v,1);assertTrue(v.replyPageCount()>1);
        int count=v.replyPageCount();StringBuilder shown=new StringBuilder();
        for(int i=0;i<count;i++){
            assertEquals("",v.visibleQuestionHint());
            assertEquals(i,v.replyPageIndex());shown.append(v.visibleReply());
            frame(v,v.visibleReply().length()*InkLettering.CHARACTER_MS+1);frame(v,2999);assertEquals(0L,get(v,"fadeStart"));
            frame(v,1);assertTrue((long)get(v,"fadeStart")>0);frame(v,1399);assertEquals(i,v.replyPageIndex());frame(v,1);
            if(i+1<count){assertEquals(i+1,v.replyPageIndex());assertEquals(0f,(Float)get(v,"reveal"),.001);assertEquals(1f,(Float)get(v,"answerOpacity"),.001);}
        }
        assertEquals(all,shown.toString());assertEquals(all,get(v,"answer"));assertEquals(0f,(Float)get(v,"answerOpacity"),.001);assertEquals("你想先看看哪一盆？",v.visibleQuestionHint());v.dispose();
    }
    @Test public void writingCancelsQueuedSegmentsAndReplacementCannotReviveThem()throws Exception{
        DiaryView v=view();v.setAnswer("这是书中的一段很长的故事。".repeat(30),true);v.completeReply();frame(v,1);assertTrue(v.replyPageCount()>1);
        android.view.MotionEvent e=android.view.MotionEvent.obtain(0,0,android.view.MotionEvent.ACTION_DOWN,200,500,0);v.onTouchEvent(e);e.recycle();
        frame(v,100000);assertEquals(0,v.replyPageIndex());assertEquals(0f,(Float)get(v,"answerOpacity"),.001);
        v.diary("新的回答？",true);v.completeReply();frame(v,3000);frame(v,4500);assertEquals(1,v.replyPageCount());assertEquals("新的回答？",v.visibleReply());v.dispose();
    }
    @Test public void pausingKeepsRemainingHoldBeforeTheNextSegment()throws Exception{
        DiaryView v=view();v.setAnswer("猫头鹰送来一封很长的信。".repeat(20),true);v.completeReply();frame(v,1);
        frame(v,v.visibleReply().length()*InkLettering.CHARACTER_MS+1);frame(v,1000);v.pauseAudio();
        org.robolectric.shadows.ShadowSystemClock.advanceBy(Duration.ofHours(1));v.resumeAudio();frame(v,1999);assertEquals(0L,get(v,"fadeStart"));
        frame(v,1);assertTrue((long)get(v,"fadeStart")>0);frame(v,1400);assertEquals(1,v.replyPageIndex());v.dispose();
    }
    @Test public void introductionAndNewPageDoNotInheritReplyExpiration()throws Exception{
        DiaryView v=view();v.setAnswer("如何称呼？",true);frame(v,10000);frame(v,5000);assertEquals(0L,get(v,"fadeStart"));
        v.setAnswer("回答",false);v.completeReply();frame(v,1);v.diary("新页",false);frame(v,10000);assertEquals(0L,get(v,"fadeStart"));v.dispose();
    }
}
