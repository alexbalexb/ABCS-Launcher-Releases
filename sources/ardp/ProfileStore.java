package abcs.tugella;

import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.system.Os;
import com.iiordanov.bVNC.Database;
import net.sqlcipher.database.SQLiteDatabase;
import java.io.*;
import java.util.*;

/** Migrate the actual profile store, never an export on shared storage. */
final class ProfileStore {
    private static final String ENABLED="masterPasswordEnabled", PENDING="abcsPinMigration";
    private final SharedPreferences settings;
    private final File file,stage;
    ProfileStore(Context c){
        settings=c.getSharedPreferences("generalSettings",Context.MODE_PRIVATE);
        file=c.getDatabasePath("VncDatabase");
        stage=new File(file.getParentFile(),"abcs-profile-migration");
    }
    boolean enabled(){return settings.getBoolean(ENABLED,false);}
    private static boolean plain(File file)throws IOException{
        byte[] header=new byte[16];
        try(DataInputStream in=new DataInputStream(new FileInputStream(file))){in.readFully(header);}
        return Arrays.equals(header,"SQLite format 3\0".getBytes("US-ASCII"));
    }
    private void clearStage()throws IOException{
        for(String suffix:new String[]{"","-journal","-wal","-shm"}){
            File f=new File(stage.getPath()+suffix);
            if(f.exists()&&!f.delete())throw new IOException();
        }
    }
    // If power failed between atomic rename and flag commit, the installed
    // file is authoritative. Never open or recreate it using an assumed key.
    synchronized void recover()throws Exception{
        if(settings.contains(PENDING)){
            clearStage();
            boolean encrypted=!plain(file);
            if(!settings.edit().putBoolean(ENABLED,encrypted).remove(PENDING).commit())throw new IOException();
        }
        if(enabled()&&!file.isFile())throw new IOException();
    }
    private static SQLiteDatabase open(File f,String key,int flags){
        // The default corruption handler must never remove a profile database.
        return SQLiteDatabase.openDatabase(f.getPath(),key,null,flags,null,db->{throw new IllegalStateException();});
    }
    private static String scalar(SQLiteDatabase db,String sql){
        try(Cursor row=db.rawQuery(sql,(String[])null)){
            if(!row.moveToFirst())throw new IllegalStateException();
            return row.getString(0);
        }
    }
    private static Map<String,String> counts(SQLiteDatabase db){
        Map<String,String> result=new TreeMap<>();
        try(Cursor rows=db.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%'",(String[])null)){
            while(rows.moveToNext()){
                String name=rows.getString(0);
                result.put(name,scalar(db,"SELECT count(*) FROM \""+name.replace("\"","\"\"")+"\""));
            }
        }
        if(!result.containsKey("CONNECTION_BEAN"))throw new IllegalStateException();
        return result;
    }
    boolean verify(String key){
        if(key.isEmpty()||!file.isFile())return false;
        try{
            SQLiteDatabase db=open(file,key,1);
            try{return "1".equals(scalar(db,"SELECT count(*) FROM sqlite_master WHERE name='CONNECTION_BEAN'"));}
            finally{db.close();}
        }catch(RuntimeException wrong){return false;}
    }
    synchronized void convert(String oldKey,String next)throws Exception{
        if(!file.isFile() || enabled()!=!oldKey.isEmpty() || oldKey.isEmpty()==next.isEmpty())throw new IOException();
        clearStage();
        if(!settings.edit().putBoolean(PENDING,true).commit())throw new IOException();
        try{
            SQLiteDatabase source=open(file,oldKey,0);
            int version;
            Map<String,String> before;
            try{
                if(!"delete".equalsIgnoreCase(scalar(source,"PRAGMA journal_mode=DELETE")))throw new IOException();
                version=source.getVersion();
                before=counts(source);
                // Source deliberately lacks OPEN_CREATE. Its ATTACH inherits
                // the same flags, so exclusively create the destination first.
                if(!stage.createNewFile())throw new IOException();
                source.execSQL("ATTACH DATABASE ? AS migrated KEY ?",new Object[]{stage.getPath(),next});
                source.rawExecSQL("SELECT sqlcipher_export('migrated')");
                source.rawExecSQL("PRAGMA migrated.user_version="+version);
                source.rawExecSQL("DETACH DATABASE migrated");
            }finally{source.close();}
            if(plain(stage)!=next.isEmpty())throw new IOException();
            SQLiteDatabase check=open(stage,next,1);
            try{
                if(check.getVersion()!=version || !"ok".equals(scalar(check,"PRAGMA integrity_check"))
                        || !before.equals(counts(check)))throw new IOException();
            }finally{check.close();}
            for(String suffix:new String[]{"-wal","-shm","-journal"})
                if(new File(file.getPath()+suffix).exists()||new File(stage.getPath()+suffix).exists())throw new IOException();
            try(RandomAccessFile out=new RandomAccessFile(stage,"rw")){out.getFD().sync();}
            Os.rename(stage.getPath(),file.getPath());
            Database.setPassword(next);
        }finally{recover();}
    }
}
