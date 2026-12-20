package org.girdenia.twilight;

import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;

// DDS key labels match Android key codes. The SDL default swaps A/B and X/Y.
final class DdsInput {
    private int keys, axes;
    private static native void publish(int held, boolean reset);
    private static boolean builtIn(InputDevice device) {
        return device != null && device.getVendorId()==0x484b && device.getProductId()==0x1101;
    }
    static int bit(int code) {
        switch(code) {
            case KeyEvent.KEYCODE_BUTTON_A: return 0x8000;
            case KeyEvent.KEYCODE_BUTTON_B: return 0x4000;
            case KeyEvent.KEYCODE_BUTTON_X: return 0x2000;
            case KeyEvent.KEYCODE_BUTTON_Y: return 0x1000;
            case KeyEvent.KEYCODE_BUTTON_L1: return 0x0080;
            case KeyEvent.KEYCODE_BUTTON_L2: return 0x0020;
            case KeyEvent.KEYCODE_BUTTON_R1: return 0x0010;
            case KeyEvent.KEYCODE_BUTTON_R2: return 0x0040;
            default: return 0;
        }
    }
    boolean key(KeyEvent e) {
        int mask=bit(e.getKeyCode());
        if(mask==0 || !builtIn(e.getDevice()))return false;
        if(e.getAction()==KeyEvent.ACTION_DOWN && !e.isCanceled())keys|=mask;
        else keys&=~mask;
        publish(keys|axes,false);
        return true;
    }
    void motion(MotionEvent e) {
        if(!e.isFromSource(InputDevice.SOURCE_JOYSTICK) || !builtIn(e.getDevice()))return;
        int value=(e.getAxisValue(MotionEvent.AXIS_LTRIGGER)>0.45f?0x0020:0)
                | (e.getAxisValue(MotionEvent.AXIS_RTRIGGER)>0.45f?0x0040:0);
        if(value!=axes){axes=value;publish(keys|axes,false);}
    }
    void reset(){keys=axes=0;publish(0,true);}
}
