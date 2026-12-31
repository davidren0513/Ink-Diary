package com.inkbound.diary;

import android.graphics.*;
import android.os.Looper;
import android.widget.FrameLayout;
import java.lang.reflect.Field;
import java.time.Duration;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(shadows=CompatibleBluetoothShadow.class,sdk=35,qualifiers="land-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class RecognitionFailureTest {
    public static class FailureActivity extends MainActivity {
        RecognitionEngine.Listener callback;
        protected RecognitionEngine createRecognitionEngine(){return new RecognitionEngine(){
            public boolean isReady(){return true;}public boolean isDownloading(){return false;}
            public void prepare(Status status){status.changed(true,"");}
            public void recognize(List<Ink.Stroke> strokes,float aspect,Listener listener){callback=listener;}
            public void close(){}
        };}
    }
    private Object field(Object o,String key)throws Exception{Field f=o.getClass().getDeclaredField(key);f.setAccessible(true);return f.get(o);}
    private void reset(){android.content.Context c=RuntimeEnvironment.getApplication();c.deleteDatabase("diary.db");c.getSharedPreferences("diary",0).edit().clear().putBoolean("guideSeen",true).putInt("guideVersion",3).commit();}
    @Test public void failureDissolvesInkAndShowsLargeReplyWithoutAdvancingIntroduction()throws Exception{
        reset();try(ActivityController<FailureActivity> control=Robolectric.buildActivity(FailureActivity.class).setup()){
            FailureActivity a=control.get();DiaryView v=(DiaryView)((FrameLayout)a.findViewById(android.R.id.content)).getChildAt(0);v.layout(0,0,900,420);a.action("opened");a.edge(1);
            a.ink(Collections.emptyList(),v.inkVersion());a.callback.error("technical error");assertFalse(a.canWrite());
            org.robolectric.shadows.ShadowSystemClock.advanceBy(Duration.ofMillis(1600));Bitmap bitmap=Bitmap.createBitmap(900,420,Bitmap.Config.ARGB_8888);v.draw(new Canvas(bitmap));bitmap.recycle();Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertTrue(SpiritClarifications.MESSAGES.contains((String)field(v,"answer")));assertTrue((Boolean)field(v,"replyComplete"));assertTrue(a.canWrite());
            DiaryStore store=new DiaryStore(a);assertEquals(0,store.prefs.getInt("onboardStep",0));assertEquals(1,store.messages(store.onboardingPage()).size());store.close();
        }
    }
    @Test public void failureFromOldPageCannotReplaceGuide()throws Exception{
        reset();try(ActivityController<FailureActivity> control=Robolectric.buildActivity(FailureActivity.class).setup()){
            FailureActivity a=control.get();DiaryView v=(DiaryView)((FrameLayout)a.findViewById(android.R.id.content)).getChildAt(0);v.layout(0,0,900,420);a.action("opened");a.edge(1);
            a.ink(Collections.emptyList(),v.inkVersion());a.symbol(Symbols.Kind.GUIDE);a.callback.error("late failure");
            assertEquals(DiaryView.Screen.GUIDE,v.screen());assertEquals(0L,field(v,"absorbStart"));
        }
    }
}
