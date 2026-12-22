package ru.doska;
import android.content.*;
import android.database.*;
import android.database.sqlite.*;
import java.util.*;
import java.time.*;
import java.io.*;

final class Journal extends SQLiteOpenHelper {
    private final Context app;
    Journal(Context c){super(c,"journal.db",null,1);app=c;}
    public void onCreate(SQLiteDatabase db){
        db.execSQL("CREATE TABLE task(id INTEGER PRIMARY KEY,subject TEXT NOT NULL,due TEXT NOT NULL,body TEXT NOT NULL,photo TEXT,done INTEGER DEFAULT 0)");
        db.execSQL("CREATE INDEX deadlines ON task(due,subject)");
    }
    public void onUpgrade(SQLiteDatabase d,int oldVersion,int newVersion){throw new IllegalStateException();}
    static class Task {
        long id;
        String subject="Другое",body="",photo,reason="";
        LocalDateTime stamp;
        boolean done,automaticDate,manualDate,manualSubject;
        LocalDate due=LocalDate.now().plusDays(1);
    }
    List<Task> list(){
        ArrayList<Task> items=new ArrayList<>();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT id,subject,due,body,photo,done FROM task ORDER BY due,done,subject,id",null)){
            while(c.moveToNext()){
                Task t=new Task();
                t.id=c.getLong(0);t.subject=c.getString(1);t.due=LocalDate.parse(c.getString(2));
                t.body=c.getString(3);t.photo=c.getString(4);t.done=c.getInt(5)!=0;
                items.add(t);
            }
        }
        return items;
    }
    boolean duplicate(Task t){
        if(t.id!=0||t.body.isEmpty()||t.body.equals("Задание на фото"))return false;
        String key=Parser.duplicateKey(t.body);
        try(Cursor c=getReadableDatabase().rawQuery("SELECT body FROM task WHERE due=? AND subject=?",
                new String[]{t.due.toString(),t.subject})){
            while(c.moveToNext())if(key.equals(Parser.duplicateKey(c.getString(0))))return true;
        }
        return false;
    }
    void save(Task t){
        ContentValues v=new ContentValues();
        v.put("subject",t.subject);v.put("body",t.body);v.put("due",t.due.toString());
        v.put("done",t.done);v.put("photo",t.photo);
        SQLiteDatabase db=getWritableDatabase();
        if(t.id==0)t.id=db.insertOrThrow("task",null,v);
        else db.update("task",v,"id=?",new String[]{""+t.id});
    }
    void remove(Task t){
        if(t.id!=0)getWritableDatabase().delete("task","id=?",new String[]{""+t.id});
        cleanup(t.photo);
    }
    void cleanup(String photo){
        if(photo==null)return;
        if(DatabaseUtils.queryNumEntries(getReadableDatabase(),"task","photo=?",new String[]{photo})==0)
            new File(app.getFilesDir(),photo).delete();
    }
}
