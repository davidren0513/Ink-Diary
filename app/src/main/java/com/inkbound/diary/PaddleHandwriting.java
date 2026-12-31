package com.inkbound.diary;

import android.content.Context;
import android.graphics.*;
import android.os.Handler;
import android.os.Looper;
import ai.onnxruntime.*;
import org.json.JSONArray;
import java.io.*;
import java.nio.FloatBuffer;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Bundled PP-OCRv5 high-accuracy line recognition. All initialization and inference stays off the UI thread. */
final class PaddleHandwriting implements RecognitionEngine {
    private final Context context;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private volatile boolean ready,closed;
    private OrtSession session;
    private OrtEnvironment environment;
    private String[] characters;
    PaddleHandwriting(Context context){this.context=context.getApplicationContext();}
    @Override public boolean isReady(){return ready&&!closed;}
    @Override public boolean isDownloading(){return false;}
    @Override public void prepare(Status callback){
        if(closed)return;
        callback.changed(isReady(),isReady()?"内置手写识别已就绪":"正在唤醒内置手写识别，无需联网…");
        worker.execute(()->{
            try{
                if(closed)return;
                if(session==null){
                    environment=OrtEnvironment.getEnvironment();
                    // Load from a private, versioned file: do not hold an 81 MiB model byte array in Java heap.
                    File model=localModel();
                    try(OrtSession.SessionOptions options=new OrtSession.SessionOptions()){
                        options.setIntraOpNumThreads(2);options.setInterOpNumThreads(1);
                        options.setSessionLogLevel(OrtLoggingLevel.ORT_LOGGING_LEVEL_ERROR);
                        session=environment.createSession(model.getAbsolutePath(),options);
                    }
                    try(InputStream in=context.getAssets().open("recognition/characters.json")){
                        JSONArray list=new JSONArray(new String(read(in),java.nio.charset.StandardCharsets.UTF_8));characters=new String[list.length()];for(int i=0;i<characters.length;i++)characters[i]=list.getString(i);
                    }
                }
                ready=true;main.post(()->{if(!closed)callback.changed(true,"内置手写识别已就绪，无需下载");});
            }catch(Exception|LinkageError error){
                ready=false;releaseSession();android.util.Log.e("InkboundRecognition","Paddle initialization failed",error);
                main.post(()->{if(!closed)callback.changed(false,"内置手写识别未能启动，轻点重试。");});
            }
        });
    }
    private File localModel()throws IOException{
        File model=new File(context.getNoBackupFilesDir(),"ppocr-d9dc333c9c7b042c.onnx");
        if(model.isFile()&&model.length()==84503027L)return model;
        File temporary=File.createTempFile("ppocr-",".tmp",context.getNoBackupFilesDir());
        try{
            try(InputStream in=context.getAssets().open("recognition/ppocr-v5.onnx");FileOutputStream out=new FileOutputStream(temporary)){
                byte[] buffer=new byte[32768];int n;while((n=in.read(buffer))!=-1)out.write(buffer,0,n);out.getFD().sync();
            }
            if(!temporary.renameTo(model))throw new IOException("Cannot install bundled model");return model;
        }finally{if(temporary.exists())temporary.delete();}
    }
    private static byte[] read(InputStream in)throws IOException{ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buffer=new byte[16384];int n;while((n=in.read(buffer))!=-1)out.write(buffer,0,n);return out.toByteArray();}
    @Override public void recognize(List<Ink.Stroke> strokes,float aspect,Listener callback){
        if(!isReady()){callback.error("内置手写识别正在准备，请稍候再试。");return;}
        List<Ink.Stroke> copy=Ink.copy(strokes);
        worker.execute(()->{
            try{
                if(closed)return;
                StringBuilder text=new StringBuilder();
                for(List<Ink.Stroke> line:lines(copy,aspect)){
                    Bitmap bitmap=rasterize(line,aspect);
                    if(bitmap==null)continue;
                    Result result;
                    try{result=infer(bitmap);}finally{bitmap.recycle();}
                    // Reject uncertain lines as a whole, rather than silently dropping words from a question.
                    if(result.text.isEmpty()||result.confidence<.5f)throw new IOException("uncertain handwriting");
                    if(text.length()>0)text.append('\n');text.append(result.text);
                }
                if(text.length()==0)throw new IOException("empty handwriting");
                String answer=text.toString();main.post(()->{if(!closed)callback.result(answer);});
            }catch(Exception|LinkageError error){
                android.util.Log.w("InkboundRecognition","Paddle could not read handwriting",error);
                main.post(()->{if(!closed)callback.error("这几笔我还拿不准。请添几笔，或在设置中试试笔迹增强。");});
            }
        });
    }
    static final class Result {final String text;final float confidence;Result(String t,float c){text=t;confidence=c;}}
    private Result infer(Bitmap bitmap)throws OrtException{
        int width=Math.min(3200,Math.max(1,(int)Math.ceil(bitmap.getWidth()*48.0/bitmap.getHeight()))),padded=Math.max(320,width);
        Bitmap resized=Bitmap.createScaledBitmap(bitmap,width,48,true);
        int[] pixels=new int[width*48];resized.getPixels(pixels,0,width,0,0,width,48);if(resized!=bitmap)resized.recycle();
        float[] input=new float[3*48*padded];
        // Reference RecResizeImg: 48px high, preserve aspect, (pixel / 255 - .5) / .5, zero right padding.
        for(int y=0;y<48;y++)for(int x=0;x<width;x++){
            float value=Color.red(pixels[y*width+x])/127.5f-1;
            for(int c=0;c<3;c++)input[c*48*padded+y*padded+x]=value;
        }
        try(OnnxTensor tensor=OnnxTensor.createTensor(environment,FloatBuffer.wrap(input),new long[]{1,3,48,padded});
            OrtSession.Result result=session.run(Collections.singletonMap("x",tensor))){
            float[][] scores=((float[][][])result.get(0).getValue())[0];StringBuilder text=new StringBuilder();int previous=-1,count=0;float sum=0;
            for(float[] row:scores){int best=0;for(int i=1;i<row.length;i++)if(row[i]>row[best])best=i;
                if(best!=0&&best!=previous){if(best>=characters.length)throw new IllegalStateException("dictionary mismatch");text.append(characters[best]);sum+=row[best];count++;}previous=best;
            }
            // OCR sometimes inserts layout spaces within Chinese words and handwritten numbers.
            String value=text.toString().trim().replaceAll("(?<=[\\p{IsHan}0-9]) +(?=[\\p{IsHan}0-9])","");
            return new Result(value,count==0?0:sum/count);
        }
    }
    static List<List<Ink.Stroke>> lines(List<Ink.Stroke> strokes,float aspect){
        List<Ink.Stroke> sorted=new ArrayList<>();List<Float> spans=new ArrayList<>();
        for(Ink.Stroke s:strokes)if(!s.points.isEmpty()){sorted.add(s);RectF r=bounds(Collections.singletonList(s),aspect);spans.add(Math.max(r.width(),r.height()));}
        List<List<Ink.Stroke>> result=new ArrayList<>();if(sorted.isEmpty())return result;
        Collections.sort(spans);float gap=Math.max(.004f,spans.get((spans.size()-1)*3/4)*.4f);
        sorted.sort((a,b)->Float.compare(bounds(Collections.singletonList(a),aspect).top,bounds(Collections.singletonList(b),aspect).top));
        float bottom=-Float.MAX_VALUE;List<Ink.Stroke> line=null;
        for(Ink.Stroke s:sorted){RectF r=bounds(Collections.singletonList(s),aspect);if(line==null||r.top-bottom>gap){line=new ArrayList<>();result.add(line);bottom=r.bottom;}line.add(s);bottom=Math.max(bottom,r.bottom);}
        return result;
    }
    private static RectF bounds(List<Ink.Stroke> strokes,float aspect){
        float l=Float.MAX_VALUE,t=l,r=-l,b=-l;
        for(Ink.Stroke s:strokes)for(Ink.Point p:s.points){l=Math.min(l,p.x*aspect);r=Math.max(r,p.x*aspect);t=Math.min(t,p.y);b=Math.max(b,p.y);}
        return new RectF(l,t,r,b);
    }
    static Bitmap rasterize(List<Ink.Stroke> strokes,float aspect){
        if((Float.isNaN(aspect)||Float.isInfinite(aspect))||aspect<=0)return null;RectF r=bounds(strokes,aspect);if(r.left==Float.MAX_VALUE)return null;
        float scale=Math.min(2400,Math.min(3000/Math.max(.005f,r.width()),120/Math.max(.01f,r.height())));int pad=4;
        Bitmap bitmap=Bitmap.createBitmap(Math.max(8,(int)Math.ceil(r.width()*scale)+pad*2),Math.max(8,(int)Math.ceil(r.height()*scale)+pad*2),Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(bitmap);canvas.drawColor(Color.WHITE);Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);paint.setColor(Color.BLACK);paint.setStyle(Paint.Style.STROKE);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);paint.setStrokeWidth(Math.max(2,Math.min(4,r.height()*scale*.025f)));
        for(Ink.Stroke s:strokes){if(s.points.isEmpty())continue;Path path=new Path();Ink.Point first=s.points.get(0);float x=(first.x*aspect-r.left)*scale+pad,y=(first.y-r.top)*scale+pad;path.moveTo(x,y);
            if(s.points.size()==1)canvas.drawPoint(x,y,paint);else {for(int i=1;i<s.points.size();i++){Ink.Point p=s.points.get(i);path.lineTo((p.x*aspect-r.left)*scale+pad,(p.y-r.top)*scale+pad);}canvas.drawPath(path,paint);}}
        return bitmap;
    }
    private void releaseSession(){if(session!=null){try{session.close();}catch(OrtException ignored){}session=null;}}
    @Override public void close(){closed=true;ready=false;worker.execute(this::releaseSession);worker.shutdown();}
}
