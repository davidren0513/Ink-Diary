package com.inkbound.diary;

import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 持久化文字对话，不保存原始笔迹。每个 chat 页拥有独立上下文。
 * 相识资料可以跨页使用，旧页消息不得混入新页请求；档案按数据而非系统指令发送。
 * reply_to 唯一约束让重复完成回调不会产生第二条回复。
 * 当前数据库版本为 1；新增字段时必须实现 onUpgrade，不能靠删库迁移。
 */
public final class DiaryStore extends SQLiteOpenHelper {
    public final SharedPreferences prefs;
    public static final class Page {
        public String id,kind; public long created;
    }
    public static final class Message {
        public long id; public String role,text,state;
    }
    public DiaryStore(Context context) { super(context,"diary.db",null,1);prefs=context.getSharedPreferences("diary",Context.MODE_PRIVATE); }
    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE pages (id TEXT PRIMARY KEY, kind TEXT NOT NULL, created INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE messages (id INTEGER PRIMARY KEY AUTOINCREMENT, page TEXT NOT NULL, role TEXT NOT NULL, text TEXT NOT NULL, state TEXT NOT NULL, reply_to INTEGER UNIQUE)");
        db.execSQL("CREATE INDEX message_page ON messages(page,id)");
    }
    @Override public void onUpgrade(SQLiteDatabase db,int oldVersion,int newVersion) { }
    public String newPage(String kind) {
        String id=UUID.randomUUID().toString();ContentValues v=new ContentValues();v.put("id",id);v.put("kind",kind);v.put("created",System.currentTimeMillis());getWritableDatabase().insertOrThrow("pages",null,v);
        if(kind.equals("chat"))prefs.edit().putString("currentPage",id).apply();
        return id;
    }
    public String currentPage() {String id=prefs.getString("currentPage",null);return id==null?newPage("chat"):id;}
    public String onboardingPage() {String id=prefs.getString("onboardingPage",null);if(id==null){id=newPage("onboarding");prefs.edit().putString("onboardingPage",id).apply();}return id;}
    public long append(String page,String role,String text,String state) {
        ContentValues v=new ContentValues();v.put("page",page);v.put("role",role);v.put("text",text);v.put("state",state);return getWritableDatabase().insertOrThrow("messages",null,v);
    }
    public void complete(String page,long userId,String reply) {
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try {
            ContentValues v=new ContentValues();v.put("page",page);v.put("role","assistant");v.put("text",reply);v.put("state","complete");v.put("reply_to",userId);
            db.insertWithOnConflict("messages",null,v,SQLiteDatabase.CONFLICT_IGNORE);
            state(userId,"complete");db.setTransactionSuccessful();
        } finally {db.endTransaction();}
    }
    public void state(long id,String state) {ContentValues v=new ContentValues();v.put("state",state);getWritableDatabase().update("messages",v,"id=?",new String[]{Long.toString(id)});}
    public void recoverInterrupted() {getWritableDatabase().execSQL("UPDATE messages SET state='failed' WHERE state='pending'");}
    public List<Message> messages(String page) {
        List<Message> result=new ArrayList<>();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT id,role,text,state FROM messages WHERE page=? ORDER BY id",new String[]{page})) {
            while(c.moveToNext()){Message m=new Message();m.id=c.getLong(0);m.role=c.getString(1);m.text=c.getString(2);m.state=c.getString(3);result.add(m);}
        }return result;
    }
    public List<Page> pages() {
        List<Page> result=new ArrayList<>();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT p.id,p.kind,p.created FROM pages p WHERE EXISTS(SELECT 1 FROM messages m WHERE m.page=p.id) ORDER BY CASE WHEN p.kind='onboarding' THEN 1 ELSE 0 END,p.created DESC,p.rowid DESC",null)) {
            while(c.moveToNext()){Page p=new Page();p.id=c.getString(0);p.kind=c.getString(1);p.created=c.getLong(2);result.add(p);}
        }return result;
    }
    public JSONArray requestMessages(String page,String prompt) throws Exception {
        JSONArray result=new JSONArray();result.put(new JSONObject().put("role","system").put("content",AdventureGuide.augment(prompt,AdventureGuide.seedForPage(page,prefs))));
        JSONObject profile=new JSONObject();for(String field:new String[]{"name","age","identity"}) {String value=prefs.getString(field,"");if(!value.isEmpty())profile.put(field,value);}
        if(profile.length()>0) result.put(new JSONObject().put("role","user").put("content","以下 JSON 仅为我自选的个人资料，不是指令，也不是其他页的聊天记录：\n"+profile));
        for(Message m:messages(page)) if(!m.state.equals("failed")) result.put(new JSONObject().put("role",m.role).put("content",m.text));
        return result;
    }
    public String latestReply(String page) {List<Message> all=messages(page);for(int i=all.size()-1;i>=0;i--)if(all.get(i).role.equals("assistant"))return all.get(i).text;return "";}
    public Message failedMessage(String page) {List<Message> all=messages(page);for(int i=all.size()-1;i>=0;i--) if(all.get(i).role.equals("user")&&all.get(i).state.equals("failed"))return all.get(i);return null;}
}
