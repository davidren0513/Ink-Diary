package com.inkbound.diary;

import android.content.res.AssetManager;
import android.graphics.*;
import android.util.LruCache;
import org.json.*;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** Reveal the actual handwriting font with approximate stroke guides; never substitute a printed glyph. */
final class InkLettering {
    static final int CHARACTER_MS=320;
    private final AssetManager assets;
    private final LruCache<String,Glyph> cache=new LruCache<>(320);
    private final Paint mask=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path segment=new Path(), revealMask=new Path(), strokeMask=new Path();
    private static final Glyph MISSING=new Glyph();
    private static final class Glyph {float[][][] medians;float[] lengths,ends;float total;}
    InkLettering(AssetManager assets){this.assets=assets;mask.setStyle(Paint.Style.STROKE);mask.setStrokeCap(Paint.Cap.ROUND);mask.setStrokeJoin(Paint.Join.ROUND);mask.setStrokeWidth(240);}
    private Glyph get(String text){
        Glyph glyph=cache.get(text);if(glyph!=null)return glyph;
        int code=text.codePointAt(0);if(code<0x3400||code>0x9fff)return MISSING;
        try(InputStream in=assets.open("hanzi/"+Integer.toHexString(code)+".json")){
            java.io.ByteArrayOutputStream bytes=new java.io.ByteArrayOutputStream();byte[] buffer=new byte[4096];int n;while((n=in.read(buffer))!=-1)bytes.write(buffer,0,n);
            JSONObject data=new JSONObject(new String(bytes.toByteArray(),StandardCharsets.UTF_8));JSONArray medians=data.getJSONArray("medians");
            glyph=new Glyph();glyph.medians=new float[medians.length()][][];glyph.lengths=new float[medians.length()];glyph.ends=new float[medians.length()];
            for(int i=0;i<medians.length();i++){
                JSONArray points=medians.getJSONArray(i);glyph.medians[i]=new float[points.length()][2];
                for(int j=0;j<points.length();j++){JSONArray pt=points.getJSONArray(j);float[] current=glyph.medians[i][j];current[0]=(float)pt.getDouble(0);current[1]=(float)pt.getDouble(1);
                    if(j>0){float[] prev=glyph.medians[i][j-1];glyph.lengths[i]+=(float)Math.hypot(current[0]-prev[0],current[1]-prev[1]);}}
                glyph.total+=glyph.lengths[i]+110;glyph.ends[i]=glyph.total;
            }
        }catch(Exception ignored){glyph=MISSING;}
        cache.put(text,glyph);return glyph;
    }
    void draw(Canvas c,String text,float x,float baseline,Paint ink,float progress){
        if(progress<=0)return;
        // Every frame uses the same font as history, guide and settings, including the final frame.
        if(progress>=1){c.drawText(text,x,baseline,ink);return;}
        Glyph glyph=get(text);float size=ink.getTextSize(),width=ink.measureText(text);
        revealMask.reset();
        if(glyph!=MISSING){
            float at=Math.min(1,progress/.86f)*glyph.total,previous=0;
            for(int i=0;i<glyph.medians.length;i++){
                if(at<=previous)break;
                float portion=Math.min(1,(at-previous)/(glyph.ends[i]-previous));
                prefix(glyph.medians[i],glyph.lengths[i]*portion);
                mask.getFillPath(segment,strokeMask);revealMask.addPath(strokeMask);
                previous=glyph.ends[i];
            }
            Matrix transform=new Matrix();transform.setScale(size/1024,-size/1024);
            transform.postTranslate(x,baseline+size*.07f);revealMask.transform(transform);
        }
        // Stroke guides come from a different handwriting style. A final advancing pen mask
        // reveals flourishes outside those guides, without changing the finished letter shape.
        float sweep=glyph==MISSING?progress:Math.max(0,(progress-.72f)/.28f);
        if(sweep>0){float end=x-size*.6f+(width+size*1.2f)*sweep;Path clip=new Path();
            clip.moveTo(x-size,baseline-size*1.3f);clip.lineTo(end+size*.3f,baseline-size*1.3f);
            clip.lineTo(end-size*.3f,baseline+size*.4f);clip.lineTo(x-size,baseline+size*.4f);clip.close();revealMask.op(clip,Path.Op.UNION);}
        c.save();c.clipPath(revealMask);c.drawText(text,x,baseline,ink);c.restore();
    }
    private void prefix(float[][] points,float distance){
        segment.reset();segment.moveTo(points[0][0],points[0][1]);
        for(int i=1;i<points.length&&distance>0;i++){float[] a=points[i-1],b=points[i];float length=(float)Math.hypot(b[0]-a[0],b[1]-a[1]);float fraction=Math.min(1,distance/Math.max(.001f,length));segment.lineTo(a[0]+(b[0]-a[0])*fraction,a[1]+(b[1]-a[1])*fraction);distance-=length;}
    }
}
