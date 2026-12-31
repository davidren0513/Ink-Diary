package com.inkbound.diary;

import org.json.JSONArray;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * OpenAI 兼容协议的 HTTPS 客户端；连接超时 20 秒，读取超时 60 秒。
 * 支持 SSE 与非流式 JSON；本类回调发生在后台线程，调用方负责线程切换。
 * 网络流式接收与纸面逐笔动画独立：产品流程先接收完整回复，再分页播放。
 * 禁止在调试日志中输出 Authorization、私人配置或完整用户对话。
 */
public final class LinkClient {
    public interface Reply { void text(String all); void done(String all); void error(String message); }
    public interface Models { void done(List<String> models); void error(String message); }
    public static final class Call {
        volatile boolean cancelled;
        volatile HttpURLConnection connection;
        public void cancel(){cancelled=true;HttpURLConnection c=connection;if(c!=null)c.disconnect();}
    }
    private final ExecutorService executor=Executors.newCachedThreadPool();
    public static String validateBase(String raw) throws Exception {
        String base=raw.trim().replaceAll("/+$","");URL u=new URL(base);
        if(!u.getProtocol().equals("https")||u.getHost().isEmpty()||u.getUserInfo()!=null||u.getQuery()!=null||u.getRef()!=null)throw new Exception("接口地址须为 HTTPS，且不含账号、查询参数或片段");
        return base;
    }
    private static HttpURLConnection open(String base,String path,String key) throws Exception {
        HttpURLConnection c=(HttpURLConnection)new URL(validateBase(base)+path).openConnection();
        c.setInstanceFollowRedirects(false);c.setConnectTimeout(20000);c.setReadTimeout(60000);
        c.setRequestProperty("Authorization","Bearer "+key);c.setRequestProperty("Content-Type","application/json; charset=utf-8");return c;
    }
    private static String statusMessage(int code) {
        if(code==401||code==403)return "传信契约暂时失效，或没有接通这道声音的权限。请联系这本书的配置者。";
        if(code==406)return "连接账户的可用额度不足，请补充后重试。";
        if(code==429)return "来信太密了，请稍候再试。";
        if(code==400||code==404)return "这封信未能送达。请稍后重试；若仍失败，请联系这本书的配置者检查连接。";
        return "连接暂时没有回应（"+code+"），请稍后重试。";
    }
    public Call chat(String base,String key,String model,JSONArray messages,Reply callback) {
        Call call=new Call();executor.submit(()->{
            HttpURLConnection c=null;
            try {
                c=open(base,"/chat/completions",key);call.connection=c;if(call.cancelled)return;
                c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Accept","text/event-stream");
                JSONObject body=new JSONObject().put("model",model).put("messages",messages).put("stream",true);
                byte[] bytes=body.toString().getBytes(StandardCharsets.UTF_8);c.setFixedLengthStreamingMode(bytes.length);
                try(java.io.OutputStream out=c.getOutputStream()){out.write(bytes);}
                int code=c.getResponseCode();if(code<200||code>=300)throw new IOException(statusMessage(code));
                String contentType=c.getContentType();
                if(contentType!=null&&contentType.contains("application/json")) {
                    JSONObject json=new JSONObject(readBounded(c.getInputStream(),262144));
                    String text=json.getJSONArray("choices").getJSONObject(0).getJSONObject("message").optString("content","");
                    if(text.trim().isEmpty())throw new IOException("这次没有收到文字回复，请重试。");
                    if(!call.cancelled)callback.done(text);return;
                }
                String text=parseStream(new BufferedReader(new InputStreamReader(c.getInputStream(),StandardCharsets.UTF_8)),all->{if(!call.cancelled)callback.text(all);});
                if(!call.cancelled)callback.done(text);
            }catch(Exception e){if(!call.cancelled)callback.error(e instanceof java.net.SocketTimeoutException?"连接等待超时，你写下的话仍在。请轻点提示重试。":e instanceof IOException&&e.getMessage()!=null&&e.getMessage().matches(".*[\\u4e00-\\u9fa5].*")?e.getMessage():"连接暂时中断，你写下的话仍在。请检查网络后重试。");}
            finally {if(c!=null)c.disconnect();}
        });return call;
    }
    public interface TextConsumer {void accept(String text);}
    static String parseStream(BufferedReader reader,TextConsumer consumer) throws Exception {
        StringBuilder answer=new StringBuilder(),data=new StringBuilder();String line;boolean finished=false;
        while((line=reader.readLine())!=null) {
            if(line.isEmpty()) {
                if(data.length()>0){if(consume(data.toString(),answer,consumer)){finished=true;break;}data.setLength(0);}
            }else if(line.startsWith("data:")) {
                if(data.length()>0)data.append('\n');data.append(line.substring(5).trim());
                if(data.length()>262144)throw new IOException("回复片段过长，请重试。");
            }
        }
        if(!finished&&data.length()>0)finished=consume(data.toString(),answer,consumer);
        if(!finished)throw new IOException("回复传输中断，请重试。这次未完整的回复不会写入历史。");
        if(answer.toString().trim().isEmpty())throw new IOException("这次没有收到文字回复，请重试。");
        return answer.toString();
    }
    private static boolean consume(String data,StringBuilder answer,TextConsumer consumer) throws Exception {
        if(data.equals("[DONE]"))return true;
        JSONObject json=new JSONObject(data);if(json.has("error"))throw new IOException("回复传输中断，请稍后重试。");
        JSONArray choices=json.optJSONArray("choices");if(choices==null||choices.length()==0)return false;
        JSONObject choice=choices.getJSONObject(0),delta=choice.optJSONObject("delta");
        if(delta!=null&&!delta.isNull("content")){answer.append(delta.optString("content",""));if(answer.length()>24000)throw new IOException("这封回复太长了，请换一个更简短的问题。");consumer.accept(answer.toString());}
        if("length".equals(choice.optString("finish_reason")))throw new IOException("回复达到模型长度限制，请缩短问题后重试。");
        return false;
    }
    public void models(String base,String key,Models callback) {
        executor.submit(()->{HttpURLConnection c=null;try {
            c=open(base,"/models",key);int code=c.getResponseCode();if(code<200||code>=300)throw new IOException(statusMessage(code));
            JSONArray data=new JSONObject(readBounded(c.getInputStream(),2097152)).getJSONArray("data");List<String> names=new ArrayList<>();
            for(int i=0;i<data.length();i++){String id=data.getJSONObject(i).optString("id","");if(!id.isEmpty())names.add(id);}callback.done(names);
        }catch(Exception e){callback.error("未能取得模型列表。可在配置文件中填写 model 后重新导入。");}finally{if(c!=null)c.disconnect();}});
    }
    static String readBounded(InputStream input,int max) throws IOException {
        try(InputStream in=input;java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream()){byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1){if(out.size()+n>max)throw new IOException("配置或响应过大");out.write(b,0,n);}return out.toString("UTF-8");}
    }
    public void close(){executor.shutdownNow();}
}
