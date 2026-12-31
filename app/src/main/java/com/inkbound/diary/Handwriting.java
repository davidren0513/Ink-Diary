package com.inkbound.diary;

import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.common.model.RemoteModelManager;
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognition;
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModel;
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModelIdentifier;
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizer;
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizerOptions;
import com.google.mlkit.vision.digitalink.recognition.RecognitionContext;
import com.google.mlkit.vision.digitalink.recognition.WritingArea;
import java.util.ArrayList;
import java.util.List;

final class Handwriting implements RecognitionEngine {
    private DigitalInkRecognizer recognizer;
    private DigitalInkRecognitionModel model;
    boolean ready,downloading;
    private boolean closed;
    private String initializationFailure="";
    Handwriting(android.content.Context context){createRecognizer();}
    private void createRecognizer(){
        if(closed||recognizer!=null)return;
        try {
            // Share the process initialized by MlKitInitProvider with bundled OCR.
            model=DigitalInkRecognitionModel.builder(DigitalInkRecognitionModelIdentifier.fromLanguageTag("zh-Hani-CN")).build();
            recognizer=DigitalInkRecognition.getClient(DigitalInkRecognizerOptions.builder(model).build());
            initializationFailure="";
        }catch(Exception | LinkageError error){
            initializationFailure=error.getClass().getSimpleName();
            android.util.Log.e("InkboundRecognition","Digital ink recognizer initialization failed",error);
        }
    }
    public boolean isReady(){return ready&&!closed;}
    public boolean isDownloading(){return downloading;}
    @Override public void prepare(Status callback){
        if(closed)return;
        createRecognizer();
        if(model==null||recognizer==null){callback.changed(false,"笔迹增强未能启动（"+initializationFailure+"），轻点重试。");return;}
        if(downloading)return;
        downloading=true;callback.changed(false,"正在准备中文笔迹识别，首次需要联网…");
        RemoteModelManager manager=RemoteModelManager.getInstance();
        manager.isModelDownloaded(model).addOnSuccessListener(exists->{
            if(closed)return;
            if(exists){ready=true;downloading=false;callback.changed(true,"笔迹已就绪");}
            else manager.download(model,new DownloadConditions.Builder().build()).addOnSuccessListener(v->{if(!closed){ready=true;downloading=false;callback.changed(true,"笔迹已就绪");}}).addOnFailureListener(e->{if(!closed){downloading=false;android.util.Log.w("InkboundRecognition","Digital ink download failed",e);callback.changed(false,"中文笔迹下载失败。轻点此处重试，或在设置中体验墨迹演示。");}});
        }).addOnFailureListener(e->{if(!closed){downloading=false;callback.changed(false,"无法检查手写模型。轻点此处重试。");}});
    }
    private static class Line {
        final List<Ink.Stroke> strokes=new ArrayList<>();float top=1,bottom=0;
        void add(Ink.Stroke stroke,float t,float b){strokes.add(stroke);top=Math.min(top,t);bottom=Math.max(bottom,b);}
    }
    @Override public void recognize(List<Ink.Stroke> strokes,float aspect,Listener listener){
        if(!ready||recognizer==null){listener.error("中文笔迹尚未就绪。字迹会留在这里，下载完成后再试。");return;}
        List<Line> lines=new ArrayList<>();
        for(List<Ink.Stroke> group:orderedLines(strokes,aspect)){
            Line line=new Line();
            for(Ink.Stroke stroke:group){float top=1,bottom=0;for(Ink.Point p:stroke.points){top=Math.min(top,p.y);bottom=Math.max(bottom,p.y);}line.add(stroke,top,bottom);}
            lines.add(line);
        }
        recognizeLine(lines,0,aspect,new StringBuilder(),listener);
    }
    static List<List<Ink.Stroke>> orderedLines(List<Ink.Stroke> strokes,float aspect){
        // Partition after the entire line is complete, so late connecting strokes merge earlier fragments.
        List<List<Ink.Stroke>> lines=PaddleHandwriting.lines(strokes,aspect);
        java.util.IdentityHashMap<Ink.Stroke,Integer> order=new java.util.IdentityHashMap<>();
        for(int i=0;i<strokes.size();i++)order.put(strokes.get(i),i);
        // The trajectory model needs the user's original pen order, not geometric top-to-bottom order.
        for(List<Ink.Stroke> line:lines)line.sort((a,b)->Integer.compare(order.get(a),order.get(b)));
        return lines;
    }
    private void recognizeLine(List<Line> lines,int index,float aspect,StringBuilder text,Listener listener){
        if(closed)return;
        if(index>=lines.size()){String result=text.toString().trim();if(result.isEmpty())listener.error("这几笔还没有组成清晰的话，请再添几笔。");else listener.result(result);return;}
        Line line=lines.get(index);com.google.mlkit.vision.digitalink.recognition.Ink.Builder ink=com.google.mlkit.vision.digitalink.recognition.Ink.builder();
        for(Ink.Stroke s:line.strokes){com.google.mlkit.vision.digitalink.recognition.Ink.Stroke.Builder stroke=com.google.mlkit.vision.digitalink.recognition.Ink.Stroke.builder();for(Ink.Point p:s.points)stroke.addPoint(com.google.mlkit.vision.digitalink.recognition.Ink.Point.create(p.x*aspect*1000,(p.y-line.top)*1000,p.time));ink.addStroke(stroke.build());}
        String previous=text.toString();if(previous.length()>20)previous=previous.substring(previous.length()-20);
        RecognitionContext context=RecognitionContext.builder().setWritingArea(new WritingArea(aspect*1000,Math.max(30,(line.bottom-line.top)*1000))).setPreContext(previous).build();
        recognizer.recognize(ink.build(),context).addOnSuccessListener(result->{
            if(closed)return;
            if(result.getCandidates().isEmpty()){listener.error("有几笔我还没认清。请再补写一下。");return;}
            if(text.length()>0)text.append('\n');text.append(result.getCandidates().get(0).getText());recognizeLine(lines,index+1,aspect,text,listener);
        }).addOnFailureListener(e->{if(!closed)listener.error("这次没有读清笔迹，请稍后再试。");});
    }
    @Override public void close(){closed=true;ready=false;if(recognizer!=null)recognizer.close();}
}
