package abcs.tugella;

import android.app.Activity;
import android.app.Dialog;
import android.database.ContentObserver;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;

/** Reserve the shelf in the client, avoiding Pie's extra status-bar crop. */
public final class HuInsets extends ContentObserver implements View.OnApplyWindowInsetsListener, View.OnAttachStateChangeListener {
    private static final Uri URI=Uri.parse("content://abcs.tugella.launcher.rdp.insets");
    private final Activity activity;
    private final View decor;
    private final View dialogContent;
    private final int originalPadding;
    private int bottom;
    private boolean observing;
    public static void install(Activity activity){
        if(android.os.Build.VERSION.SDK_INT==28)new HuInsets(activity,activity.getWindow().getDecorView(),null);
    }
    public static void install(Dialog dialog){
        if(android.os.Build.VERSION.SDK_INT!=28 || dialog.getWindow()==null)return;
        Activity owner=dialog.getOwnerActivity();
        View content=dialog.findViewById(android.R.id.content);
        if(owner==null || !(content instanceof ViewGroup) || ((ViewGroup)content).getChildCount()==0)return;
        View root=((ViewGroup)content).getChildAt(0);
        android.graphics.drawable.Drawable surface=root.getBackground();
        if(surface!=null && surface.getConstantState()!=null)
            dialog.getWindow().setBackgroundDrawable(surface.getConstantState().newDrawable(root.getResources()));
        new HuInsets(owner,dialog.getWindow().getDecorView(),root);
    }
    private HuInsets(Activity activity,View decor,View content){
        super(new Handler(activity.getMainLooper()));
        this.activity=activity;
        this.decor=decor;
        dialogContent=content;
        originalPadding=content==null?0:content.getPaddingBottom();
        decor.setOnApplyWindowInsetsListener(this);
        decor.addOnAttachStateChangeListener(this);
        if(decor.isAttachedToWindow())onViewAttachedToWindow(decor);
    }
    @Override public void onViewAttachedToWindow(View v){
        if(!observing)try{
            activity.getContentResolver().registerContentObserver(URI,false,this);
            observing=true;
        }catch(RuntimeException unavailable){}
        onChange(false);
    }
    @Override public void onViewDetachedFromWindow(View v){
        if(observing)activity.getContentResolver().unregisterContentObserver(this);
        observing=false;
    }
    @Override public void onChange(boolean self){
        int height=0;
        try{
            Bundle b=activity.getContentResolver().call(URI,"bottom",null,null);
            if(b!=null)height=b.getInt("bottom");
        }catch(RuntimeException unavailable){}
        if(height<0||height>78)height=0;
        if(bottom!=height){
            bottom=height;
            decor.requestApplyInsets();
        }
    }
    @Override public WindowInsets onApplyWindowInsets(View view,WindowInsets insets){
        if(dialogContent!=null){
            // Pie's floating dialog has its own DecorView, separate from the grid.
            // Reserve space inside its content so the text scrolls above both buttons.
            int padding=originalPadding+(activity.isInMultiWindowMode()?0:bottom);
            if(dialogContent.getPaddingBottom()!=padding)
                dialogContent.setPadding(dialogContent.getPaddingLeft(),dialogContent.getPaddingTop(),
                        dialogContent.getPaddingRight(),padding);
            return view.onApplyWindowInsets(insets);
        }
        if(!activity.isInMultiWindowMode() && bottom>0){
            insets=insets.replaceSystemWindowInsets(insets.getSystemWindowInsetLeft(),
                insets.getSystemWindowInsetTop(),insets.getSystemWindowInsetRight(),
                Math.max(bottom,insets.getSystemWindowInsetBottom()));
        }
        return view.onApplyWindowInsets(insets);
    }
}
