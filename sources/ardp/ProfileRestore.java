package abcs.tugella;

import android.content.*;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.util.Xml;
import com.iiordanov.bVNC.Database;
import com.undatech.opaque.ConnectionGridActivity;
import net.sqlcipher.database.SQLiteDatabase;
import java.io.*;
import java.util.*;
import org.xmlpull.v1.XmlPullParser;

final class ProfileRestore {
    static final String SETUP="abcs.tugella.setup",ACTION=SETUP+".RESTORE_ARDP";
    static final String AUTH=SETUP+".profiles";
    private static final String SIGNER="c8a2e9bccf597c2fb6dc66bee293fc13f2fc47ec77bc6b2b0d52c11f51192ab8";
    private static final Set<String> TABLES=new HashSet<>(Arrays.asList(
        "CONNECTION_BEAN","META_LIST","META_KEY","MOST_RECENT","SENT_TEXT"));

    static boolean authorized(ConnectionGridActivity a){
        try{
            if(android.os.Build.VERSION.SDK_INT<28||!SETUP.equals(a.getCallingPackage()))return false;
            Uri u=a.getIntent().getData();
            PackageManager pm=a.getPackageManager();
            byte[] signer=new byte[32];
            for(int i=0;i<32;i++)signer[i]=(byte)Integer.parseInt(SIGNER.substring(i*2,i*2+2),16);
            return u!=null&&"content".equals(u.getScheme())&&AUTH.equals(u.getAuthority())
                &&u.getPath().matches("/[a-f0-9-]{36}")&&SETUP.equals(pm.resolveContentProvider(AUTH,0).packageName)
                &&pm.hasSigningCertificate(SETUP,signer,PackageManager.CERT_INPUT_SHA256);
        }catch(RuntimeException invalid){return false;}
    }
    static int apply(ConnectionGridActivity a,Database helper)throws Exception {
        if(!authorized(a))throw new SecurityException();
        byte[] data=new byte[8388609];
        try{
            int size=0;
            try(InputStream in=a.getContentResolver().openInputStream(a.getIntent().getData())){
                int n;
                while(size<data.length&&(n=in.read(data,size,data.length-size))>0)size+=n;
            }
            if(size==0||size==data.length)throw new IOException();
            XmlPullParser p=Xml.newPullParser();
            p.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL,false);
            p.setInput(new ByteArrayInputStream(data,0,size),"UTF-8");
            SQLiteDatabase db=helper.getWritableDatabase();
            db.beginTransaction();
            try{
                int count=0;
                Set<String> tables=new HashSet<>(),ids=new HashSet<>();
                String table=null;
                boolean root=false;
                for(int ev=p.nextToken();ev!=XmlPullParser.END_DOCUMENT;ev=p.nextToken()){
                    if(ev==XmlPullParser.END_TAG){if(p.getDepth()==2)table=null;continue;}
                    if(ev==XmlPullParser.TEXT&&p.isWhitespace())continue;
                    if(ev!=XmlPullParser.START_TAG)throw new IOException();
                    if(p.getDepth()==1&&"database".equals(p.getName())&&!root){root=true;continue;}
                    if(p.getDepth()==2&&"table".equals(p.getName())){
                        table=p.getAttributeValue(null,"table_name");
                        if(!TABLES.contains(table)||!tables.add(table))throw new IOException();
                        continue;
                    }
                    if(p.getDepth()!=3||!"row".equals(p.getName())||table==null)throw new IOException();
                    ContentValues row=new ContentValues();
                    for(int i=0;i<p.getAttributeCount();i++){
                        String key=p.getAttributeName(i);
                        if(!key.matches("[a-zA-Z_][a-zA-Z0-9_]*")||row.containsKey(key))throw new IOException();
                        row.put(key,p.getAttributeValue(i));
                    }
                    String id=row.getAsString("_id");
                    if(id==null||!id.matches("[0-9]{1,18}")||!ids.add(table+":"+Long.parseLong(id)))throw new IOException();
                    if("CONNECTION_BEAN".equals(table)){
                        if(!row.containsKey("ADDRESS")&&!row.containsKey("NICKNAME"))throw new IOException();
                        count++;
                    }
                    if(db.replaceOrThrow(table,null,row)<0)throw new IOException();
                    try(android.database.Cursor c=db.rawQuery("SELECT * FROM "+table+" WHERE _id=?",new String[]{id})){
                        if(!c.moveToFirst())throw new IOException();
                        for(String key:row.keySet()){
                            int col=c.getColumnIndexOrThrow(key);
                            if(!row.getAsString(key).equals(c.getString(col)))throw new IOException();
                        }
                    }
                }
                if(count==0||!root)throw new IOException();
                db.setTransactionSuccessful();
                return count;
            }finally{db.endTransaction();}
        }finally{Arrays.fill(data,(byte)0);}
    }
}
