package org.girdenia.twilight;

import android.content.Context;
import android.graphics.*;
import android.os.*;
import android.view.*;
import java.io.*;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.Arrays;

// Preview the game's own collection render. Keep images outside save/user.
// A copied, replaced or reverted record can only use a matching snapshot.
final class CollectionCache {
    private final File root, saves;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final FileObserver watch;
    // Copy the actual idle pose, including the game animation and lighting.
    static final Rect BODY=new Rect(454,195,746,653);
    static final int COLS=9, FRAMES=45, PERIOD_MS=1500;
    private Bitmap pending,strip;
    private byte[] source;
    void source(byte[] bytes,boolean valid){source=valid?bytes.clone():null;}
    private static boolean sameEquipment(byte[] a,byte[] b){
        // Outfit, equipped gear and ownership flags. Ignore time, position
        // and event progress when reusing a pose for a scripted checkpoint.
        return Arrays.equals(a,0x15,0x19,b,0x15,0x19) &&
               Arrays.equals(a,0xcc,0xec,b,0xcc,0xec);
    }
    private int frames;
    private boolean copying, saving;
    private long cycleStart;
    Bitmap current(){return pending;}
    Bitmap motion(){return strip;}
    int count(){return frames==FRAMES?frames:0;}
    static File motionFile(File image){return new File(image.getPath()+".loop.jpg");}
    private void captureBody(SurfaceView view,long now){
        if(copying || frames>=FRAMES || (frames>0 && (now-cycleStart)*FRAMES+PERIOD_MS/2<frames*PERIOD_MS) || view.getWidth()!=1200 || view.getHeight()!=720)return;
        int token=generation,w=BODY.width(),h=BODY.height();
        if(strip==null)strip=Bitmap.createBitmap(w*COLS,h*(FRAMES/COLS),Bitmap.Config.RGB_565);
        Bitmap tile=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        copying=true;

        try {
            PixelCopy.request(view,new Rect(BODY),tile,result->{
                if(token!=generation)return;
                copying=false;
                if(result!=PixelCopy.SUCCESS || entered==0)return;
                // Sample one forward cycle by elapsed time, independent of UI jitter.
                if(frames==0)cycleStart=now;
                int index=(int)(((now-cycleStart)*FRAMES+PERIOD_MS/2)/PERIOD_MS);
                if(index>=frames+3){frames=0;cycleStart=now;index=0;}
                Canvas dest=new Canvas(strip);
                while(frames<=index && frames<FRAMES){
                    dest.drawBitmap(tile,frames%COLS*w,frames/COLS*h,null);
                    ++frames;
                }
                if(frames==FRAMES)android.util.Log.i("GTCollection","Idle sequence complete");
            },ui);
        }catch(IllegalArgumentException error){copying=false;}
    }
    private long entered;
    private boolean requested;
    private int generation;
    CollectionCache(Context context){
        root=new File(context.getExternalFilesDir(null),"collection");
        saves=new File(context.getExternalFilesDir(null),TwilightActivity.userDir);
        root.mkdirs();
        watch=new FileObserver(saves,FileObserver.CLOSE_WRITE|FileObserver.MOVED_TO){
            @Override public void onEvent(int event,String name){
                if(name==null || !name.matches("ZTP0[0-2]\\.dat"))return;
                ui.post(()->commit(name));
            }
        };
        watch.startWatching();
    }
    void close(){watch.stopWatching();reset();}
    private void reset(){
        source=null;pending=strip=null;frames=0;cycleStart=entered=0;requested=copying=false;generation++;
    }
    static String filename(byte[] bytes){
        try{
            byte[] digest=MessageDigest.getInstance("SHA-256").digest(bytes);
            StringBuilder s=new StringBuilder();
            for(byte v:digest)s.append(String.format(java.util.Locale.ROOT,"%02x",v&255));
            return s+".png";
        }catch(java.security.NoSuchAlgorithmException e){throw new AssertionError(e);}
    }
    static Rect cell(int k){
        int x=k%COLS*BODY.width(),y=k/COLS*BODY.height();
        return new Rect(x,y,x+BODY.width(),y+BODY.height());
    }
    private void commit(String name){
        Bitmap image=pending,body=strip;
        int count=frames;
        byte[] prior=source;
        if(image==null && prior==null)return;
        new Thread(()->{
            try{
                byte[] bytes=Files.readAllBytes(new File(saves,name).toPath());
                if(bytes.length!=0xe00)return;
                File out=new File(root,filename(bytes));
                if(image==null){
                    if(!sameEquipment(prior,bytes))return;
                    File from=new File(root,filename(prior));
                    if(from.equals(out) || !from.isFile() || out.exists())return;
                    Files.copy(from.toPath(),out.toPath());
                    if(motionFile(from).isFile())Files.copy(motionFile(from).toPath(),motionFile(out).toPath());
                }else{
                    File temp=File.createTempFile("record",".tmp",root);
                    try(FileOutputStream f=new FileOutputStream(temp)){
                        if(!image.compress(Bitmap.CompressFormat.PNG,100,f))return;
                    }
                    if(!temp.renameTo(out)){temp.delete();return;}
                    if(body!=null && count==FRAMES){
                        File anim=File.createTempFile("idle",".tmp",root);
                        try(FileOutputStream stream=new FileOutputStream(anim)){
                            if(body.compress(Bitmap.CompressFormat.JPEG,94,stream))anim.renameTo(motionFile(out));
                        }finally{anim.delete();}
                    }
                }
                File[] files=root.listFiles((d,n)->n.endsWith(".png"));
                if(files!=null && files.length>12){
                    Arrays.sort(files,java.util.Comparator.comparingLong(File::lastModified).reversed());
                    for(int i=12;i<files.length;i++){motionFile(files[i]).delete();files[i].delete();}
                }
            }catch(IOException ignored){}
        },"CollectionPreview").start();
    }
    void update(int bits,SurfaceView surface){
        int mode=bits&15;
        boolean leaving=saving && mode!=7;
        saving=mode==7;
        if(leaving){
            int token=++generation;
            ui.postDelayed(()->{if(token==generation && entered==0 && !saving)reset();},1500);
        }
        if(mode!=6){
            if(mode!=0 && mode!=7 && (entered!=0 || pending!=null || source!=null))reset();
            else if(entered!=0){
                entered=0;requested=false;
                int token=++generation;
                ui.postDelayed(()->{if(token==generation && entered==0 && !saving)reset();},30000);
            }
            return;
        }
        long now=SystemClock.uptimeMillis();
        if(entered==0){reset();entered=now;}
        if(((bits>>4)&255)!=0){
            // A partial sample must not span the fade into a different view.
            if(frames<FRAMES){frames=0;cycleStart=0;}
            return;
        }
        if(pending!=null && surface!=null)captureBody(surface,now);
        if(requested || now-entered<350 || surface==null)return;
        int token=generation;
        Bitmap image=Bitmap.createBitmap(1200,720,Bitmap.Config.ARGB_8888);
        requested=true;
        try{
            PixelCopy.request(surface,image,result->{
                if(token!=generation)return;
                if(result!=PixelCopy.SUCCESS){requested=false;return;}
                pending=image;
                android.util.Log.i("GTCollection","Captured collection");
            },ui);
        }catch(IllegalArgumentException ignored){}
    }
}
