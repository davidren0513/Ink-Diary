package com.inkbound.diary;

import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.json.JSONArray;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
public class AdventureGuideTest {
    DiaryStore store;
    @Before public void setup(){RuntimeEnvironment.getApplication().deleteDatabase("diary.db");store=new DiaryStore(RuntimeEnvironment.getApplication());store.prefs.edit().clear().commit();}
    @After public void close(){store.close();}
    @Test public void reopeningPreservesSeedSolvedTaskAndPause()throws Exception{
        String page=store.newPage("chat");String seed=AdventureGuide.seedForPage(page,store.prefs);
        long id=store.append(page,"user","两颗","pending");store.complete(page,id,"门开了，你找到银钥匙。");
        id=store.append(page,"user","先别讲故事，为什么会下雨？","pending");store.complete(page,id,"水蒸气凝成小水滴，变大后落下。");
        store.close();store=new DiaryStore(RuntimeEnvironment.getApplication());
        assertEquals(seed,AdventureGuide.seedForPage(page,store.prefs));
        JSONArray messages=store.requestMessages(page,"base");assertEquals(5,messages.length());
        assertEquals("门开了，你找到银钥匙。",messages.getJSONObject(2).getString("content"));
        assertEquals("先别讲故事，为什么会下雨？",messages.getJSONObject(3).getString("content"));
    }
    @Test public void newPageKeepsProfileButNotAnotherAdventuresProgress()throws Exception{
        String first=store.newPage("chat");store.append(first,"assistant","已获得独一无二的琥珀钥匙","complete");
        store.prefs.edit().putString("age","8").commit();store.requestMessages(first,"base");
        String next=store.newPage("chat");JSONArray messages=store.requestMessages(next,"base");
        assertEquals(2,messages.length());assertFalse(messages.toString().contains("琥珀钥匙"));assertTrue(messages.getJSONObject(1).getString("content").contains("8"));
        assertFalse(messages.getJSONObject(0).getString("content").contains(first));
    }
    @Test public void retryCannotInventProgressOrDuplicateRewards()throws Exception{
        String page=store.newPage("chat");long id=store.append(page,"user","错误识别的答案","pending");store.recoverInterrupted();
        assertEquals(1,store.requestMessages(page,"base").length());
        store.state(id,"pending");store.complete(page,id,"任务完成，获得一枚徽章。");store.complete(page,id,"再获得一枚徽章。");
        assertEquals(3,store.requestMessages(page,"base").length());assertEquals("任务完成，获得一枚徽章。",store.latestReply(page));
    }
}
