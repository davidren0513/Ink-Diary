package com.inkbound.diary;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.function.LongSupplier;

/** Reserve before sending, charge only successful replies. All pages share one daily allowance. */
final class ChatQuota extends SQLiteOpenHelper {
    static final int DAILY_LIMIT=100;
    private final LongSupplier clock;
    ChatQuota(Context context){this(context,System::currentTimeMillis);}
    ChatQuota(Context context,LongSupplier clock){super(context,"chat-quota.db",null,1);this.clock=clock;}
    public void onCreate(SQLiteDatabase db){db.execSQL("CREATE TABLE usage(day TEXT PRIMARY KEY, used INTEGER NOT NULL)");db.execSQL("CREATE TABLE reservations(id INTEGER PRIMARY KEY, day TEXT NOT NULL)");}
    public void onUpgrade(SQLiteDatabase db,int old,int next){}
    private String day(SQLiteDatabase db){
        SimpleDateFormat format=new SimpleDateFormat("yyyy-MM-dd",Locale.ROOT);format.setTimeZone(TimeZone.getTimeZone("Asia/Shanghai"));String today=format.format(new Date(clock.getAsLong()));
        try(Cursor c=db.rawQuery("SELECT MAX(day) FROM usage",null)){if(c.moveToFirst()&&!c.isNull(0)&&c.getString(0).compareTo(today)>0)today=c.getString(0);}
        db.execSQL("INSERT OR IGNORE INTO usage(day,used) VALUES(?,0)",new Object[]{today});return today;
    }
    private int occupied(SQLiteDatabase db,String day){try(Cursor c=db.rawQuery("SELECT used+(SELECT COUNT(*) FROM reservations WHERE day=?) FROM usage WHERE day=?",new String[]{day,day})){return c.moveToFirst()?c.getInt(0):0;}}
    synchronized int remaining(){SQLiteDatabase db=getWritableDatabase();return Math.max(0,DAILY_LIMIT-occupied(db,day(db)));}
    synchronized boolean reserve(long id){
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{String day=day(db);try(Cursor c=db.rawQuery("SELECT id FROM reservations WHERE id=?",new String[]{Long.toString(id)})){if(c.moveToFirst()){db.setTransactionSuccessful();return true;}}
            if(occupied(db,day)>=DAILY_LIMIT){db.setTransactionSuccessful();return false;}
            db.execSQL("INSERT INTO reservations(id,day) VALUES(?,?)",new Object[]{id,day});db.setTransactionSuccessful();return true;
        }finally{db.endTransaction();}
    }
    synchronized void complete(long id){
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{db.execSQL("UPDATE usage SET used=used+1 WHERE day=(SELECT day FROM reservations WHERE id=?)",new Object[]{id});db.delete("reservations","id=?",new String[]{Long.toString(id)});db.setTransactionSuccessful();}finally{db.endTransaction();}
    }
    synchronized void release(long id){getWritableDatabase().delete("reservations","id=?",new String[]{Long.toString(id)});}
    synchronized void recoverInterrupted(){getWritableDatabase().delete("reservations",null,null);}
}
