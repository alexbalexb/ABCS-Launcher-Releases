package abcs.tugella;
import android.view.*;
import android.graphics.*;
import java.lang.ref.WeakReference;

public final class PanelPointer {
    private static WeakReference<View> panel=new WeakReference<>(null), canvas=new WeakReference<>(null);
    private static WeakReference<Bitmap> last=new WeakReference<>(null);
    private static PointerIcon icon;
    public static boolean hide(Object owner,Bitmap cursor){
        if(!(owner instanceof View))return false;
        View v=(View)owner;
        if(canvas.get()!=v)canvas=new WeakReference<>(v);
        if(cursor!=null && !cursor.isRecycled() && cursor!=last.get())last=new WeakReference<>(cursor);
        View p=panel.get();
        return p!=null && p.isShown() && p.getRootView()==v.getRootView();
    }
    static void redraw(){
        View v=canvas.get();
        if(v!=null)v.invalidate();
    }
    public static void exit(View p){
        if(panel.get()==p){panel.clear();icon=null;redraw();}
    }
    public static PointerIcon arrow(View p){
        if(panel.get()==p && icon!=null)return icon;
        panel=new WeakReference<>(p);
        int res=p.getResources().getIdentifier("cursor","drawable",p.getContext().getPackageName());
        Bitmap arrow=res==0?null:BitmapFactory.decodeResource(p.getResources(),res);
        if(arrow==null)arrow=last.get();
        if(arrow==null||arrow.isRecycled())return PointerIcon.getSystemIcon(p.getContext(),PointerIcon.TYPE_ARROW);
        icon=PointerIcon.create(arrow,0,0);
        redraw();
        android.util.Log.i("ABCS.RdpToolbar","White pointer active");
        return icon;
    }
}
