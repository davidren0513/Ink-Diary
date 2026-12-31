package com.inkbound.diary;

import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import java.time.Instant;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=35)
public class ChatQuotaTest {
    private ChatQuota quota;private long now;
    @Before public void setup(){RuntimeEnvironment.getApplication().deleteDatabase("chat-quota.db");now=Instant.parse("2026-10-20T15:59:00Z").toEpochMilli();quota=new ChatQuota(RuntimeEnvironment.getApplication(),()->now);}
    @After public void close(){quota.close();}
    @Test public void exactlyOneHundredSuccessfulRepliesAndNoDuplicateCharge(){
        for(int i=1;i<=100;i++){assertTrue(quota.reserve(i));assertTrue(quota.reserve(i));quota.complete(i);quota.complete(i);}
        assertEquals(0,quota.remaining());assertFalse(quota.reserve(101));
    }
    @Test public void simultaneousRequestsReserveTheLastSlotAndFailureRefunds(){
        for(int i=1;i<=99;i++){assertTrue(quota.reserve(i));quota.complete(i);}
        assertTrue(quota.reserve(100));assertFalse(quota.reserve(101));quota.release(100);assertTrue(quota.reserve(101));quota.complete(101);assertEquals(0,quota.remaining());
    }
    @Test public void MidnightUsesShanghaiAndLateReplyChargesOriginalRequestDay(){
        assertTrue(quota.reserve(1));now+=60000;assertEquals(100,quota.remaining());quota.complete(1);assertEquals(100,quota.remaining());
        assertTrue(quota.reserve(2));quota.complete(2);assertEquals(99,quota.remaining());now-=60000;assertEquals(99,quota.remaining());
    }
    @Test public void RestartRetainsSuccessAndReleasesUnfinishedRequests(){
        quota.reserve(1);quota.complete(1);quota.reserve(2);quota.close();quota=new ChatQuota(RuntimeEnvironment.getApplication(),()->now);
        assertEquals(98,quota.remaining());quota.recoverInterrupted();assertEquals(99,quota.remaining());
    }
}
