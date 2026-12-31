package com.inkbound.diary;

import android.content.Context;
import android.graphics.*;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.ArrayList;
import java.util.List;

/**
 * 单页 Canvas 视图，同时负责触摸路由和墨迹、显字、飘散、翻页的播放时序。
 * 系统窗口固定竖屏；replyRotation 仅旋转纸上回复，不能改为随传感器实时旋转。
 * 长回复由 ReplyPages 按真实字体测量；最后一屏消失后才允许顶部问题提示出现。
 * 单指用于书写，双指用于翻页；不要重新引入占用边缘的单指翻页区域。
 */
public final class DiaryView extends View {
    public enum Screen { OPENING, DIARY, GUIDE, HISTORY, SETTINGS, MODELS }
    public interface Host {
        void ink(List<Ink.Stroke> strokes,int version);
        void symbol(Symbols.Kind kind);
        void edge(int direction);
        void action(String id);
        boolean canWrite();
        float stopSeconds();
        boolean leftHanded();
        float penWidth();
    }
    public static final class Row {
        final String id,title,detail;
        public Row(String id,String title,String detail){this.id=id;this.title=title;this.detail=detail;}
    }
    private static final int INK=Color.rgb(61,49,39),MUTED=Color.rgb(132,112,86);
    private Host host;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG),pen=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Typeface script;
    private final InkLettering lettering;
    private final QuillInk quill=new QuillInk();
    private final InkDust answerDust=new InkDust(),strokeDust=new InkDust();
    private final float density;
    private Bitmap paper;
    private final DiaryAudio audio;
    private OpeningScene opening;
    private int replyRotation;
    private int nextReplyRotation=-1;
    private final WritingDirection writingDirection=new WritingDirection();
    void deviceDirection(int degrees){writingDirection.update(degrees,SystemClock.uptimeMillis());}
    int writingRotation(){return writingDirection.result();}
    void nextReplyRotation(int degrees){nextReplyRotation=degrees;}
    private long pausedAt;
    private float lastReveal;
    private ReplyPages replyPlan;
    private int replyPageIndex;
    private boolean continuationCancelled;
    private String questionHint="";
    private long hintStart;
    private final TextPaint hintPaint=new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private StaticLayout hintLayout;
    private int hintWidth,hintHeight;
    private float planWidth,planHeight,planFont;
    private final RectF replyArea=new RectF();
    public void opening(){clearInk();screen=Screen.OPENING;opening=new OpeningScene(getContext(),script);audio.cover(true);invalidate();}
    public void openBook(){if(screen==Screen.OPENING&&opening!=null&&opening.begin(getWidth(),getHeight())){audio.cover(false);invalidate();}}
    public void replyRotation(int degrees){if(replyRotation!=degrees){replyRotation=degrees;replyPlan=null;replyPageIndex=0;}scroll=0;invalidate();}
    int replyRotation(){return replyRotation;}
    public void pauseAudio(){pausedAt=SystemClock.uptimeMillis();audio.pause();}
    public void resumeAudio(){
        if(pausedAt>0){long pause=SystemClock.uptimeMillis()-pausedAt;if(revealStart>0)revealStart+=pause;if(fadeStart>0)fadeStart+=pause;if(answerHoldStart>0)answerHoldStart+=pause;if(absorbStart>0)absorbStart+=pause;if(hintStart>0)hintStart+=pause;if(opening!=null)opening.shiftTime(pause);pausedAt=0;}
        audio.resume();invalidate();
    }
    private Screen screen=Screen.DIARY;
    private final List<Ink.Stroke> strokes=new ArrayList<>();
    private Ink.Stroke active;
    private int version=0,activePointer=-1;
    private float downX,downY,lastY,scroll=0,maxScroll=0;
    private boolean moved,multiScroll,gestureConsumed;
    private float multiDownX,multiDownY,multiDx,multiDy;
    private long lastStylus=0;
    private String answer="",status="",pageTitle="",historyText="",footer="";
    private List<Row> rows=new ArrayList<>();
    private final List<Hit> hits=new ArrayList<>();
    private float reveal=0,answerOpacity=1;
    private long revealStart=0,fadeStart=0,absorbStart=0,flipStart=0;
    private boolean revealAnimating=false,replyComplete=false,automaticFade=false;
    private long answerHoldStart=0,answerHoldMillis=REPLY_HOLD_MS;
    private int flipDirection=1;
    static final long REPLY_HOLD_MS=3000;
    private Runnable afterAbsorb;
    private int demoGeneration;
    private final Runnable submit=()->{if(screen==Screen.DIARY&&!strokes.isEmpty()&&active==null&&host.canWrite())host.ink(Ink.copy(strokes),version);};
    private final Runnable recognizeSymbol=()->{
        if(screen!=Screen.DIARY||strokes.isEmpty())return;
        Symbols.Kind kind=Symbols.recognize(strokes,getWidth()/(float)Math.max(1,getHeight()),host.leftHanded());
        if(kind!=Symbols.Kind.NONE){clearInk();host.symbol(kind);}

    };
    private static final class Hit {RectF rect;String id;Hit(RectF r,String id){rect=r;this.id=id;}}
    public DiaryView(Context context,Host host){
        super(context);this.host=host;audio=new DiaryAudio(context);lettering=new InkLettering(context.getAssets());density=getResources().getDisplayMetrics().density;
        Typeface face;try{face=Typeface.createFromAsset(context.getAssets(),"fonts/LongCang-Regular.ttf");}catch(Exception e){face=Typeface.create("serif",Typeface.NORMAL);}script=face;
        setFocusable(true);setContentDescription("魔法日记。手写交谈，双指横滑翻页，角落画符号打开功能。");
        pen.setStrokeCap(Paint.Cap.ROUND);pen.setStrokeJoin(Paint.Join.ROUND);
    }
    float dp(float v){return v*density;}
    public int inkVersion(){return version;}
    public Screen screen(){return screen;}
    public void status(String message){status=message;invalidate();}
    public String status(){return status;}
    public void diary(String text,boolean animate){nextReplyRotation=-1;demoGeneration++;screen=Screen.DIARY;scroll=0;clearInk();setAnswer(text,animate);invalidate();}
    public void setAnswer(String text,boolean animate){
        if(nextReplyRotation>=0){replyRotation(nextReplyRotation);nextReplyRotation=-1;}
        questionHint="";hintStart=0;hintLayout=null;
        replyComplete=false;automaticFade=false;answerHoldStart=0;answerHoldMillis=REPLY_HOLD_MS;
        answer=text;replyPlan=null;replyPageIndex=0;continuationCancelled=false;answerOpacity=1;fadeStart=0;revealStart=SystemClock.uptimeMillis();revealAnimating=animate;
        answerDust.clear();reveal=animate?0:answer.length();lastReveal=reveal;scroll=0;invalidate();
    }
    public void updateAnswer(String text){if(answer.isEmpty()||answerOpacity<1||fadeStart>0){setAnswer(text,true);return;}answer=text;replyPlan=null;if(!revealAnimating){revealAnimating=true;revealStart=SystemClock.uptimeMillis()-(long)(reveal*InkLettering.CHARACTER_MS);}invalidate();}
    /** Hold starts after the final letter, with a longer pause for the first meeting. */
    public void completeReply(){completeReply(REPLY_HOLD_MS);}
    public void completeReply(long holdMillis){answerHoldMillis=holdMillis;replyComplete=true;questionHint=ReplyEnding.closingQuestion(answer);hintLayout=null;invalidate();}
    public void guide(){continuationCancelled=true;demoGeneration++;screen=Screen.GUIDE;scroll=0;handler.removeCallbacks(submit);handler.removeCallbacks(recognizeSymbol);invalidate();}
    public void history(String title,String text,String hint){continuationCancelled=true;demoGeneration++;screen=Screen.HISTORY;pageTitle=title;historyText=text;footer=hint;scroll=0;invalidate();}
    public void rows(Screen target,String title,List<Row> rows,String footer){continuationCancelled=true;demoGeneration++;screen=target;pageTitle=title;this.rows=rows;this.footer=footer;scroll=0;invalidate();}
    public void clearInk(){writingDirection.clear();handler.removeCallbacks(submit);handler.removeCallbacks(recognizeSymbol);strokes.clear();quill.clear();active=null;activePointer=-1;version++;strokeDust.clear();absorbStart=0;afterAbsorb=null;invalidate();}
    public void stopTimers(){handler.removeCallbacks(submit);handler.removeCallbacks(recognizeSymbol);}
    public void resumeWriting(){if(!strokes.isEmpty()){handler.postDelayed(recognizeSymbol,800);if(host.canWrite())handler.postDelayed(submit,(long)(host.stopSeconds()*1000));}}
    public void absorb(Runnable completed){continuationCancelled=true;stopTimers();captureDust(strokeDust,false);absorbStart=SystemClock.uptimeMillis();afterAbsorb=completed;invalidate();}
    public void flip(int direction){flipDirection=direction>0?1:-1;audio.page();flipStart=SystemClock.uptimeMillis();invalidate();}
    public void demo(){
        diary("你是谁？",true);status="墨迹演示 · 预置文字，双指横滑返回";int ticket=demoGeneration;
        handler.postDelayed(()->{if(ticket==demoGeneration){startAnswerFade(SystemClock.uptimeMillis());invalidate();}},2100);
        handler.postDelayed(()->{if(ticket==demoGeneration)setAnswer("我是困在这本书里的精灵。\n\n依照书中的约定，\n我会用墨迹回答你的问题。",true);},3700);
    }
    public void dispose(){audio.close();if(opening!=null)opening.close();handler.removeCallbacksAndMessages(null);if(paper!=null){paper.recycle();paper=null;}}
    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){
        super.onSizeChanged(w,h,oldw,oldh);
        if(oldw>0&&oldh>0&&!strokes.isEmpty()){
            float scale=Math.min(w/(float)oldw,h/(float)oldh),dx=(w-oldw*scale)/2,dy=(h-oldh*scale)/2;
            for(Ink.Stroke s:strokes)for(int i=0;i<s.points.size();i++){Ink.Point p=s.points.get(i);s.points.set(i,new Ink.Point((p.x*oldw*scale+dx)/w,(p.y*oldh*scale+dy)/h,p.pressure,p.time));}
        }
        if(paper!=null)paper.recycle();paper=makePaper(w,h);scroll=0;

    }
    private Bitmap makePaper(int w,int h){
        Bitmap result=Bitmap.createBitmap(Math.max(1,w),Math.max(1,h),Bitmap.Config.ARGB_8888);Canvas c=new Canvas(result);c.drawColor(0xff271d12);
        Paint wash=new Paint(Paint.DITHER_FLAG);
        wash.setShader(new RadialGradient(w*.5f,h*.45f,Math.max(w,h)*.75f,
                0xfffaf0d5,0xffd8b984,Shader.TileMode.CLAMP));
        c.drawRect(0,0,w,h,wash);
        return result;
    }
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);if(paper!=null)canvas.drawBitmap(paper,0,0,null);hits.clear();
        long now=SystemClock.uptimeMillis();
        if(screen!=Screen.DIARY)audio.writing(false);
        if(screen==Screen.OPENING){
            drawGuide(canvas,now);
            if(opening.draw(canvas,getWidth(),getHeight(),now,audio)){opening=null;host.action("opened");}else postInvalidateOnAnimation();
            return;
        }
        if(screen==Screen.DIARY)drawDiary(canvas,now);
        else if(screen==Screen.GUIDE)drawGuide(canvas,now);
        else if(screen==Screen.HISTORY)drawHistory(canvas);
        else drawRows(canvas);
        if(!status.isEmpty()&&screen==Screen.DIARY) {
            paint.setTypeface(script);paint.setTextSize(dp(14));paint.setColor(MUTED);paint.setAlpha(220);
            drawWrapped(canvas,status,dp(28),getHeight()-dp(57),getWidth()-dp(56),dp(21),paint,Float.MAX_VALUE);
            hits.add(new Hit(new RectF(0,getHeight()-dp(74),getWidth(),getHeight()),"status"));
        }
        if(flipStart>0){float t=(now-flipStart)/650f;if(t>=1)flipStart=0;else {float position=getWidth()*(flipDirection>0?t:1-t);paint.setAlpha(255);paint.setShader(new LinearGradient(position-dp(70),0,position+dp(70),0,new int[]{0x003d2c19,0x50453520,0x00fff2da},null,Shader.TileMode.CLAMP));canvas.drawRect(0,0,getWidth(),getHeight(),paint);paint.setShader(null);postInvalidateOnAnimation();}}
    }
    private void drawDiary(Canvas c,long now){
        ensureReplyLayout();
        if(fadeStart>0){
            if(now-fadeStart>=1400&&automaticFade&&!continuationCancelled&&replyPageIndex+1<replyPlan.pages.size()){
                replyPageIndex++;answerOpacity=1;fadeStart=0;answerHoldStart=0;automaticFade=false;answerDust.clear();
                reveal=lastReveal=0;revealStart=now;revealAnimating=true;postInvalidateOnAnimation();
            }else {answerOpacity=(float)Math.pow(Math.max(0,1-(now-fadeStart)/1400f),1.7);if(now-fadeStart<1400)postInvalidateOnAnimation();}
        }
        int length=currentReplyPage().text.length();
        if(revealAnimating){reveal=(now-revealStart)/(float)InkLettering.CHARACTER_MS;if(reveal>=length){revealAnimating=false;reveal=length;}else postInvalidateOnAnimation();}
        if(replyComplete&&length>0&&!revealAnimating&&fadeStart==0){
            if(answerHoldStart==0)answerHoldStart=now;
            long remaining=answerHoldMillis-(now-answerHoldStart);
            if(remaining<=0){automaticFade=true;startAnswerFade(now);postInvalidateOnAnimation();}
            else postInvalidateDelayed(remaining);
        }
        audio.writing(revealAnimating&&reveal>lastReveal&&fadeStart==0&&!answer.isEmpty());lastReveal=reveal;
        paint.setTypeface(script);paint.setColor(INK);paint.setAlpha((int)(255*answerOpacity));
        drawCenteredReply(c,paint,reveal);
        if(fadeStart>0)answerDust.draw(c,(now-fadeStart)/1400f);
        drawQuestionHint(c,now);
        float absorb=absorbStart==0?0:Math.min(1,(now-absorbStart)/1550f);
        drawInk(c,absorb);strokeDust.draw(c,absorb);
        if(absorbStart!=0){if(absorb<1)postInvalidateOnAnimation();else {Runnable completion=afterAbsorb;clearInk();if(completion!=null)handler.post(completion);}}

    }
    String visibleQuestionHint(){
        return screen==Screen.DIARY&&replyComplete&&automaticFade&&!continuationCancelled
                &&answerOpacity==0&&replyPlan!=null&&replyPageIndex==replyPlan.pages.size()-1
                &&strokes.isEmpty()?questionHint:"";
    }
    private void drawQuestionHint(Canvas c,long now){
        if(visibleQuestionHint().isEmpty())return;
        if(hintStart==0)hintStart=now;
        int width=Math.max(1,(int)(getWidth()*.78f)),height=Math.max(1,(int)(getHeight()*.23f));
        if(hintLayout==null||hintWidth!=width||hintHeight!=height){
            hintWidth=width;hintHeight=height;hintPaint.setTypeface(script);hintPaint.setColor(INK);
            float size=dp(getResources().getConfiguration().smallestScreenWidthDp>=600?24:18);
            do{
                hintPaint.setTextSize(size);
                hintLayout=StaticLayout.Builder.obtain(questionHint,0,questionHint.length(),hintPaint,width)
                        .setAlignment(Layout.Alignment.ALIGN_CENTER).setIncludePad(true)
                        .setLineSpacing(dp(3),1)
                        .setMaxLines(4).setEllipsize(TextUtils.TruncateAt.END).build();
                size-=dp(1);
            }while(hintLayout.getHeight()>height&&size>=dp(12));
        }
        float elapsed=now-hintStart;
        // A seven-second breath, with a soft entrance and no writing sound.
        float breath=(float)(.5-.5*Math.cos(elapsed*2*Math.PI/7000));
        hintPaint.setAlpha((int)((25+53*breath)*Math.min(1,elapsed/1800)));
        c.save();c.translate((getWidth()-width)/2f,getHeight()*.065f);hintLayout.draw(c);c.restore();
        postInvalidateDelayed(50);
    }
    private void startAnswerFade(long now){captureDust(answerDust,true);revealAnimating=false;fadeStart=now;}
    private void captureDust(InkDust dust,boolean reply){
        if(getWidth()<1||getHeight()<1)return;
        float captureScale=Math.min(1,1400f/Math.max(getWidth(),getHeight()));
        Bitmap layer=Bitmap.createBitmap(Math.max(1,(int)(getWidth()*captureScale)),Math.max(1,(int)(getHeight()*captureScale)),Bitmap.Config.ARGB_8888);Canvas c=new Canvas(layer);c.scale(captureScale,captureScale);
        if(reply){Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setTypeface(script);p.setColor(INK);drawCenteredReply(c,p,reveal);
        }else drawInk(c,0);
        dust.capture(layer,density,captureScale);layer.recycle();
    }
    private void ensureReplyLayout(){
        float w=replyRotation%180==0?getWidth():getHeight(),h=replyRotation%180==0?getHeight():getWidth();
        float font=Math.min(dp(getResources().getConfiguration().smallestScreenWidthDp>=600?72:38),Math.min(w*.091f,h*.105f));
        replyArea.set(getWidth()*.08f,getHeight()*.10f,getWidth()*.92f,Math.max(getHeight()*.45f,Math.min(getHeight()*.90f,getHeight()-dp(90))));
        float width=(replyRotation%180==0?replyArea.width():replyArea.height())-font*.30f,height=replyRotation%180==0?replyArea.height():replyArea.width();
        if(replyPlan==null||planWidth!=width||planHeight!=height||planFont!=font){
            paint.setTypeface(script);replyPlan=new ReplyPages(answer,paint,Math.max(1,width),Math.max(1,height),Math.max(1,font));
            planWidth=width;planHeight=height;planFont=font;replyPageIndex=Math.min(replyPageIndex,replyPlan.pages.size()-1);
        }
    }
    private ReplyPages.Page currentReplyPage(){return replyPlan.pages.get(replyPageIndex);}
    int replyPageCount(){ensureReplyLayout();return replyPlan.pages.size();}
    int replyPageIndex(){return replyPageIndex;}
    int replyCapacity(){ensureReplyLayout();return replyPlan.estimatedCharacters;}
    String visibleReply(){ensureReplyLayout();return currentReplyPage().text;}
    String replyBudgetHint(){
        int capacity=replyCapacity();
        if(nextReplyRotation>=0&&nextReplyRotation!=replyRotation){
            float w=nextReplyRotation%180==0?getWidth():getHeight(),h=nextReplyRotation%180==0?getHeight():getWidth();
            float font=Math.min(dp(getResources().getConfiguration().smallestScreenWidthDp>=600?72:38),Math.min(w*.091f,h*.105f));
            float width=(nextReplyRotation%180==0?replyArea.width():replyArea.height())-font*.30f,height=nextReplyRotation%180==0?replyArea.height():replyArea.width();
            capacity=new ReplyPages("",paint,Math.max(1,width),Math.max(1,height),Math.max(1,font)).estimatedCharacters;
        }
        int budget=Math.max(12,Math.min(55,(int)(capacity*.75f)));
        return "本轮纸面容量提示：按当前设备、书写时的设备方向和大字手写排版，常规中文约可容纳"+capacity+"字（含标点，换行会减少容量）。优先把完整回复控制在"+budget+"字内，包含末尾的一个引导问题。必要说明不可遗漏；确实较长时用完整短句分段，应用会逐屏显示。不要在回复中提到容量提示。";
    }
    private void drawCenteredReply(Canvas c,Paint p,float visible){
        ensureReplyLayout();ReplyPages.Page page=currentReplyPage();maxScroll=0;
        p.setTextSize(replyPlan.font);float height=Math.max(0,page.lines.size()-1)*replyPlan.lineHeight+replyPlan.bottom-replyPlan.top;
        float y=(replyPlan.height-height)/2-replyPlan.top;
        c.save();c.clipRect(replyArea);c.translate(replyArea.centerX(),replyArea.centerY());c.rotate(replyRotation);c.translate(-replyPlan.width/2,-replyPlan.height/2);
        int alpha=p.getAlpha();
        for(ReplyPages.Line line:page.lines){
            String text=page.text.substring(line.start,line.end);float x=(replyPlan.width-line.advance)/2;
            for(int i=0;i<text.length();){int cp=text.codePointAt(i),n=Character.charCount(cp);String glyph=new String(Character.toChars(cp));float progress=Math.max(0,Math.min(1,(visible-line.start-i)/n));
                if(progress>0)lettering.draw(c,glyph,x,y,p,progress);x+=p.measureText(glyph);i+=n;
            }y+=replyPlan.lineHeight;
        }p.setAlpha(alpha);c.restore();
    }
    private void drawInk(Canvas c,float absorb){
        pen.setShader(null);pen.setColor(INK);pen.setStyle(Paint.Style.STROKE);
        int index=0;
        for(Ink.Stroke s:strokes){
            if(s.points.isEmpty())continue;
            float delay=(index++%7)*.035f;float remaining=1-Math.max(0,Math.min(1,(absorb-delay)/(1-delay)));
            pen.setAlpha((int)(255*remaining*remaining));
            float w=dp(host.penWidth());
            quill.draw(c,s,getWidth(),getHeight(),w,density,s!=active,pen);
        }
        pen.setAlpha(255);
    }
    private float drawWrapped(Canvas c,String text,float x,float y,float width,float lineHeight,Paint p,float visible){
        float cursor=x,startY=y;int position=0,originalAlpha=p.getAlpha();
        for(int offset=0;offset<text.length();){int cp=text.codePointAt(offset);String glyph=new String(Character.toChars(cp));int size=Character.charCount(cp);offset+=size;
            if(cp=='\n'){cursor=x;y+=lineHeight;position+=size;continue;}
            float advance=p.measureText(glyph);if(cursor+advance>x+width&&cursor>x&&"，。？！；：、）’”》".indexOf(cp)<0){cursor=x;y+=lineHeight;}
            float a=Math.min(1,Math.max(0,(visible-position)/size));
            boolean inkText=screen==Screen.DIARY&&visible!=Float.MAX_VALUE;
            p.setAlpha(inkText?originalAlpha:(int)(originalAlpha*a));
            if(a>0&&y>-lineHeight&&y<getHeight()+lineHeight){if(inkText)lettering.draw(c,glyph,cursor,y,p,a);else c.drawText(glyph,cursor,y,p);}
            cursor+=advance;position+=size;
        }p.setAlpha(originalAlpha);return Math.max(y,startY)+lineHeight;
    }
    private void heading(Canvas c,String title,String sub){
        float x=dp(34);paint.setTypeface(script);paint.setColor(INK);paint.setAlpha(255);paint.setTextSize(dp(38));c.drawText(title,x,dp(66),paint);
        paint.setTypeface(script);paint.setTextSize(dp(14));paint.setColor(MUTED);c.drawText(sub,x,dp(92),paint);
        paint.setStrokeWidth(dp(.6f));paint.setColor(0x507e684b);c.drawLine(x,dp(109),getWidth()-x,dp(109),paint);
    }
    private void centered(Canvas c,String text,float y,float size){paint.setTypeface(script);paint.setColor(INK);paint.setAlpha(255);paint.setTextSize(size);c.drawText(text,(getWidth()-paint.measureText(text))/2,y,paint);}
    private void ornament(Canvas c,float y){
        float w=getWidth();paint.setColor(0xffaa845c);paint.setStrokeWidth(w*.001f);paint.setStyle(Paint.Style.STROKE);
        Path vine=new Path();vine.moveTo(w*.31f,y);vine.cubicTo(w*.43f,y-w*.025f,w*.57f,y+w*.025f,w*.69f,y);c.drawPath(vine,paint);
        paint.setStyle(Paint.Style.FILL);
        for(int i=0;i<5;i++){float x=w*.49f+i*w*.009f,cy=y-i*w*.008f;c.save();c.rotate(-35,x,cy);c.drawOval(new RectF(x,cy-w*.012f,x+w*.008f,cy+w*.008f),paint);c.restore();}
    }
    private void drawGuide(Canvas c,long now){
        float w=getWidth(),h=getHeight(),unit=Math.min(w,h*.60f);maxScroll=0;
        centered(c,"纸页的约定",h*.20f,unit*.104f);ornament(c,h*.244f);
        centered(c,"落笔，便能与我交谈。",h*.33f,unit*.054f);
        centered(c,"停笔片刻，墨迹散去，我来回应。",h*.373f,unit*.049f);
        centered(c,"双指左滑，开启新的谈话。",h*.454f,unit*.052f);
        centered(c,"双指右滑，读上一页的往事。",h*.497f,unit*.052f);
        centered(c,"在"+(host.leftHanded()?"左":"右")+"下角画下暗号。",h*.582f,unit*.052f);
        for(int i=0;i<3;i++){
            float cx=w*(.26f+i*.24f),size=unit*.082f;
            drawSymbol(c,new Symbols.Kind[]{Symbols.Kind.HISTORY,Symbols.Kind.SETTINGS,Symbols.Kind.GUIDE}[i],cx-size/2,h*.628f,size,1);
            paint.setTypeface(script);paint.setColor(INK);paint.setAlpha(255);paint.setTextSize(unit*.047f);String text=new String[]{"往页","设置","指引"}[i];c.drawText(text,cx-paint.measureText(text)/2,h*.704f,paint);
        }
        centered(c,"往页右滑读更早，上滑读下文；× 返回",h*.754f,unit*.033f);
        centered(c,"转向落笔，我便随你转向回应",h*.786f,unit*.033f);
        centered(c,"双指横滑，开始书写",h*.858f,unit*.054f);ornament(c,h*.887f);
    }
    private void drawSymbol(Canvas c,Symbols.Kind kind,float x,float y,float size,float progress){
        float[][] path=Symbols.template(kind);Path ghost=new Path();ghost.moveTo(x+path[0][0]*size,y+path[0][1]*size);for(int i=1;i<path.length;i++)ghost.lineTo(x+path[i][0]*size,y+path[i][1]*size);
        pen.setStyle(Paint.Style.STROKE);pen.setColor(INK);pen.setAlpha(110);pen.setStrokeWidth(dp(1.6f));c.drawPath(ghost,pen);
        Path line=new Path();line.moveTo(x+path[0][0]*size,y+path[0][1]*size);
        int end=Math.max(1,Math.min(path.length,(int)(path.length*Math.min(1,progress))));
        for(int i=1;i<end;i++)line.lineTo(x+path[i][0]*size,y+path[i][1]*size);
        pen.setStyle(Paint.Style.STROKE);pen.setColor(INK);pen.setAlpha(230);pen.setStrokeWidth(dp(1.6f));c.drawPath(line,pen);
    }
    private void drawClose(Canvas c){
        float size=dp(48),right=getWidth()-dp(20);paint.setColor(INK);paint.setStrokeWidth(dp(1.5f));c.drawLine(right-size+dp(16),dp(38),right-dp(16),dp(58),paint);c.drawLine(right-dp(16),dp(38),right-size+dp(16),dp(58),paint);hits.add(new Hit(new RectF(right-size,dp(22),right,dp(80)),"close"));
    }
    private void drawHistory(Canvas c){
        heading(c,pageTitle,footer);drawClose(c);
        c.save();c.clipRect(dp(30),dp(122),getWidth()-dp(30),getHeight()-dp(35));
        float margin=Math.max(dp(36),getWidth()*.10f);paint.setTypeface(script);paint.setTextSize(dp(21));paint.setColor(INK);
        float end=drawWrapped(c,historyText,margin,dp(158)-scroll,getWidth()-margin*2,dp(32),paint,Float.MAX_VALUE);maxScroll=Math.max(0,end+scroll-getHeight()+dp(50));c.restore();
    }
    private void drawRows(Canvas c){
        heading(c,pageTitle,footer);if(screen==Screen.SETTINGS)drawClose(c);float margin=dp(34),y=dp(147)-scroll;
        c.save();c.clipRect(margin,dp(120),getWidth()-margin,getHeight()-dp(38));
        for(Row row:rows){float top=y-dp(22);paint.setTypeface(script);paint.setTextSize(dp(28));paint.setColor(INK);y=drawWrapped(c,row.title,margin,y,getWidth()-2*margin,dp(31),paint,Float.MAX_VALUE);
            paint.setTypeface(script);paint.setTextSize(dp(16));paint.setColor(MUTED);y=drawWrapped(c,row.detail,margin,y+dp(1),getWidth()-margin*2,dp(23),paint,Float.MAX_VALUE);
            if(!row.id.isEmpty())hits.add(new Hit(new RectF(margin,Math.max(dp(120),top),getWidth()-margin,Math.min(getHeight()-dp(38),y+dp(8))),row.id));
            paint.setColor(0x187c684a);paint.setStrokeWidth(dp(.5f));c.drawLine(margin,y+dp(8),getWidth()-margin,y+dp(8),paint);y+=dp(36);
        }c.restore();maxScroll=Math.max(0,y+scroll-getHeight()+dp(40));paint.setTypeface(script);paint.setTextSize(dp(14));paint.setColor(MUTED);c.drawText("轻点文字操作 · 双指横滑返回",margin,getHeight()-dp(22),paint);
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        int action=e.getActionMasked();float x=e.getX(),y=e.getY();long now=SystemClock.uptimeMillis();
        if(screen==Screen.OPENING){if(action==MotionEvent.ACTION_UP&&y>getHeight()*.87f&&y<getHeight()*.97f&&x>getWidth()*.2f&&x<getWidth()*.8f){performClick();openBook();}return true;}
        boolean stylus=e.getToolType(0)==MotionEvent.TOOL_TYPE_STYLUS||e.getToolType(0)==MotionEvent.TOOL_TYPE_ERASER;
        if(stylus)lastStylus=now;
        if(!stylus&&lastStylus>0&&screen==Screen.DIARY&&now-lastStylus<600&&e.getPointerCount()==1)return true;
        if(action==MotionEvent.ACTION_DOWN){
            downX=x;downY=y;lastY=y;moved=false;multiScroll=false;gestureConsumed=false;
            if(screen==Screen.DIARY){
                boolean corner=Symbols.inCorner(x/getWidth(),y/getHeight(),host.leftHanded());
                if(host.canWrite()||corner){writingDirection.begin(now);continuationCancelled=true;stopTimers();activePointer=e.getPointerId(0);active=new Ink.Stroke();strokes.add(active);version++;addPoint(e,0);if(!answer.isEmpty()&&fadeStart==0)startAnswerFade(now);}
            }invalidate();return true;
        }
        if(gestureConsumed)return true;
        if(action==MotionEvent.ACTION_POINTER_DOWN){writingDirection.end();multiScroll=true;if(!automaticFade){fadeStart=0;answerOpacity=1;answerDust.clear();ensureReplyLayout();if(reveal<currentReplyPage().text.length()){revealAnimating=true;revealStart=now-(long)(reveal*InkLettering.CHARACTER_MS);}}multiDownX=(e.getX(0)+e.getX(1))/2;multiDownY=(e.getY(0)+e.getY(1))/2;lastY=multiDownY;multiDx=multiDy=0;if(active!=null){strokes.remove(active);active=null;version++;}activePointer=-1;if(strokes.isEmpty())writingDirection.clear();stopTimers();return true;}
        if(action==MotionEvent.ACTION_MOVE){
            if(Math.abs(y-downY)>dp(8)||Math.abs(x-downX)>dp(8))moved=true;
            if(multiScroll&&e.getPointerCount()>=2){float cx=(e.getX(0)+e.getX(1))/2,cy=(e.getY(0)+e.getY(1))/2;multiDx=cx-multiDownX;multiDy=cy-multiDownY;
                if(Math.abs(multiDy)>Math.abs(multiDx))scroll=Math.max(0,Math.min(maxScroll,scroll+lastY-cy));lastY=cy;invalidate();return true;}
            if(screen!=Screen.DIARY||multiScroll){scroll=Math.max(0,Math.min(maxScroll,scroll+lastY-y));lastY=y;invalidate();return true;}
            if(active!=null){int idx=e.findPointerIndex(activePointer);if(idx>=0){for(int i=0;i<e.getHistorySize();i++)active.add(e.getHistoricalX(idx,i)/getWidth(),e.getHistoricalY(idx,i)/getHeight(),e.getHistoricalPressure(idx,i),e.getHistoricalEventTime(i));addPoint(e,idx);}}invalidate();return true;
        }
        if(action==MotionEvent.ACTION_POINTER_UP&&multiScroll){
            if(Math.abs(multiDx)>dp(75)&&Math.abs(multiDx)>Math.abs(multiDy)*1.5f){host.edge(multiDx>0?1:-1);gestureConsumed=true;}
            return true;
        }
        if(action==MotionEvent.ACTION_UP){
            writingDirection.observe(now);writingDirection.end();
            if(multiScroll){multiScroll=false;resumeWriting();return true;}
            if(screen==Screen.HISTORY&&Math.abs(x-downX)>dp(65)&&Math.abs(x-downX)>Math.abs(y-downY)*1.5f){host.edge(x>downX?1:-1);return true;}
            if(!moved&&!multiScroll&&!(screen==Screen.DIARY&&Symbols.inCorner(x/getWidth(),y/getHeight(),host.leftHanded()))){for(Hit h:hits)if(h.rect.contains(x,y)){if(active!=null){strokes.remove(active);active=null;}performClick();host.action(h.id);return true;}}
            if(active!=null){addPoint(e,0);writingDirection.end();active=null;activePointer=-1;handler.postDelayed(recognizeSymbol,850);handler.postDelayed(submit,(long)(host.stopSeconds()*1000));}
            multiScroll=false;invalidate();return true;
        }
        if(action==MotionEvent.ACTION_CANCEL){writingDirection.end();if(active!=null)strokes.remove(active);active=null;activePointer=-1;if(strokes.isEmpty())writingDirection.clear();stopTimers();invalidate();return true;}
        return true;
    }
    private void addPoint(MotionEvent e,int idx){if(active==null)return;writingDirection.observe(SystemClock.uptimeMillis());float pressure=e.getToolType(idx)==MotionEvent.TOOL_TYPE_STYLUS?e.getPressure():.65f;active.add(e.getX(idx)/getWidth(),e.getY(idx)/getHeight(),pressure,e.getEventTime());}
    @Override public boolean performClick(){super.performClick();return true;}
    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info){super.onInitializeAccessibilityNodeInfo(info);info.setText(screen==Screen.OPENING?"墨契，无昼书库。点击屏幕下方开启此书。":screen==Screen.DIARY?answer+" "+status:screen==Screen.HISTORY?pageTitle+" "+historyText:screen==Screen.GUIDE?"使用指引：手写交谈，停笔回应。双指左滑新对话，右滑读往页；往页右滑读更早，上滑读下文。右下角画螺旋打开历史，三角形打开设置，一笔五角星打开指引。":pageTitle);}
}
