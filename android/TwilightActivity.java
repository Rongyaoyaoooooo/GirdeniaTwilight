package org.girdenia.twilight;

import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.VibrationAttributes;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.hardware.display.DisplayManager;
import android.view.Display;
import android.system.Os;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import org.libsdl.app.SDLActivity;

public final class TwilightActivity extends SDLActivity implements DisplayManager.DisplayListener {
    private final DdsInput input = new DdsInput();
    private volatile Vibrator motor;
    private volatile boolean foreground;
    private static volatile float refresh = 60;
    public static float displayRefreshRate(){return refresh;}
    public static float maxRefreshRate(){return refresh;}
    public static void requestRefreshRate(float hz) {} // DDS panels stay at their current rate.
    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        int code=event.getKeyCode();
        if(foreground && (scene==1 || scene==2 || scene==4)
           && (KeyEvent.isGamepadButton(code) || (code>=19 && code<=23))){
            if(event.getAction()==KeyEvent.ACTION_DOWN && event.getRepeatCount()==0)Front.start();
            return true;
        }
        return (foreground && input.key(event)) || super.dispatchKeyEvent(event);
    }
    @Override public boolean dispatchGenericMotionEvent(MotionEvent event) {
        if(foreground) input.motion(event);
        return super.dispatchGenericMotionEvent(event);
    }
    @Override protected void onResume() {
        super.onResume();
        refresh = getDisplay().getRefreshRate();
        foreground = true;
        if(motion!=null)motion.resume(getDisplay().getRotation());
    }
    @Override protected void onPause() {
        foreground = false;
        if(motion!=null)motion.pause();
        input.reset();
        rumble(0);
        super.onPause();
    }
    public synchronized void rumble(int strength) {
        Vibrator v=motor;
        if(v==null)return;
        if(!foreground || strength==0){v.cancel();return;}
        int amplitude=v.hasAmplitudeControl()?Math.max(1,strength):VibrationEffect.DEFAULT_AMPLITUDE;
        v.vibrate(VibrationEffect.createOneShot(100,amplitude),
                new VibrationAttributes.Builder().setUsage(VibrationAttributes.USAGE_MEDIA).build());
    }
    private GamePad pad;
    private Front preview;
    private DdsMotion motion;
    static String userDir="save/user";
    private boolean test;
    // A single test launch has its own user and common trees. No fallback
    // to the real save path on error, and no copying back after the test.
    private void prepareTest(){
        test=getIntent().getBooleanExtra("gyro_test",false);
        userDir=test?"gyro-test/user":"save/user";
        if(!test)return;
        java.io.File root=getExternalFilesDir(null);
        java.io.File user=new java.io.File(root,userDir);
        user.mkdirs();
        new java.io.File(root,"gyro-test/common").mkdirs();
        try{
            java.io.File qa=new java.io.File(root,"game/content/DebugSaves/QASaves/ZTP81.dat");
            java.io.File slot=new java.io.File(user,"ZTP00.dat");
            if(!slot.exists())java.nio.file.Files.copy(qa.toPath(),slot.toPath());
            java.io.File common=new java.io.File(root,"save/user/COMMON.dat");
            java.io.File prefs=new java.io.File(user,"COMMON.dat");
            if(common.exists() && !prefs.exists())java.nio.file.Files.copy(common.toPath(),prefs.toPath());
        }catch(java.io.IOException error){throw new IllegalStateException(error);}
    }
    @Override protected String[] getArguments(){
        return test?new String[]{"--save","gyro-test"}:super.getArguments();
    }
    private static final String HOST="org.citra.citra_emu.canary";
    private boolean fromCard;
    private final android.content.BroadcastReceiver cardClosed=new android.content.BroadcastReceiver(){
        public void onReceive(android.content.Context context,android.content.Intent i){
            if(i.getData()!=null && HOST.equals(i.getData().getSchemeSpecificPart()))checkCard();
        }
    };
    private void checkCard(){
        if(!fromCard || foreground || isFinishing() || isDestroyed())return;
        try{
            if((getPackageManager().getApplicationInfo(HOST,0).flags
                & android.content.pm.ApplicationInfo.FLAG_STOPPED)!=0)finishAndRemoveTask();
        }catch(android.content.pm.PackageManager.NameNotFoundException ignored){}
    }
    @Override protected void onNewIntent(android.content.Intent i){
        super.onNewIntent(i);
        fromCard=i.getBooleanExtra("ddsCci",false);
    }
    @Override protected void onDestroy(){
        unregisterReceiver(cardClosed);
        if(motion!=null)motion.close();
        super.onDestroy();
    }
    private int scene;
    private long menuUntil;
    private CollectionCache collection;
    private final Runnable refreshFront=new Runnable(){
        public void run(){
            if(pad==null)return;
            int bits=Front.status(true);
            scene=bits&15;
            collection.update(bits,mSurface);
            if(scene==6)bits=0;
            preview.live=collection;
            preview.update(bits);
            pad.front.update(bits);
            // The native fade briefly reports gameplay between collection
            // and save. Keep following it at display cadence through that gap.
            long now=android.os.SystemClock.uptimeMillis();
            if(scene!=0)menuUntil=now+600;
            preview.postDelayed(this,now<menuUntil?16:250);
        }
    };
    private boolean menuOnTv;
    public void setMenuOnTv(boolean value) {
        runOnUiThread(() -> {
            menuOnTv = value;
            if (pad != null) pad.setBlocked(value);
        });
    }
    private DisplayManager manager;
    private void attachPad() {
        if (pad != null || manager == null) return;
        for (Display d : manager.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)) {
            if (d.getDisplayId() == getDisplay().getDisplayId() || !d.isValid()) continue;
            try {
                GamePad view = new GamePad(this,d);
                view.setBlocked(menuOnTv);
                view.show();
                pad = view;
                collection=new CollectionCache(this);
                refreshFront.run();
                return;
            } catch (WindowManager.InvalidDisplayException ignored) {}
        }
    }
    private void detachPad() {
        if (pad != null) {
            preview.removeCallbacks(refreshFront);
            collection.close();
            preview.live=null;
            preview.update(0);
            Front.status(false);
            scene=0;
            pad.dismiss(); pad=null;
        }
    }
    @Override public void onDisplayAdded(int id) { attachPad(); }
    @Override public void onDisplayChanged(int id) { attachPad(); }
    @Override public void onDisplayRemoved(int id) {
        if (pad != null && pad.getDisplay().getDisplayId()==id) detachPad();
    }
    @Override protected void onStart() {
        super.onStart();
        manager = getSystemService(DisplayManager.class);
        manager.registerDisplayListener(this,null);
        attachPad();
    }
    @Override protected void onStop() {
        manager.unregisterDisplayListener(this);
        manager = null;
        detachPad();
        super.onStop();
        if(fromCard)getWindow().getDecorView().postDelayed(this::checkCard,1200);
    }
    @Override protected void onCreate(Bundle state) {
        try {
            // The Chinese overlay replaces the Japanese message and font archives.
            Os.setenv("TPHD_ASPECT", "window", true);
            Os.setenv("TPHD_LANGUAGE", "0", true);
            Os.setenv("TPHD_LANGUAGE_REGION", "jp", true);
            Os.setenv("TPHD_INTERP", "1", true);
            Os.setenv("TPHD_GYRO", "controller", true);
            if(getIntent().getBooleanExtra("gyro_test",false))
                Os.setenv("TPHD_GYRO_LOG","1",true);
            Os.setenv("TPHD_INTERP_FPS", "60", true);
            Os.setenv("TPHD_VK_PRESENT_MODE", "mailbox", true);
            Os.setenv("TPHD_VSYNC_PRECISE", "1", true);
            Os.setenv("TPHD_BUTTON_PROMPTS", "original", true);
        } catch (android.system.ErrnoException error) {
            throw new IllegalStateException(error);
        }
        prepareTest();
        super.onCreate(state);
        fromCard=getIntent().getBooleanExtra("ddsCci",false);
        android.content.IntentFilter closed=new android.content.IntentFilter(android.content.Intent.ACTION_PACKAGE_RESTARTED);
        closed.addDataScheme("package");
        registerReceiver(cardClosed,closed,RECEIVER_EXPORTED);
        motion=new DdsMotion(this);
        preview=new Front(this,true);
        addContentView(preview,new android.view.ViewGroup.LayoutParams(-1,-1));
        Vibrator v=getSystemService(VibratorManager.class).getDefaultVibrator();
        if(v.hasVibrator()) motor=v;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (focus) {
            WindowInsetsController bars = getWindow().getInsetsController();
            if (bars != null) {
                bars.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                bars.hide(WindowInsets.Type.systemBars());
            }
        }
    }
}
