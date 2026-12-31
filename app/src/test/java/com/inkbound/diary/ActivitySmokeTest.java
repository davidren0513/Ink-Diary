package com.inkbound.diary;

import android.content.Context;
import android.widget.FrameLayout;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(shadows=CompatibleBluetoothShadow.class,sdk={29,35})
public class ActivitySmokeTest {
    /** ML Kit's Android bytecode is not executable on a desktop JVM; isolate that SDK boundary. */
    public static class TestActivity extends MainActivity {
        @Override protected RecognitionEngine createRecognitionEngine(){return new RecognitionEngine(){
            public boolean isReady(){return true;}
            public boolean isDownloading(){return false;}
            public void prepare(Status callback){callback.changed(true,"就绪");}
            public void recognize(java.util.List<Ink.Stroke> strokes,float aspect,Listener callback){callback.result("跳过");}
            public void close(){}
        };}
    }
    @Test public void launchGuideSettingsAndBackPreserveDiary(){
        Context context=RuntimeEnvironment.getApplication();context.getSharedPreferences("diary",0).edit().clear().commit();context.deleteDatabase("diary.db");
        try(ActivityController<TestActivity> controller=Robolectric.buildActivity(TestActivity.class).setup()){
            MainActivity activity=controller.get();DiaryView view=(DiaryView)((FrameLayout)activity.findViewById(android.R.id.content)).getChildAt(0);
            assertEquals(DiaryView.Screen.OPENING,view.screen());activity.action("opened");assertEquals(DiaryView.Screen.GUIDE,view.screen());activity.edge(1);assertEquals(DiaryView.Screen.DIARY,view.screen());
            activity.symbol(Symbols.Kind.SETTINGS);assertEquals(DiaryView.Screen.SETTINGS,view.screen());activity.edge(1);assertEquals(DiaryView.Screen.DIARY,view.screen());
            activity.symbol(Symbols.Kind.HISTORY);assertEquals(DiaryView.Screen.HISTORY,view.screen());activity.action("close");assertEquals(DiaryView.Screen.DIARY,view.screen());
            assertTrue(context.getSharedPreferences("diary",0).getBoolean("guideSeen",false));
        }
    }
    @Test public void leftCreatesIndependentChatsAndRightReadsNewestThenOlder()throws Exception{
        Context context=RuntimeEnvironment.getApplication();context.getSharedPreferences("diary",0).edit().clear().putBoolean("onboarded",true).commit();context.deleteDatabase("diary.db");
        try(ActivityController<TestActivity> controller=Robolectric.buildActivity(TestActivity.class).setup()){
            MainActivity activity=controller.get();DiaryView view=(DiaryView)((FrameLayout)activity.findViewById(android.R.id.content)).getChildAt(0);
            DiaryStore store=new DiaryStore(context);activity.action("opened");activity.edge(-1);
            String first=store.currentPage();store.append(first,"user","第一页提问","complete");store.append(first,"assistant","第一页回答","complete");
            activity.edge(-1);String second=store.currentPage();assertNotEquals(first,second);
            store.append(second,"user","第二页提问","complete");store.append(second,"assistant","第二页回答","complete");
            activity.edge(-1);String third=store.currentPage();assertNotEquals(second,third);
            assertEquals("No earlier messages in new context",1,store.requestMessages(third,"system").length());
            activity.edge(1);assertEquals(DiaryView.Screen.HISTORY,view.screen());assertTrue(historyText(view).contains("第二页回答"));assertFalse(historyText(view).contains("第一页提问"));
            activity.edge(1);assertTrue(historyText(view).contains("第一页提问"));assertTrue(historyText(view).contains("第一页回答"));
            activity.edge(1);assertTrue(historyText(view).contains("第一页回答"));assertEquals(third,store.currentPage());
            activity.edge(-1);assertEquals(DiaryView.Screen.DIARY,view.screen());assertNotEquals(third,store.currentPage());
            activity.symbol(Symbols.Kind.SETTINGS);activity.action("close");assertEquals(DiaryView.Screen.DIARY,view.screen());store.close();
        }
    }
    private String historyText(DiaryView view)throws Exception{java.lang.reflect.Field f=DiaryView.class.getDeclaredField("historyText");f.setAccessible(true);return (String)f.get(view);}
    @Test public void systemBackNeverCreatesANewConversation(){
        Context context=RuntimeEnvironment.getApplication();context.getSharedPreferences("diary",0).edit().clear().putBoolean("guideSeen",true).putInt("guideVersion",3).putBoolean("onboarded",true).commit();context.deleteDatabase("diary.db");
        try(ActivityController<TestActivity> controller=Robolectric.buildActivity(TestActivity.class).setup()){
            DiaryStore store=new DiaryStore(context);String before=store.currentPage();controller.get().onBackPressed();assertEquals(before,store.currentPage());store.close();
        }
    }
}
