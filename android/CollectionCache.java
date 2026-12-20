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
    private Bitmap pending;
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
    private void reset(){pending=null;entered=0;requested=false;generation++;}
    static String filename(byte[] bytes){
        try{
            byte[] digest=MessageDigest.getInstance("SHA-256").digest(bytes);
            StringBuilder s=new StringBuilder();
            for(byte v:digest)s.append(String.format(java.util.Locale.ROOT,"%02x",v&255));
            return s+".png";
        }catch(java.security.NoSuchAlgorithmException e){throw new AssertionError(e);}
    }
    private void commit(String name){
        Bitmap image=pending;
        if(image==null)return;
        new Thread(()->{
            try{
                byte[] bytes=Files.readAllBytes(new File(saves,name).toPath());
                if(bytes.length!=0xe00)return;
                File out=new File(root,filename(bytes));
                File temp=File.createTempFile("record",".tmp",root);
                try(FileOutputStream f=new FileOutputStream(temp)){
                    if(!image.compress(Bitmap.CompressFormat.PNG,100,f))return;
                }
                if(!temp.renameTo(out))temp.delete();
                File[] files=root.listFiles((d,n)->n.endsWith(".png"));
                if(files!=null && files.length>12){
                    Arrays.sort(files,java.util.Comparator.comparingLong(File::lastModified).reversed());
                    for(int i=12;i<files.length;i++)files[i].delete();
                }
            }catch(IOException ignored){}
        },"CollectionPreview").start();
    }
    void update(int bits,SurfaceView surface){
        int mode=bits&15;
        if(mode!=6){
            if(mode!=0 && (entered!=0 || pending!=null))reset();
            else if(entered!=0){
                entered=0;requested=false;
                int token=++generation;
                ui.postDelayed(()->{if(token==generation && entered==0)pending=null;},30000);
            }
            return;
        }
        long now=SystemClock.uptimeMillis();
        if(entered==0){entered=now;pending=null;generation++;}
        if(requested || ((bits>>4)&255)!=0 || now-entered<650 || surface==null)return;
        int token=generation;
        Bitmap image=Bitmap.createBitmap(1200,720,Bitmap.Config.ARGB_8888);
        requested=true;
        try{
            PixelCopy.request(surface,image,result->{
                if(token!=generation || result!=PixelCopy.SUCCESS)return;
                pending=image;
                android.util.Log.i("GTCollection","Captured collection");
            },ui);
        }catch(IllegalArgumentException ignored){}
    }
}
