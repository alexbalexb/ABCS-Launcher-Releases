package abcs.tugella;

import android.content.Context;
import android.hardware.input.InputManager;
import android.os.Build;
import android.os.Handler;
import android.view.InputDevice;
import android.util.AttributeSet;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;

public final class PhysicalSearchKeyboard extends EditText implements InputManager.InputDeviceListener {
    private final InputManager inputs;
    private final boolean originalShowOnFocus;
    private boolean attached;

    public PhysicalSearchKeyboard(Context context,AttributeSet attributes){
        super(context,attributes);
        inputs=context.getSystemService(InputManager.class);
        originalShowOnFocus=getShowSoftInputOnFocus();
        update();
    }

    @Override protected void onAttachedToWindow(){
        super.onAttachedToWindow();
        if(inputs!=null)inputs.registerInputDeviceListener(this,new Handler(getContext().getMainLooper()));
        update();
    }

    @Override protected void onDetachedFromWindow(){
        if(inputs!=null)inputs.unregisterInputDeviceListener(this);
        super.onDetachedFromWindow();
    }

    @Override public void onInputDeviceAdded(int id){update();}
    @Override public void onInputDeviceRemoved(int id){update();}
    @Override public void onInputDeviceChanged(int id){update();}

    @Override public boolean onCheckIsTextEditor(){
        return !attached&&super.onCheckIsTextEditor();
    }

    @Override public InputConnection onCreateInputConnection(EditorInfo editorInfo){
        return attached?null:super.onCreateInputConnection(editorInfo);
    }

    private void update(){
        boolean present=hasKeyboard();
        if(present!=attached){
            attached=present;
            setShowSoftInputOnFocus(!attached&&originalShowOnFocus);
            if(isAttachedToWindow()&&hasFocus()){
                InputMethodManager ime=getContext().getSystemService(InputMethodManager.class);
                if(ime!=null){
                    if(attached)ime.hideSoftInputFromWindow(getWindowToken(),0);
                    ime.restartInput(this);
                }
            }
        }
    }

    private boolean hasKeyboard(){
        if(inputs==null)return false;
        for(int id:inputs.getInputDeviceIds()){
            InputDevice device=inputs.getInputDevice(id);
            if(device!=null&&!device.isVirtual()&&device.isEnabled()
                    &&(Build.VERSION.SDK_INT<29||device.isExternal())
                    &&device.supportsSource(InputDevice.SOURCE_KEYBOARD)
                    &&device.getKeyboardType()==InputDevice.KEYBOARD_TYPE_ALPHABETIC)return true;
        }
        return false;
    }
}
