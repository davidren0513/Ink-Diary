package com.inkbound.diary;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.MotionEvent;
import android.os.Looper;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import java.io.File;
import java.io.FileOutputStream;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35, qualifiers="mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class PaperRenderTest {
    private static class Host implements DiaryView.Host {
        Symbols.Kind kind=Symbols.Kind.NONE;int turns=0,edges=0;
        public void ink(List<Ink.Stroke> strokes,int version){turns++;}
        public void symbol(Symbols.Kind kind){this.kind=kind;}
        public void edge(int direction){edges++;}
        public void action(String id){}
        public boolean canWrite(){return true;}
        public float stopSeconds(){return 3.5f;}
        public boolean leftHanded(){return false;}
        public float penWidth(){return 1.7f;}
    }
    private DiaryView view(int w,int h,Host host){DiaryView view=new DiaryView(RuntimeEnvironment.getApplication(),host);view.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));view.layout(0,0,w,h);return view;}
    private void save(DiaryView view,String name)throws Exception{
        Bitmap bitmap=Bitmap.createBitmap(view.getWidth(),view.getHeight(),Bitmap.Config.ARGB_8888);view.draw(new Canvas(bitmap));File folder=new File("build/outputs/previews");folder.mkdirs();try(FileOutputStream out=new FileOutputStream(new File(folder,name+".png"))){bitmap.compress(Bitmap.CompressFormat.PNG,100,out);}assertNotEquals(bitmap.getPixel(3,3),bitmap.getPixel(view.getWidth()/2,view.getHeight()/2));bitmap.recycle();
    }
    @Test public void phoneAndTabletScreensRender()throws Exception{
        DiaryView phone=view(412,915,new Host());phone.guide();save(phone,"phone-guide");phone.diary("我是困在这本书里的精灵。\n\n依照书中的约定，\n我会用墨迹回答你的问题。",false);save(phone,"phone-diary");
        phone.history("往页","你\n你是谁？\n\n精灵\n我是困在这本书里的精灵。\n你的每一笔，都能唤起这里的回声。\n\n你\n今天我很开心。\n\n精灵\n那就把这一刻留下吧。它值得占据一页。","2026.10.18  ·  1 / 3");save(phone,"phone-history");
        phone.rows(DiaryView.Screen.SETTINGS,"书中的约定",Arrays.asList(new DiaryView.Row("import","导入连接配置","选择 JSON 文件，无需键盘"),new DiaryView.Row("paste","从剪贴板导入","粘贴包含 HTTPS 地址的配置 JSON"),new DiaryView.Row("model","选择模型","尚未选择 · 轻点获取列表"),new DiaryView.Row("ink","识别方式","内置识别 · 无需下载；轻点启用笔迹增强")),"轻点文字调整，无需键盘。");save(phone,"phone-settings");phone.dispose();
        DiaryView tablet=view(1280,800,new Host());tablet.diary("你好，年轻的巫师。\n\n我是困在这本书里的精灵。\n你的每一笔，都能唤起这里的回声。",false);save(tablet,"tablet-landscape-diary");tablet.guide();save(tablet,"tablet-landscape-guide");tablet.dispose();
        DiaryView portrait=view(800,1280,new Host());portrait.diary("这本书的新主人，\n我该如何称呼你？昵称也可以。",false);save(portrait,"tablet-portrait-onboarding");portrait.dispose();
    }
    @Test public void formerEdgeGestureNowBecomesHandwriting(){Host host=new Host();DiaryView view=view(412,915,host);view.diary("",false);event(view,MotionEvent.ACTION_DOWN,40,400,0);event(view,MotionEvent.ACTION_MOVE,130,400,300);event(view,MotionEvent.ACTION_UP,160,400,400);Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(4));assertEquals(0,host.edges);assertEquals(1,host.turns);view.dispose();}
    @Test public void triangleOpensSettingsWithoutSendingChat(){Host host=new Host();DiaryView view=view(412,915,host);view.diary("",false);float[][] points=Symbols.template(Symbols.Kind.SETTINGS);long t=0;event(view,MotionEvent.ACTION_DOWN,310+points[0][0]*60,690+points[0][1]*60,t);
        for(int i=1;i<points.length;i++)for(int j=1;j<=15;j++){float u=j/15f;event(view,MotionEvent.ACTION_MOVE,310+(points[i-1][0]*(1-u)+points[i][0]*u)*60,690+(points[i-1][1]*(1-u)+points[i][1]*u)*60,t+=15);}
        event(view,MotionEvent.ACTION_UP,340,692,t+20);Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(4));assertEquals(Symbols.Kind.SETTINGS,host.kind);assertEquals(0,host.turns);view.dispose();}
    @Test public void deliveredPhysicalEdgeTouchesAreNotDiscarded(){Host host=new Host();DiaryView view=view(412,915,host);event(view,MotionEvent.ACTION_DOWN,4,400,0);event(view,MotionEvent.ACTION_MOVE,130,400,300);event(view,MotionEvent.ACTION_UP,160,400,400);Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(4));assertEquals(0,host.edges);assertEquals(1,host.turns);view.dispose();}
    @Test public void threeStrokeTriangleSurvivesPausesWhileReplyIsBusy(){Host host=new Host(){@Override public boolean canWrite(){return false;}};DiaryView view=view(412,915,host);view.diary("",false);
        float[][] sides={{300,620,350,730},{270,730,300,620},{350,730,270,730}};long t=0;
        for(float[] side:sides){event(view,MotionEvent.ACTION_DOWN,side[0],side[1],t);event(view,MotionEvent.ACTION_MOVE,side[2],side[3],t+100);event(view,MotionEvent.ACTION_UP,side[2],side[3],t+110);t+=1200;Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1100));}
        assertEquals(Symbols.Kind.SETTINGS,host.kind);assertEquals(0,host.turns);view.dispose();
    }
    private void fingers(DiaryView view,int action,float x,float y,long time){
        MotionEvent.PointerProperties[] props=new MotionEvent.PointerProperties[2];MotionEvent.PointerCoords[] coords=new MotionEvent.PointerCoords[2];
        for(int i=0;i<2;i++){props[i]=new MotionEvent.PointerProperties();props[i].id=i;props[i].toolType=MotionEvent.TOOL_TYPE_FINGER;coords[i]=new MotionEvent.PointerCoords();coords[i].x=x+i*40;coords[i].y=y+i*30;coords[i].pressure=.5f;coords[i].size=1;}
        MotionEvent e=MotionEvent.obtain(0,time,action,2,props,coords,0,0,1,1,0,0,android.view.InputDevice.SOURCE_TOUCHSCREEN,0);view.onTouchEvent(e);e.recycle();
    }
    @Test public void twoFingerHorizontalSwipeTurnsOnlyOnceWithoutInk(){Host host=new Host();DiaryView view=view(412,915,host);view.diary("",false);
        event(view,MotionEvent.ACTION_DOWN,90,400,0);fingers(view,MotionEvent.ACTION_POINTER_DOWN|(1<<8),90,400,10);fingers(view,MotionEvent.ACTION_MOVE,220,405,200);fingers(view,MotionEvent.ACTION_POINTER_UP|(1<<8),220,405,250);event(view,MotionEvent.ACTION_UP,220,405,280);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(4));assertEquals(1,host.edges);assertEquals(0,host.turns);view.dispose();
    }
    @Test public void twoFingerVerticalScrollDoesNotTurnPageOrLeaveInk(){Host host=new Host();DiaryView view=view(412,915,host);view.diary("书中的回声",false);
        event(view,MotionEvent.ACTION_DOWN,140,500,0);fingers(view,MotionEvent.ACTION_POINTER_DOWN|(1<<8),140,500,10);fingers(view,MotionEvent.ACTION_MOVE,145,300,200);fingers(view,MotionEvent.ACTION_POINTER_UP|(1<<8),145,300,250);event(view,MotionEvent.ACTION_UP,145,300,280);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(4));assertEquals(0,host.edges);assertEquals(0,host.turns);view.dispose();
    }
    @Test public void animationFramesRender()throws Exception{
        DiaryView phone=view(412,915,new Host());phone.diary("墨迹会回应你。",true);save(phone,"writing-0");
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(150));save(phone,"writing-1");
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(2000));save(phone,"writing-2");
        event(phone,MotionEvent.ACTION_DOWN,90,440,2200);event(phone,MotionEvent.ACTION_MOVE,180,450,2300);event(phone,MotionEvent.ACTION_UP,180,450,2400);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(700));save(phone,"drifting-1");
        phone.absorb(()->{});Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(750));save(phone,"drifting-ink");phone.dispose();
    }
    private void event(DiaryView v,int action,float x,float y,long time){MotionEvent e=MotionEvent.obtain(0,time,action,x,y,0);v.onTouchEvent(e);e.recycle();}
}
