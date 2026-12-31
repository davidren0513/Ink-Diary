package com.inkbound.diary;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.json.JSONArray;
import java.io.BufferedReader;
import java.io.StringReader;
import java.io.IOException;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
public class DiaryIntegrationTest {
    DiaryStore store;
    @Before public void setup(){RuntimeEnvironment.getApplication().deleteDatabase("diary.db");store=new DiaryStore(RuntimeEnvironment.getApplication());store.prefs.edit().clear().commit();}
    @After public void close(){store.close();}
    @Test public void newPageDoesNotInheritPriorConversation() throws Exception {
        String first=store.newPage("chat");long id=store.append(first,"user","第一张纸的秘密","pending");store.complete(first,id,"我记住了这句话。");
        String second=store.newPage("chat");store.append(second,"user","你是谁","pending");store.prefs.edit().putString("name","小林").commit();
        String request=store.requestMessages(second,"精灵设定").toString();assertFalse(request.contains("秘密"));assertTrue(request.contains("小林"));assertTrue(request.contains("你是谁"));assertEquals(2,store.pages().size());
    }
    @Test public void lateReplyStaysWithOriginalPageAndRetryDoesNotDuplicate(){
        String first=store.newPage("chat");long id=store.append(first,"user","问题","pending");String second=store.newPage("chat");
        store.complete(first,id,"回答");store.complete(first,id,"重复回答");assertEquals(2,store.messages(first).size());assertEquals(0,store.messages(second).size());assertEquals(second,store.currentPage());
    }
    @Test public void interruptedTurnCanRetryWithoutSendingFailedOldTurns() throws Exception {
        String page=store.newPage("chat");long id=store.append(page,"user","待重试","pending");store.recoverInterrupted();assertEquals(id,store.failedMessage(page).id);
        JSONArray before=store.requestMessages(page,"设定");assertEquals(1,before.length());store.state(id,"pending");assertEquals(2,store.requestMessages(page,"设定").length());
    }
    @Test public void streamParsesUnicodeAndIgnoresReasoningAndUsage() throws Exception {
        String stream=": keepalive\n\ndata: {\"choices\":[{\"delta\":{\"reasoning_content\":\"INTERNAL\"}}]}\n\n"
            +"data: {\"choices\":[{\"delta\":{\"content\":\"你好\"}}]}\n\n"
            +"data: {\"choices\":[{\"delta\":{\"content\":\"，小巫师。\"}}]}\n\n"
            +"data: {\"choices\":[],\"usage\":{}}\n\ndata: [DONE]\n\n";
        assertEquals("你好，小巫师。",LinkClient.parseStream(new BufferedReader(new StringReader(stream)),s->assertFalse(s.contains("INTERNAL"))));
    }
    @Test(expected=IOException.class) public void truncatedStreamIsNotSavedAsComplete() throws Exception {LinkClient.parseStream(new BufferedReader(new StringReader("data: {\"choices\":[{\"delta\":{\"content\":\"半封信\"}}]}\n\n")),s->{});}
    @Test public void endpointCannotLeakKeyViaRedirectOrUrlCredentials() throws Exception {
        assertEquals("https://example.invalid/v1",LinkClient.validateBase("https://example.invalid/v1/"));
        for(String bad:new String[]{"http://example.com/v1","https://user@example.com/v1","https://example.com/v1?query=test"}){try{LinkClient.validateBase(bad);fail("Accepted unsafe endpoint");}catch(Exception expected){}}
    }
}
