package com.inkbound.diary;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.Window;
import org.json.JSONArray;
import org.json.JSONObject;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 纸面交互总协调器：识别、相识问答、按页对话、额度均由这里衔接。
 * 网络/识别在后台运行，回调通过主线程更新 DiaryView；异步结果必须核对页与笔迹版本。
 * 修改 send 时保留 reserve → complete/release 配对，避免失败扣次或并行超额。
 */
public class MainActivity extends Activity implements DiaryView.Host {
    private final Handler main=new Handler(Looper.getMainLooper());
    private DiaryStore store;
    private DiaryView paper;
    private RecognitionEngine handwriting;
    private DeviceDirection deviceDirection;
    private ChatQuota quota;
    private android.net.ConnectivityManager networkManager;
    private android.net.ConnectivityManager.NetworkCallback networkCallback;
    private SecretStore secrets;
    private final LinkClient client=new LinkClient();
    private final Map<String,Pending> pending=new HashMap<>();
    private String currentPage,prompt,editField="";
    private boolean destroyed,recognizing,absorbing,startupGuide,demo;
    private int generation,historyIndex;
    private List<DiaryStore.Page> historyPages=new ArrayList<>();
    private List<String> modelNames=new ArrayList<>();
    private String lastNotice="";
    private static final String[] FIELDS={"name","age","identity"};
    private static final class Pending {long userId;LinkClient.Call call;String text="";boolean done,failed,absorbed;String error="";}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);requestWindowFeature(Window.FEATURE_NO_TITLE);
        updateOrientation();
        store=new DiaryStore(this);store.recoverInterrupted();secrets=new SecretStore(this);currentPage=store.currentPage();
        try(java.io.InputStream in=getAssets().open("diary-system-prompt.txt")){prompt=LinkClient.readBounded(in,65536);}catch(Exception e){prompt="你是书中的魔法精灵。先认真回答用户的问题；用户愿意时才邀请探索星灯学院，用简单常识和小学知识推动轻松的互动故事。答错给提示，不强迫做题。暂停故事时只回答，用户主动继续才接回。只记住当前页，回复简短，每轮最多问一个问题。";}
        paper=new DiaryView(this,this);deviceDirection=new DeviceDirection(this,paper::deviceDirection);setContentView(paper);immersive();handwriting=createRecognitionEngine();
        quota=new ChatQuota(this);quota.recoverInterrupted();
        startupGuide=!store.prefs.getBoolean("guideSeen",false)||store.prefs.getInt("guideVersion",0)<3;
        paper.opening();
        prepareInk();
        networkManager=(android.net.ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);
        networkCallback=new android.net.ConnectivityManager.NetworkCallback(){
            @Override public void onAvailable(android.net.Network network){main.post(()->{
                if(!destroyed&&handwriting instanceof AutoHandwriting&&!((AutoHandwriting)handwriting).usesTrajectory()&&!handwriting.isDownloading())prepareInk();
            });}
        };
        networkManager.registerDefaultNetworkCallback(networkCallback);
    }
    private void updateOrientation(){
        int orientation=android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT;
        if(getRequestedOrientation()!=orientation)setRequestedOrientation(orientation);
    }
    @Override public void onConfigurationChanged(android.content.res.Configuration config){super.onConfigurationChanged(config);updateOrientation();immersive();}
    protected RecognitionEngine createRecognitionEngine(){return store.prefs.getBoolean("trajectoryPreferred",true)?new AutoHandwriting(new PaddleHandwriting(this),new Handwriting(this)):new PaddleHandwriting(this);}
    private void immersive(){
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN);
        if(android.os.Build.VERSION.SDK_INT>=28){
            android.view.WindowManager.LayoutParams attributes=getWindow().getAttributes();
            attributes.layoutInDisplayCutoutMode=android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(attributes);
        }
        if(android.os.Build.VERSION.SDK_INT>=30){
            getWindow().setDecorFitsSystemWindows(false);
            android.view.WindowInsetsController controller=getWindow().getInsetsController();
            if(controller!=null){controller.hide(android.view.WindowInsets.Type.systemBars());controller.setSystemBarsBehavior(android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);}
        }
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_STABLE);}
    @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);if(focus)immersive();}
    private void prepareInk(){final boolean[] wasReady={handwriting.isReady()};handwriting.prepare((ready,message)->{
        if(destroyed)return;
        if(paper.screen()==DiaryView.Screen.SETTINGS)showSettings();
        else if(paper.screen()==DiaryView.Screen.DIARY){paper.status(ready?defaultStatus():message);if(ready&&!wasReady[0])paper.resumeWriting();}
        wasReady[0]=ready;
    });}
    private boolean onboarding(){return !store.prefs.getBoolean("onboarded",false);}
    private boolean configured(){return !store.prefs.getString("baseUrl","").isEmpty()&&secrets.exists()&&!store.prefs.getString("model","").isEmpty();}
    private String defaultStatus(){
        if(demo)return "墨迹演示 · 预置文字，双指横滑返回";
        if(!handwriting.isReady())return handwriting.isDownloading()?"正在准备中文笔迹识别，首次需要联网…":"笔迹识别未就绪，轻点此处重试";
        if(onboarding())return "写下回答 · 可写“跳过”或“直接开始”";
        if(!configured())return "在角落画三角形，导入连接配置后开始交谈";
        return "";
    }
    private void resumeDiary(){
        demo=false;recognizing=false;absorbing=false;generation++;paper.replyRotation(store.prefs.getInt("replyDirection:"+currentPage,0));
        if(!editField.isEmpty()){paper.diary("请写下新的"+fieldLabel(editField)+"。\n写‘跳过’保留原值，写‘清除’移除。",true);paper.status("完成后会返回设置");return;}
        if(onboarding()){
            String page=store.onboardingPage();List<DiaryStore.Message> messages=store.messages(page);
            // Resume using the current short prompt, even when an older build saved a long one.
            String text=FirstMeeting.question(store.prefs.getInt("onboardStep",0),false);
            if(messages.isEmpty())store.append(page,"assistant",text,"complete");
            paper.diary(text,true);paper.completeReply(5000);paper.status(defaultStatus());
        }else{
            Pending p=pending.get(currentPage);
            if(p!=null)p.absorbed=true;
            paper.diary(p==null?store.latestReply(currentPage):p.text,false);
            if(p==null)paper.completeReply();
            if(p!=null)paper.status("精灵正在回应…");
            else if(store.failedMessage(currentPage)!=null)paper.status("上一封来信尚未得到回复，轻点这里重试");
            else paper.status(defaultStatus());
        }
    }
    @Override public boolean canWrite(){return !demo&&!recognizing&&!absorbing&&(!editField.isEmpty()||onboarding()||pending.get(currentPage)==null);}
    @Override public float stopSeconds(){return store.prefs.getFloat("stopSeconds",3.5f);}
    @Override public boolean leftHanded(){return store.prefs.getBoolean("leftHanded",false);}
    @Override public float penWidth(){return store.prefs.getFloat("nibWidth",store.prefs.getFloat("penWidth",1.7f)>=2?5.0f:3.4f);}
    @Override public void ink(List<Ink.Stroke> strokes,int version){
        if(!canWrite())return;
        if(!handwriting.isReady()){paper.status(handwriting.isDownloading()?"中文笔迹正在准备。你的字迹会留在这里。":"笔迹识别尚未就绪，轻点此处重试");return;}
        recognizing=true;int ticket=++generation;float aspect=paper.getWidth()/(float)Math.max(1,paper.getHeight());
        int direction=paper.writingRotation();paper.nextReplyRotation(direction);
        store.prefs.edit().putInt("replyDirection:"+currentPage,direction).apply();
        handwriting.recognize(InkDirection.upright(strokes,direction),InkDirection.uprightAspect(aspect,direction),new RecognitionEngine.Listener(){
            @Override public void result(String text){
                if(destroyed||ticket!=generation)return;
                if(paper.screen()!=DiaryView.Screen.DIARY||paper.inkVersion()!=version){recognizing=false;return;}
                recognizing=false;
                if(!editField.isEmpty()){acceptProfileEdit(text);return;}
                if(onboarding()){acceptIntroduction(text);return;}
                long id=store.append(currentPage,"user",text,"pending");send(currentPage,id);
            }
            @Override public void error(String message){
                if(destroyed||ticket!=generation)return;
                recognizing=false;
                if(paper.screen()!=DiaryView.Screen.DIARY||paper.inkVersion()!=version)return;
                absorbing=true;paper.status("");
                paper.absorb(()->{
                    if(destroyed||ticket!=generation||paper.screen()!=DiaryView.Screen.DIARY)return;
                    absorbing=false;
                    paper.setAnswer(SpiritClarifications.next(store.prefs),true);
                    paper.completeReply();paper.status(defaultStatus());
                });
            }
        });
    }
    private static boolean skip(String s){return s.contains("跳过")||s.contains("不想说")||s.contains("保密")||s.contains("不告诉")||s.contains("不说");}
    private void acceptIntroduction(String raw){
        String text=raw.trim(),page=store.onboardingPage();int step=store.prefs.getInt("onboardStep",0);step=Math.min(step,2);
        store.append(page,"user",text,"complete");
        boolean finish=text.contains("直接开始")||text.contains("开始聊天");
        if(!finish&&!skip(text))store.prefs.edit().putString(FIELDS[step],cleanProfile(FIELDS[step],text)).apply();
        int next=finish?3:step+1;store.prefs.edit().putInt("onboardStep",next).apply();
        String response;
        if(next>=3){store.prefs.edit().putBoolean("onboarded",true).apply();response=FirstMeeting.READY;}
        else response=FirstMeeting.question(next,skip(text));
        store.append(page,"assistant",response,"complete");absorbing=true;
        paper.absorb(()->{absorbing=false;paper.setAnswer(response,true);paper.completeReply(5000);paper.status(defaultStatus());});
    }
    private static String cleanProfile(String field,String raw){
        String value=raw.replace('\n',' ').trim();
        if(field.equals("name"))value=value.replaceFirst("^(我叫|叫我|我的名字是|你可以叫我|我名叫)","").trim();
        return value.length()>80?value.substring(0,80):value;
    }
    private void acceptProfileEdit(String raw){
        if(!skip(raw)){
            if(raw.contains("清除"))store.prefs.edit().remove(editField).apply();else store.prefs.edit().putString(editField,cleanProfile(editField,raw)).apply();
        }
        editField="";absorbing=true;paper.absorb(()->{absorbing=false;showSettings();});
    }
    private void send(String page,long userId){
        if(pending.containsKey(page))return;
        if(!quota.reserve(userId)){
            store.state(userId,"failed");absorbing=true;paper.status("");
            String message="今天的一百次回响已用尽。\n明天再续写我们的故事吧。";
            paper.absorb(()->{absorbing=false;paper.setAnswer(message,true);paper.completeReply(5000);paper.status("北京时间零点恢复每日额度");});return;
        }
        store.state(userId,"pending");Pending p=new Pending();p.userId=userId;pending.put(page,p);absorbing=true;
        paper.status(" ");paper.absorb(()->{absorbing=false;p.absorbed=true;if(p.failed)showFailure(page,p);else if(p.done&&!p.text.isEmpty()){paper.setAnswer(p.text,true);if(p.done)paper.completeReply();paper.status(p.done?defaultStatus():" ");}else {paper.setAnswer("",false);paper.status("精灵正在回应…");}});
        if(!configured()){quota.release(userId);store.state(userId,"failed");pending.remove(page);p.failed=true;p.error="尚未接通。请在角落画三角形，导入连接配置，再轻点这里重试。";return;}
        try {
            JSONArray messages=store.requestMessages(page,prompt+"\n\n"+paper.replyBudgetHint());
            // Explicitly fail rather than silently forget earlier turns of this page.
            if(messages.toString().length()>100000)throw new Exception("这页的内容太长，请翻到新页继续。旧页文字仍保存在历史中。");
            p.call=client.chat(store.prefs.getString("baseUrl",""),secrets.read(),store.prefs.getString("model",""),messages,new LinkClient.Reply(){
                @Override public void text(String all){main.post(()->{
                    if(destroyed||pending.get(page)!=p)return;p.text=all;
                    // Hold complete text for stable centered layout; rendering still writes every stroke.
                });}
                @Override public void done(String all){final String reply=ReplyEnding.withQuestion(all);main.post(()->{
                    if(destroyed||pending.get(page)!=p)return;quota.complete(userId);p.text=reply;p.done=true;store.complete(page,userId,reply);pending.remove(page);
                    if(displayingChat(page)&&p.absorbed){paper.setAnswer(reply,true);paper.completeReply();paper.status(defaultStatus());}
                });}
                @Override public void error(String message){main.post(()->{
                    if(destroyed||pending.get(page)!=p)return;quota.release(userId);p.failed=true;p.error=message;store.state(userId,"failed");pending.remove(page);
                    if(displayingChat(page)&&p.absorbed)showFailure(page,p);
                });}
            });
        }catch(Exception e){quota.release(userId);store.state(userId,"failed");pending.remove(page);p.failed=true;p.error=e.getMessage()!=null&&e.getMessage().startsWith("这页")?e.getMessage():"连接配置无法读取，请重新导入。";}
    }
    private boolean displayingChat(String page){return page.equals(currentPage)&&paper.screen()==DiaryView.Screen.DIARY&&editField.isEmpty()&&!onboarding()&&!demo;}
    private void showFailure(String page,Pending p){if(!displayingChat(page))return;paper.setAnswer(store.latestReply(page),false);paper.completeReply();paper.status(p.error);}
    @Override public void symbol(Symbols.Kind kind){generation++;recognizing=false;absorbing=false;
        if(kind==Symbols.Kind.HISTORY)showHistory(true);else if(kind==Symbols.Kind.SETTINGS)showSettings();else if(kind==Symbols.Kind.GUIDE){startupGuide=false;paper.guide();}}
    @Override public void edge(int direction){
        if(paper.screen()==DiaryView.Screen.OPENING)return;
        generation++;recognizing=false;absorbing=false;
        if(paper.screen()==DiaryView.Screen.MODELS){showSettings();paper.flip(direction);return;}
        if(paper.screen()==DiaryView.Screen.GUIDE){if(startupGuide){startupGuide=false;store.prefs.edit().putBoolean("guideSeen",true).putInt("guideVersion",3).apply();}resumeDiary();paper.flip(direction);return;}
        if(paper.screen()==DiaryView.Screen.SETTINGS){resumeDiary();paper.flip(direction);return;}
        if(!editField.isEmpty()){editField="";showSettings();paper.flip(direction);return;}
        if(demo){demo=false;resumeDiary();paper.flip(direction);return;}
        if(paper.screen()==DiaryView.Screen.HISTORY&&direction>0){
            if(historyIndex+1<historyPages.size()){historyIndex++;showHistory(false);paper.flip(direction);}
            return;
        }
        if(onboarding()){
            if(paper.screen()==DiaryView.Screen.HISTORY){resumeDiary();paper.flip(direction);}
            else paper.status("先写下回答，或写“直接开始”进入日记");
            return;
        }
        if(direction>0){showHistory(true);paper.flip(direction);return;}
        // A leftward turn always opens an independent conversation, including from history.
        currentPage=store.newPage("chat");paper.replyRotation(0);paper.diary("",false);paper.status(defaultStatus());paper.flip(direction);
    }
    private void showHistory(boolean reset){
        if(reset){historyPages=store.pages();historyIndex=0;}historyIndex=Math.max(0,Math.min(historyPages.size()-1,historyIndex));
        if(historyPages.isEmpty()){paper.history("往页","这里还没有留下谈话。","点右上角 × 返回");return;}
        DiaryStore.Page page=historyPages.get(historyIndex);StringBuilder text=new StringBuilder();
        for(DiaryStore.Message m:store.messages(page.id))text.append(m.role.equals("user")?"你：":"精灵：").append(m.text).append(m.state.equals("failed")?"\n〔尚未得到回复〕":m.state.equals("pending")?"\n〔正在等待回复〕":"").append("\n\n");
        String date=new SimpleDateFormat("yyyy.MM.dd  HH:mm",Locale.CHINA).format(new Date(page.created));
        paper.history(page.kind.equals("onboarding")?"初次相识":"往页",text.toString(),date+"  ·  "+(historyIndex+1)+" / "+historyPages.size());
    }
    private void showSettings(){
        List<DiaryView.Row> rows=new ArrayList<>();
        rows.add(new DiaryView.Row("","每日回响","今日剩余 "+quota.remaining()+" / 100 次 · 北京时间零点恢复"));
        rows.add(new DiaryView.Row("import","导入连接配置","选择包含 baseUrl 和 apiKey 的 JSON 文件；无需键盘"));
        rows.add(new DiaryView.Row("paste","从剪贴板导入","粘贴包含 HTTPS 地址的配置 JSON"));
        rows.add(new DiaryView.Row("models","选择模型",store.prefs.getString("model","").isEmpty()?"尚未选择 · 导入凭据后轻点获取列表":store.prefs.getString("model","")));
        rows.add(new DiaryView.Row("","连接",secrets.exists()?"凭据已加密保存 · "+store.prefs.getString("baseUrl",""):"尚未导入凭据"));
        boolean enhanced=store.prefs.getBoolean("trajectoryPreferred",true);
        rows.add(new DiaryView.Row("recognition","识别方式",enhanced?"轨迹优先 · 准备期间照常使用内置识别；轻点固定为内置":"内置 PP-OCRv5 · 免下载；轻点启用轨迹优先（首次下载约20MB）"));
        if(enhanced){
            boolean trajectoryReady=handwriting instanceof AutoHandwriting&&((AutoHandwriting)handwriting).usesTrajectory();
            rows.add(new DiaryView.Row("download","中文轨迹模型",trajectoryReady?"已就绪 · 下轮识别自动使用，可离线":handwriting.isDownloading()?"后台准备中 · 你仍可继续写字":"准备未完成 · 轻点重试；内置识别仍可用"));
        }
        rows.add(new DiaryView.Row("demo","体验墨迹显影","预置文字演示，无需连接；双指横滑结束"));
        rows.add(new DiaryView.Row("delay","停笔等待",String.format(Locale.CHINA,"%.1f 秒 · 轻点切换",stopSeconds())));
        rows.add(new DiaryView.Row("pen","笔尖粗细",penWidth()<4?"钢笔 · 浓墨笔锋；轻点换毛笔":"毛笔 · 丰润笔锋；轻点换钢笔"));
        rows.add(new DiaryView.Row("hand","符号位置",leftHanded()?"左下角 · 轻点换到右侧":"右下角 · 轻点换到左侧"));
        for(String field:FIELDS)rows.add(new DiaryView.Row("profile:"+field,fieldLabel(field),store.prefs.getString(field,"").isEmpty()?"未设置 · 轻点后手写修改":store.prefs.getString(field,"")+" · 轻点修改"));
        rows.add(new DiaryView.Row("guide","再读一次指引","书写、翻页与符号的使用方法"));
        rows.add(new DiaryView.Row("clearKey","移除连接凭据","只清除本机连接凭据，保留日记内容"));
        paper.rows(DiaryView.Screen.SETTINGS,"书中的约定",rows,lastNotice.isEmpty()?"轻点文字调整，无需键盘。":lastNotice);lastNotice="";
    }
    @Override public void action(String id){
        if(id.equals("opened")){startupGuide=true;paper.guide();return;}
        if(id.equals("close")){resumeDiary();return;}
        if(id.equals("status")){
            if(!handwriting.isReady()){prepareInk();return;}
            DiaryStore.Message failed=store.failedMessage(currentPage);
            if(failed!=null&&!onboarding()&&!demo){if(!configured()){showSettings();return;}send(currentPage,failed.id);return;}
            if(!configured()&&!onboarding()){showSettings();return;}
            paper.resumeWriting();return;
        }
        if(id.equals("import")){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("*/*");startActivityForResult(i,101);return;}
        if(id.equals("paste")){ClipboardManager cm=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);ClipData data=cm.getPrimaryClip();if(data==null||data.getItemCount()==0){lastNotice="剪贴板为空";showSettings();return;}importConfig(data.getItemAt(0).coerceToText(this).toString());return;}
        if(id.equals("models")){loadModels();return;}
        if(id.startsWith("model:")){store.prefs.edit().putString("model",id.substring(6)).apply();lastNotice="模型已选择";showSettings();return;}
        if(id.equals("recognition")){
            generation++;recognizing=false;handwriting.close();
            store.prefs.edit().putBoolean("trajectoryPreferred",!store.prefs.getBoolean("trajectoryPreferred",true)).apply();
            handwriting=createRecognitionEngine();prepareInk();showSettings();return;
        }
        if(id.equals("download")){prepareInk();showSettings();return;}
        if(id.equals("demo")){demo=true;paper.demo();return;}
        if(id.equals("delay")){float value=stopSeconds();store.prefs.edit().putFloat("stopSeconds",value<4?5:value<6?7:3.5f).apply();showSettings();return;}
        if(id.equals("pen")){store.prefs.edit().putFloat("nibWidth",penWidth()<4?5.0f:3.4f).apply();showSettings();return;}
        if(id.equals("hand")){store.prefs.edit().putBoolean("leftHanded",!leftHanded()).apply();showSettings();return;}
        if(id.startsWith("profile:")){editField=id.substring(8);resumeDiary();return;}
        if(id.equals("guide")){startupGuide=false;paper.guide();return;}
        if(id.equals("clearKey")){secrets.clear();store.prefs.edit().remove("baseUrl").remove("model").apply();lastNotice="连接凭据已移除";showSettings();}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);
        if(request==101&&result==RESULT_OK&&data!=null&&data.getData()!=null){try{importConfig(LinkClient.readBounded(getContentResolver().openInputStream(data.getData()),65536));}catch(Exception e){lastNotice="无法读取配置文件，请检查文件格式和大小";showSettings();}}}
    private void importConfig(String raw){
        try{
            if(raw.length()>65536)throw new Exception();JSONObject config=new JSONObject(raw.trim());
            String key=config.optString("apiKey",config.optString("api_key","")).trim();
            if(key.length()<8||key.length()>8192||key.contains("\n")||key.contains("\r"))throw new Exception();
            String base=LinkClient.validateBase(config.optString("baseUrl",config.optString("base_url","")));
            String model=config.optString("model","").trim();if(model.length()>200||model.contains("\n"))throw new Exception();
            secrets.save(key);store.prefs.edit().putString("baseUrl",base).putString("model",model).apply();
            lastNotice="连接配置已保存";showSettings();if(model.isEmpty())loadModels();
        }catch(Exception e){lastNotice="导入失败：需要 HTTPS baseUrl 和 apiKey，model 可选";showSettings();}
    }
    private void loadModels(){
        if(!secrets.exists()){lastNotice="请先导入连接凭据";showSettings();return;}
        try{
            paper.rows(DiaryView.Screen.MODELS,"可用的声音",new ArrayList<>(),"正在取得模型列表…");
            client.models(store.prefs.getString("baseUrl",""),secrets.read(),new LinkClient.Models(){
                @Override public void done(List<String> models){main.post(()->{if(destroyed||paper.screen()!=DiaryView.Screen.MODELS)return;modelNames=models;List<DiaryView.Row> rows=new ArrayList<>();for(String m:models)rows.add(new DiaryView.Row("model:"+m,m,"轻点选择 · 以账户实际调用权限为准"));if(rows.isEmpty())rows.add(new DiaryView.Row("","没有返回模型","可以在配置文件中填写 model 后导入"));paper.rows(DiaryView.Screen.MODELS,"可用的声音",rows,"模型名称由连接服务提供。上下滑动阅读。");});}
                @Override public void error(String message){main.post(()->{if(!destroyed&&paper.screen()==DiaryView.Screen.MODELS){lastNotice=message;showSettings();}});}
            });
        }catch(Exception e){lastNotice="无法读取连接凭据，请重新导入";showSettings();}
    }
    @Override public void onBackPressed(){
        if(paper.screen()==DiaryView.Screen.OPENING){moveTaskToBack(true);return;}
        if(paper.screen()==DiaryView.Screen.HISTORY){resumeDiary();return;}
        if(paper.screen()!=DiaryView.Screen.DIARY||!editField.isEmpty()||demo){edge(1);return;}
        // Android back exits the diary; it must never create a fresh conversation.
        moveTaskToBack(true);
    }
    @Override protected void onPause(){super.onPause();if(deviceDirection!=null)deviceDirection.stop();paper.stopTimers();paper.pauseAudio();}
    @Override protected void onResume(){super.onResume();updateOrientation();immersive();if(deviceDirection!=null)deviceDirection.start();if(paper!=null){paper.resumeWriting();paper.resumeAudio();}}
    @Override protected void onDestroy(){destroyed=true;if(deviceDirection!=null)deviceDirection.stop();if(networkManager!=null&&networkCallback!=null)networkManager.unregisterNetworkCallback(networkCallback);main.removeCallbacksAndMessages(null);for(Pending p:pending.values()){if(p.call!=null)p.call.cancel();quota.release(p.userId);}client.close();handwriting.close();paper.dispose();store.close();if(quota!=null)quota.close();super.onDestroy();}
}
