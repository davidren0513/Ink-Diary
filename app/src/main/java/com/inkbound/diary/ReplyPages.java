package com.inkbound.diary;

import android.graphics.Paint;
import java.util.ArrayList;
import java.util.List;

/** Measures before drawing; every page fits the actual handwriting font and safe rectangle. */
final class ReplyPages {
    static final class Line {
        final int start,end,next;final float advance;
        Line(int start,int end,int next,float advance){this.start=start;this.end=end;this.next=next;this.advance=advance;}
    }
    static final class Page {
        final String text;final int start;final List<Line> lines;
        Page(String text,int start,List<Line> lines){this.text=text;this.start=start;this.lines=lines;}
    }
    final String text;
    final List<Page> pages=new ArrayList<>();
    final float width,height,font,lineHeight,top,bottom;
    final int maxLines,estimatedCharacters;
    ReplyPages(String raw,Paint paint,float width,float height,float font){
        this.width=width;this.height=height;this.font=font;paint.setTextSize(font);
        Paint.FontMetrics fm=paint.getFontMetrics();top=fm.top;bottom=fm.bottom;
        lineHeight=Math.max(font*1.62f,bottom-top);
        maxLines=Math.max(1,1+(int)Math.floor((height-(bottom-top))/lineHeight));
        estimatedCharacters=Math.max(1,(int)Math.floor(width/Math.max(1,paint.measureText("国"))))*maxLines;
        // Empty lines add no information on the small paper. History retains the original response.
        text=raw.replace("\r\n","\n").replace('\r','\n').replaceAll("\\n[\\t ]*\\n+","\n").trim();
        for(int start=0;start<text.length();){
            List<Line> fitting=wrap(text,start,paint,width,maxLines);
            int end=fitting.get(fitting.size()-1).next;
            if(end<text.length()){
                int preferred=-1,minimum=start+Math.min(12,(end-start)/3);
                for(int i=start;i<end;){int cp=text.codePointAt(i);i+=Character.charCount(cp);
                    if(i>=minimum&&(cp=='\n'||"。！？!?；;".indexOf(cp)>=0))preferred=i;
                }
                if(preferred<0){
                    for(int i=start;i<end;){int cp=text.codePointAt(i);i+=Character.charCount(cp);
                        if(i>=start+(end-start)/2&&"，、：, :".indexOf(cp)>=0)preferred=i;
                    }
                }
                if(preferred>start){end=preferred;while(end<text.length()&&end<fitting.get(fitting.size()-1).next&&("”’」』）".indexOf(text.charAt(end))>=0||Character.isWhitespace(text.charAt(end))))end++;}
            }
            String part=text.substring(start,end);pages.add(new Page(part,start,wrap(part,0,paint,width,Integer.MAX_VALUE)));start=end;
        }
        if(pages.isEmpty())pages.add(new Page("",0,new ArrayList<>()));
    }
    private static List<Line> wrap(String text,int offset,Paint paint,float width,int limit){
        List<Line> lines=new ArrayList<>();int start=offset;
        while(start<text.length()&&lines.size()<limit){
            int end=start;float used=0;
            while(end<text.length()&&text.charAt(end)!='\n'){
                int next=end+Character.charCount(text.codePointAt(end));float advance=paint.measureText(text,end,next);
                if(end>start&&used+advance>width)break;
                used+=advance;end=next;
            }
            if(end<text.length()&&text.charAt(end)!='\n'&&end>start&&"，。？！；：、）’”》」』!?;:,.".indexOf(text.charAt(end))>=0){
                int previous=text.offsetByCodePoints(end,-1);
                if(previous>start&&paint.measureText(text,previous,end+Character.charCount(text.codePointAt(end)))<=width)end=previous;
            }
            int next=end<text.length()&&text.charAt(end)=='\n'?end+1:end;
            float advance=0;for(int i=start;i<end;){int following=i+Character.charCount(text.codePointAt(i));advance+=paint.measureText(text,i,following);i=following;}
            lines.add(new Line(start,end,next,advance));start=next;
        }
        return lines;
    }
}
