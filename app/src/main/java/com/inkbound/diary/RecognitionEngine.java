package com.inkbound.diary;
import java.util.List;

interface RecognitionEngine {
    interface Listener {void result(String text);void error(String message);}
    interface Status {void changed(boolean ready,String message);}
    boolean isReady();
    boolean isDownloading();
    void prepare(Status callback);
    void recognize(List<Ink.Stroke> strokes,float aspect,Listener callback);
    void close();
}
