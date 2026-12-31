package com.inkbound.diary;

import java.util.List;

/** Prepare trajectory recognition in the background; select a ready engine once per submitted turn. */
final class AutoHandwriting implements RecognitionEngine {
    private final RecognitionEngine bundled,trajectory;
    private Status status;
    private boolean closed;
    private String trajectoryNotice="";
    AutoHandwriting(RecognitionEngine bundled,RecognitionEngine trajectory){this.bundled=bundled;this.trajectory=trajectory;}
    boolean usesTrajectory(){return !closed&&trajectory.isReady();}
    String trajectoryNotice(){return trajectoryNotice;}
    @Override public boolean isReady(){return !closed&&(trajectory.isReady()||bundled.isReady());}
    @Override public boolean isDownloading(){return !closed&&trajectory.isDownloading();}
    @Override public void prepare(Status callback){
        if(closed)return;status=callback;
        if(!bundled.isReady()&&!trajectory.isReady())bundled.prepare((ready,message)->publish(message));
        if(!trajectory.isReady())trajectory.prepare((ready,message)->{
            if(closed)return;trajectoryNotice=ready?"":message;publish(message);
        });
        publish("正在准备笔迹识别…");
    }
    private void publish(String message){if(!closed&&status!=null)status.changed(isReady(),isReady()?"纸页已准备好，可以继续书写":message);}
    @Override public void recognize(List<Ink.Stroke> strokes,float aspect,Listener listener){
        if(closed)return;
        // Never migrate an in-flight recognition when a download completes.
        RecognitionEngine selected=trajectory.isReady()?trajectory:bundled;
        selected.recognize(strokes,aspect,listener);
    }
    @Override public void close(){if(closed)return;closed=true;status=null;bundled.close();trajectory.close();}
}
