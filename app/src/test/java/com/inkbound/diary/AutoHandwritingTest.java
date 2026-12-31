package com.inkbound.diary;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class AutoHandwritingTest {
    private static class Fake implements RecognitionEngine {
        boolean ready,closed;int calls;Status status;Listener listener;
        public boolean isReady(){return ready;}public boolean isDownloading(){return !ready;}
        public void prepare(Status status){this.status=status;status.changed(ready,"preparing");}
        void complete(boolean ready){this.ready=ready;status.changed(ready,ready?"ready":"failed");}
        public void recognize(List<Ink.Stroke> s,float a,Listener listener){calls++;this.listener=listener;}
        public void close(){closed=true;}
    }
    @Test public void downloadingNeverBlocksReadyBundledEngineAndDoesNotMigrateInFlightTurn(){
        Fake local=new Fake(),remote=new Fake();AutoHandwriting engine=new AutoHandwriting(local,remote);List<Boolean> states=new ArrayList<>();engine.prepare((r,m)->states.add(r));
        local.complete(true);assertTrue(engine.isReady());assertFalse(engine.usesTrajectory());List<String> results=new ArrayList<>();
        RecognitionEngine.Listener listener=new RecognitionEngine.Listener(){public void result(String s){results.add(s);}public void error(String s){fail(s);}};
        engine.recognize(Collections.emptyList(),1,listener);remote.complete(true);local.listener.result("local turn");
        assertEquals(1,local.calls);assertEquals(0,remote.calls);assertEquals(Arrays.asList("local turn"),results);
        engine.recognize(Collections.emptyList(),1,listener);assertEquals(1,remote.calls);assertTrue(engine.usesTrajectory());
    }
    @Test public void downloadFailureKeepsLocalReadyAndCloseIgnoresLateCallbacks(){
        Fake local=new Fake(),remote=new Fake();AutoHandwriting engine=new AutoHandwriting(local,remote);List<Boolean> states=new ArrayList<>();engine.prepare((r,m)->states.add(r));
        local.complete(true);remote.complete(false);assertTrue(engine.isReady());assertTrue(states.get(states.size()-1));
        int count=states.size();engine.close();remote.complete(true);assertEquals(count,states.size());assertFalse(engine.isReady());assertTrue(local.closed&&remote.closed);
    }
}
