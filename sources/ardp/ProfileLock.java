package abcs.tugella;

import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import com.iiordanov.bVNC.Database;
import com.undatech.opaque.ConnectionGridActivity;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Local master PIN for the ABCS profile grid. No editable fields or IME. */
public final class ProfileLock {
    private static final int OPEN=0,SET=1,REMOVE=2;
    private static final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final ConnectionGridActivity activity;
    private final Database database;
    private final ProfileStore store;
    private final View content;
    private final char[] digits=new char[16];
    private char[] first;
    private int length,mode;
    private boolean importing;
    private boolean resumed,busy,locked=true;
    private Dialog dialog;
    private TextView title,hint,mask;
    private Button submit;
    public ProfileLock(ConnectionGridActivity activity,Database db){
        this.activity=activity;database=db;store=new ProfileStore(activity);
        content=activity.findViewById(android.R.id.content);
    }
    private void hide(){
        locked=true;
        activity.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        content.setVisibility(View.INVISIBLE);
    }
    public static boolean restoring(android.app.Activity a){
        return ProfileRestore.ACTION.equals(a.getIntent().getAction());
    }
    public static boolean inSplit(android.app.Activity activity){
        return android.os.Build.VERSION.SDK_INT>=24 && activity.isInMultiWindowMode();
    }
    public boolean pause(){
        if(!resumed)return false;
        resumed=false;
        if(store.enabled()||busy)hide();
        close();
        return true;
    }
    public void resume(){
        if(resumed)return;
        resumed=true;
        if(busy){hide();return;}
        try{store.recover();}
        catch(Exception unavailable){failClosed();return;}
        if(ProfileRestore.ACTION.equals(activity.getIntent().getAction())){
            hide();
            if(!ProfileRestore.authorized(activity)){activity.finish();return;}
            importing=true;
            if(!store.enabled()){
                try{database.getWritableDatabase();database.close();}catch(RuntimeException error){failClosed();return;}
                show(SET);return;
            }
        }
        if(store.enabled()){hide();show(OPEN);}
        else reveal();
    }
    private void failClosed(){
        hide();
        Toast.makeText(activity,"Не удалось открыть базу профилей",Toast.LENGTH_LONG).show();
        activity.finish();
    }
    public boolean canLoad(){return resumed&&!locked&&!busy;}
    private void reveal(){
        if(!resumed||activity.isFinishing()||activity.isDestroyed())return;
        if(importing){
            if(!store.enabled()){failClosed();return;}
            busy=true;
            worker.execute(()->{
                int rows=0;
                try{rows=ProfileRestore.apply(activity,database);}catch(Exception|LinkageError invalid){rows=-1;}
                final int result=rows;
                activity.runOnUiThread(()->{
                    if(activity.isDestroyed())return;
                    activity.setResult(result>0?android.app.Activity.RESULT_OK:android.app.Activity.RESULT_FIRST_USER,
                        new android.content.Intent().putExtra("profiles",result));
                    activity.finish();
                });
            });
            return;
        }
        locked=false;
        activity.abcsLoadProfiles();
        if(store.enabled())activity.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        else activity.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        content.setVisibility(View.VISIBLE);
        activity.invalidateOptionsMenu();
    }
    public void settings(){
        if(resumed&&!locked&&!busy&&dialog==null)show(store.enabled()?REMOVE:SET);
    }
    private void reset(){
        Arrays.fill(digits,'\0');length=0;
        if(first!=null){Arrays.fill(first,'\0');first=null;}
    }
    private void close(){
        reset();
        if(dialog!=null){dialog.dismiss();dialog=null;}
        title=hint=mask=null;submit=null;
    }
    private void cancel(){
        if(busy)return;
        close();
        if(locked)activity.finish();
    }
    private int dp(int n){return Math.round(n*activity.getResources().getDisplayMetrics().density);}
    private GradientDrawable box(int color){
        GradientDrawable bg=new GradientDrawable();bg.setColor(color);bg.setCornerRadius(dp(10));return bg;
    }
    private TextView line(LinearLayout parent,int size,int height){
        TextView v=new TextView(activity);
        v.setGravity(Gravity.CENTER);v.setTextSize(size);v.setTextColor(Color.WHITE);
        v.setIncludeFontPadding(false);parent.addView(v,-1,dp(height));return v;
    }
    private LinearLayout row(LinearLayout parent){
        LinearLayout r=new LinearLayout(activity);parent.addView(r,-1,dp(60));return r;
    }
    private Button button(LinearLayout parent,String text,View.OnClickListener click){
        Button b=new Button(activity);
        b.setAllCaps(false);b.setText(text);b.setTextSize(20);b.setTextColor(Color.WHITE);
        b.setPadding(0,0,0,0);b.setGravity(Gravity.CENTER);
        b.setBackground(box(0xff334357));b.setOnClickListener(v->{if(!busy)click.onClick(v);});
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);
        lp.setMargins(dp(4),dp(4),dp(4),dp(4));parent.addView(b,lp);return b;
    }
    private void show(int action){
        mode=action;reset();
        dialog=new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        Window w=dialog.getWindow();
        w.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        w.setBackgroundDrawable(box(0xff172230));
        LinearLayout body=new LinearLayout(activity);body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16),dp(12),dp(16),dp(12));
        title=line(body,22,34);
        hint=line(body,15,46);hint.setTextColor(0xffc9d9eb);
        mask=line(body,22,36);mask.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        for(int i=0;i<3;i++){
            LinearLayout keys=row(body);
            for(int j=1;j<=3;j++){
                int d=3*i+j;
                button(keys,String.valueOf(d),v->add(d));
            }
        }
        LinearLayout last=row(body);
        button(last,"Стереть",v->{Arrays.fill(digits,'\0');length=0;render(null);});
        button(last,"0",v->add(0));
        button(last,"⌫",v->{if(length>0)digits[--length]='\0';render(null);}).setContentDescription("Удалить цифру");
        LinearLayout actions=row(body);
        button(actions,action==OPEN?"Выйти":"Отмена",v->cancel());
        submit=button(actions,"",v->submit());
        submit.setBackground(box(0xff1264ad));
        dialog.setContentView(body);
        dialog.setCanceledOnTouchOutside(false);
        dialog.setOnCancelListener(d->cancel());
        render(null);
        dialog.show();
        w.setLayout(Math.min(dp(510),activity.getResources().getDisplayMetrics().widthPixels-dp(32)),-2);
    }
    private void add(int d){
        if(length==digits.length){render("Не больше 16 цифр");return;}
        digits[length++]=(char)('0'+d);render(null);
    }
    private void render(String error){
        title.setText(mode==OPEN?"Введите мастер-PIN":mode==REMOVE?"Отключить мастер-PIN":first==null?"Задайте мастер-PIN":"Повторите мастер-PIN");
        hint.setText(error!=null?error:mode==OPEN?(importing?"Для восстановления профилей aRDP":"Для доступа к профилям aRDP"):mode==REMOVE?
                "Введите действующий PIN. Профили будут храниться без шифрования.":
                "От 4 до 16 цифр. Если забыть PIN, восстановить доступ к профилям не получится.");
        mask.setText("••••••••••••••••".substring(0,length));
        submit.setText(mode==OPEN?"Открыть":mode==REMOVE?"Отключить":first==null?"Далее":"Сохранить");
        submit.setEnabled(!busy&&length>=4);submit.setAlpha(submit.isEnabled()?1f:.55f);
    }
    private void submit(){
        if(busy||length<4)return;
        if(mode==SET){
            if(first==null){
                first=Arrays.copyOf(digits,length);Arrays.fill(digits,'\0');length=0;render(null);return;
            }
            boolean match=first.length==length;
            for(int i=0;i<first.length;i++)match&=first[i]==digits[i];
            if(!match){reset();render("PIN не совпадает. Задайте его заново.");return;}
        }
        final int action=mode;
        final String pin=new String(digits,0,length);
        reset();busy=true;dialog.setCancelable(false);render("Проверка…");
        database.close();
        worker.execute(()->{
            String error=null;
            try{
                if(action!=SET&&!store.verify(pin))error="Неверный PIN или база недоступна";
                else if(action!=OPEN)store.convert(action==SET?"":pin,action==SET?pin:"");
            }catch(Exception failure){
                for(StackTraceElement frame:failure.getStackTrace()){
                    if(frame.getClassName().equals(ProfileStore.class.getName()))
                        android.util.Log.w("AbcsPin",failure.getClass().getSimpleName()+" at "+frame.getMethodName()+":"+frame.getLineNumber());
                }
                error="Не удалось изменить защиту профилей";
            }
            final String result=error;
            activity.runOnUiThread(()->{
                busy=false;
                if(!resumed||activity.isFinishing()||activity.isDestroyed())return;
                if(dialog==null){resumed=false;resume();return;}
                if(result!=null){dialog.setCancelable(true);render(result);return;}
                if(action==OPEN)Database.setPassword(pin);
                close();reveal();
                if(action!=OPEN)Toast.makeText(activity,action==SET?"Мастер-PIN установлен":"Мастер-PIN отключён",Toast.LENGTH_SHORT).show();
            });
        });
    }
}
