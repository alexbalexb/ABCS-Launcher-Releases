"""Compile against the client ABI. Package only our classes in classes5.dex."""
import subprocess
from tempfile import TemporaryDirectory
from pathlib import Path

def compile_client(root,output,sdk,android):
    api={
        'com.iiordanov.bVNC.Utils':'class Utils { public static native void exportSettingsToXml(java.io.OutputStream o,net.sqlcipher.database.SQLiteDatabase db); }',
        'com.undatech.opaque.ConnectionGridActivity':'class ConnectionGridActivity extends android.app.Activity { public native void abcsLoadProfiles(); }',
        'com.iiordanov.bVNC.Database':'class Database { public native net.sqlcipher.database.SQLiteDatabase getWritableDatabase(); public static native void setPassword(String key); public native void close(); }',
        'net.sqlcipher.Cursor':'interface Cursor extends android.database.Cursor {}',
        'net.sqlcipher.DatabaseErrorHandler':'interface DatabaseErrorHandler { void onCorruption(net.sqlcipher.database.SQLiteDatabase database); }',
        'net.sqlcipher.database.SQLiteDatabaseHook':'interface SQLiteDatabaseHook {}',
        'net.sqlcipher.database.SQLiteDatabase':'''class SQLiteDatabase {
            public interface CursorFactory {}
            public native void beginTransaction();
            public native void setTransactionSuccessful();
            public native void endTransaction();
            public native long replaceOrThrow(String table,String column,android.content.ContentValues values);
            public static native SQLiteDatabase openDatabase(String f,String k,CursorFactory factory,int flags,
                SQLiteDatabaseHook hook,net.sqlcipher.DatabaseErrorHandler errors);
            public native void close();
            public native net.sqlcipher.Cursor rawQuery(String sql,String[] args);
            public native void execSQL(String sql,Object[] args);
            public native void rawExecSQL(String sql);
            public native int getVersion();
        }'''
    }
    with TemporaryDirectory() as temp:
        files=[]
        for name,body in api.items():
            pkg,_,cls=name.rpartition('.')
            path=Path(temp)/(cls+'.java')
            path.write_text('package '+pkg+'; public '+body,encoding='utf-8')
            files.append(path)
        subprocess.run(['javac','-g:lines,source','-source','8','-target','8','-encoding','UTF-8','-classpath',android,
                        '-d',temp,*files,root/'HuInsets.java',root/'ProfileStore.java',root/'ProfileLock.java',root/'ProfileRestore.java',
                        root/'PhysicalSearchKeyboard.java',root/'FrameRefresh.java'],check=True)
        subprocess.run([sdk/'build-tools/32.0.0/d8.bat','--lib',android,'--classpath',temp,
                        '--min-api','21','--output',output,*sorted((Path(temp)/'abcs/tugella').glob('*.class'))],check=True)
