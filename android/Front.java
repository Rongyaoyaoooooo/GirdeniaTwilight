package org.girdenia.twilight;

import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.*;
import java.io.*;
import java.util.HashMap;

// The guest owns navigation. Only the complementary display draws a layer.
final class Front extends View {
    static native int status(boolean connected);
    static native void start();
    private final boolean top;
    private final Paint p=new Paint(3);
    private final HashMap<String,Bitmap> art=new HashMap<>();
    private final RectF rect=new RectF();
    private final Path triangle=new Path();
    private final File dir;
    private final byte[] data=new byte[0xe00];
    private int mode,slot=-1,dark,valid,lastState=-1;
    private long began,loadExit;
    private float loadLevel;
    private long titleBlend,bootClock;
    private File loadedMotion;
    private static float ramp(long ms){
        float v=Math.min(1f,Math.max(0f,ms/340f));
        return v*v*(3-2*v);
    }
    Front(Context context,boolean upper){
        super(context);
        top=upper;
        dir=new File(context.getExternalFilesDir(null),TwilightActivity.userDir);
        setVisibility(GONE);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTypeface(Typeface.createFromAsset(context.getAssets(),"front.ttf"));
        triangle.moveTo(0,-34);triangle.lineTo(30,18);triangle.lineTo(-30,18);triangle.close();
    }
    private Bitmap art(String name){
        Bitmap b=art.get(name);
        if(b==null)try(InputStream in=getContext().getAssets().open(name)){
            b=BitmapFactory.decodeStream(in);
            art.put(name,b);
        }catch(IOException ignored){}
        return b;
    }
    private void read(int index){
        slot=index;drawnSlot=-1;
        File f=new File(dir,"ZTP0"+index+".dat");
        valid=0;collection=strip=null;frames=0;
        if(!f.exists())return;
        try(DataInputStream in=new DataInputStream(new FileInputStream(f))){
            in.readFully(data);
            File f0=new File(dir.getParentFile().getParentFile(),"collection/"+CollectionCache.filename(data));
            if(f0.isFile()){
                BitmapFactory.Options opts=new BitmapFactory.Options();
                opts.inMutable=true;
                collection=BitmapFactory.decodeFile(f0.getAbsolutePath(),opts);
                if(collection!=null){
                    prepareCollection();
                    File anim=CollectionCache.motionFile(f0);
                    // Fixed native idle cycle for the starting outfit. Later equipment
                    // uses its own complete capture, never a reversed partial visit.
                    if(word(0x15)==0x2eff && word(0x17)==0xffff){
                        strip=art("idle.jpg");
                        if(strip!=null)frames=CollectionCache.FRAMES;
                    }
                    if(strip==null && anim.isFile()){
                        strip=BitmapFactory.decodeFile(anim.getPath());
                        if(strip!=null)frames=CollectionCache.FRAMES;
                    }
                }
            }
            valid=word(2)>=15 && word(2)<=100 ? 1:-1;
        }catch(IOException e){valid=-1;}
    }
    private int word(int at){return ((data[at]&255)<<8)|(data[at+1]&255);}
    private boolean owns(int id){
        return (data[0xcc+(id>>5)*4+3-((id>>3)&3)]&(1<<(id&7)))!=0;
    }
    void update(int bits){
        int next=bits&15,index=(bits>>12)&255,state=bits>>>20;
        int alpha=(bits>>4)&255;
        if(next!=0)starting=false;
        if(!top && starting && next==0)next=8;
        boolean saving=next==7;
        if(top && next==3 && state==56 && index<3)loadedSlot=index;
        if(top && next==3 && index>2)index=0;
        if(top && mode==3 && next==5 && slot>=0 && slot<3){
            loadedSlot=slot;
            loadedMotion=valid==1?CollectionCache.motionFile(new File(dir.getParentFile().getParentFile(),
                    "collection/"+CollectionCache.filename(data))):null;
        }
        if(top != (next==3 || saving))next=0;
        if(!top && mode==5 && next==0 && isAttachedToWindow()){
            long now=SystemClock.uptimeMillis();
            if(loadExit==0){loadExit=now;loadLevel=ramp(now-began);}
            if(now-loadExit<340){invalidate();return;}
        }
        loadExit=0;
        if(saving && top && (mode!=7 || slot!=index)){
            if(mode==7 && collection!=null){
                slot=index;drawnSlot=-1;
            }else if(live!=null && live.current()!=null){
                collection=live.current().copy(Bitmap.Config.ARGB_8888,true);
                mode=7;setVisibility(VISIBLE);began=SystemClock.uptimeMillis();prepareCollection();
                strip=live.motion();frames=live.count();
                if(frames==0){
                    // Fast save before a full cycle was sampled. Compare the
                    // actual portrait so an outfit change never uses stale gear.
                    Bitmap idle=loadedMotion!=null && loadedMotion.isFile()?
                        BitmapFactory.decodeFile(loadedMotion.getPath()):null;
                    if(!matchesPortrait(idle))idle=art("idle.jpg");
                    if(matchesPortrait(idle)){
                        strip=idle;frames=CollectionCache.FRAMES;
                    }
                }
                valid=1;slot=index;drawnSlot=-1;
            }else {
                // Story saves belong to the active game, never the slot being overwritten.
                read(loadedSlot);
                slot=index;
                if(live!=null)live.source(data,valid==1);
            }
        }
        if(next==0){
            if(mode!=0){setVisibility(GONE);mode=0;slot=-1;collection=strip=null;frames=0;}
            if(bits==0 && !art.isEmpty()){art.clear();drawnSlot=-1;}
            return;
        }
        if(top && !saving && (slot!=index || (state==3 && lastState!=3 && lastState!=4)))read(index);
        lastState=state;
        if(top && mode==next && dark==alpha && valid==1 && !isDirty()){
            // A change of cursor still needs a new frame.
            if(drawnSlot==slot)return;
        }
        if(next!=mode){
            long now=SystemClock.uptimeMillis();
            titleBlend=!top && (mode==1 || mode==8) && next==2?now:0;
            if(titleBlend!=0)bootClock=began;
            if(!(mode==8 && next==1))began=now;
            setVisibility(VISIBLE);
        }
        mode=next;dark=alpha;
        invalidate();
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        if(top)return false;
        if(e.getActionMasked()==MotionEvent.ACTION_DOWN)start();
        return true;
    }
    private void image(Canvas c,String name,float x,float y,float w,float h){
        Bitmap b=art(name);if(b==null)return;
        p.setColor(Color.WHITE);
        rect.set(x,y,x+w,y+h);c.drawBitmap(b,null,rect,p);
    }
    private void fill(Canvas c,Shader shader){
        p.setColor(-1);p.setShader(shader);c.drawRect(0,0,960,720,p);p.setShader(null);
    }
    private void label(Canvas c,String s,float x,float y,int size,int color){
        p.setTextSize(size);p.setColor(color);p.setShadowLayer(7,0,3,0xff000000);
        c.drawText(s,x,y,p);p.clearShadowLayer();
    }
    private void rule(Canvas c,float x,float y,float w){
        p.setColor(0x99e5c97b);p.setStrokeWidth(1.5f);
        c.drawLine(x-w,y,x-14,y,p);c.drawLine(x+14,y,x+w,y,p);
        c.save();c.translate(x,y);c.rotate(45);c.drawRect(-5,-5,5,5,p);c.restore();
    }
    private void emblem(Canvas c,float x,float y,float t){
        c.save();c.translate(x,y);
        p.setColor(0xffebcc78);p.setShadowLayer(18+6*(float)Math.sin(t*1.6),0,0,0xffffb840);
        c.drawPath(triangle,p);c.translate(-32,56);c.drawPath(triangle,p);
        c.translate(64,0);c.drawPath(triangle,p);p.clearShadowLayer();c.restore();
    }
    private final Shader glow=new RadialGradient(349,170,301,
        new int[]{0x99fff6b5,0x55ffbf5b,0x00ffb241},null,Shader.TileMode.CLAMP);
    private final Shader shade=new LinearGradient(0,300,0,720,
        new int[]{0x00140906,0x43170702,0xc80e0705,0xfd080608},
        new float[]{0,.28f,.68f,1},Shader.TileMode.CLAMP);
    private void dusk(Canvas c,float t){
        c.drawColor(Color.BLACK);
        if(mode!=4){
            // Dusk over Hyrule. Keep the skyline clear above the prompt.
            float d=(float)Math.sin(t*.19);
            if(art("sunset.png")!=null)image(c,"sunset.png",-45+14*d,-12,1240,744);
            else image(c,"back1.png",0,0,960,1024);
            p.setShader(glow);p.setAlpha(130+(int)(45*Math.sin(t*.73)));
            c.drawRect(0,0,960,640,p);p.setShader(null);
            fill(c,shade);
            for(int i=0;i<86;i++){
                float k=(i*131+t*(13+i%23))%600;
                float x=i*313%1010-25+31*(float)Math.sin(k*.013+i*.7);
                float y=745-k,r=1+(i%6)*.52f;
                if(x>200 && x<760 && y>532)continue;
                int a=(int)(190*Math.sin(k*.00523));
                c.save();c.translate(x,y);c.rotate(i*79+14*t);
                p.setColor(i%3==1?0xff29150f:0xfff3b657);p.setAlpha(a);
                if(i%3==1)c.drawRect(-r,-r,r,r,p);
                else {c.drawCircle(0,0,r*.6f,p);p.setAlpha(a/6);c.drawCircle(0,0,2*r,p);}
                c.restore();
            }
        }
        if(mode==2 || mode==4){
            int a=225+(int)(30*Math.sin(t*2));
            String hint=mode==2?"按任意键或触屏开始":"按任意键或触屏返回";
            heading(c,hint,255,570,50,50,0xb0000000);
            heading(c,hint,255,567,50,50,Color.argb(a,255,244,204));
            rule(c,480,649,213);
            for(int side:new int[]{-1,1}){
                c.save();c.translate(480+side*261,594);c.scale(-side*.22f,.22f);
                c.rotate(90);p.setColor(0xffdbb474);c.drawPath(triangle,p);c.restore();
            }
        }
    }
    CollectionCache live;
    private Bitmap collection,strip;
    private int frames;
    private static boolean starting=true;
    private boolean matchesPortrait(Bitmap idle){
        if(idle==null || collection==null || idle.getWidth()<292 || idle.getHeight()<458)return false;
        int error=0,n=0;
        for(int y=105;y<435;y+=10)for(int x=83;x<210;x+=10){
            int a=collection.getPixel(454+x,195+y),b=idle.getPixel(x,y);
            error+=Math.abs(Color.red(a)-Color.red(b))+Math.abs(Color.green(a)-Color.green(b))
                +Math.abs(Color.blue(a)-Color.blue(b));
            n++;
        }
        return error<3*n*18;
    }
    private void animate(Canvas c){
        if(strip==null || frames<2)return;
        int k=(int)(((SystemClock.uptimeMillis()-began)%CollectionCache.PERIOD_MS)
                    *frames/CollectionCache.PERIOD_MS);
        p.setColor(Color.WHITE);
        // Keep the saved sword and shield slots above the portrait intact.
        c.save();
        c.clipRect(454,238,746,653);
        c.drawBitmap(strip,CollectionCache.cell(k),CollectionCache.BODY,p);
        c.restore();
        postInvalidateOnAnimation();
    }
    // File previews reuse the collection render, without its active menu cursor.
    // Restore only the gold corner strokes, keeping the bag and the grey slot.
    private void clearWalletFocus(){
        Bitmap bg=art("backdrop_bl.png");
        if(bg==null || collection.getWidth()!=1200 || collection.getHeight()!=720)return;
        final int l=63,t=432,w=109,h=111;
        int[] a=new int[w*h];
        collection.getPixels(a,0,w,l,t,w,h);
        int[] clean=a.clone();
        for(int y=2;y<h-2;y++)for(int x=2;x<w-2;x++){
            int dx=Math.abs(l+x-118),dy=Math.abs(t+y-488);
            if(dx<20 || dy<20 || (dx<34 && dy<34))continue;
            int col=a[y*w+x];
            if(Color.red(col)<125 || Color.green(col)<103 || Color.green(col)-Color.blue(col)<42)continue;
            for(int j=y-2;j<=y+2;j++)for(int i=x-2;i<=x+2;i++){
                int xx=l+i, yy=t+j;
                if(xx>=165 && yy>=450 && yy<=525)continue;
                if(xx>=81 && xx<=155 && yy>=450 && yy<=525){
                    int original=a[j*w+i];
                    if(Color.green(original)-Color.blue(original)<38)continue;
                }
                int near=a[(yy<488?7:h-8)*w+i];
                int base=bg.getPixel(xx*8/5,(yy-360)*8/5);
                clean[j*w+i]=Color.rgb((Color.red(near)*2+Color.red(base))/3,
                    (Color.green(near)*2+Color.green(base))/3,(Color.blue(near)*2+Color.blue(base))/3);
            }
        }
        collection.setPixels(clean,0,w,l,t,w,h);
    }
    private static final String HEADING="旅程记录一二三新！无法读取0123456789按任意键或触屏开始返回";
    private void heading(Canvas c,String text,float x,float y,float size,float advance,int ink){
        Bitmap sheet=art("record.png");
        if(sheet==null)return;
        Rect src=new Rect();
        p.setColor(Color.WHITE);
        p.setColorFilter(new PorterDuffColorFilter(ink,PorterDuff.Mode.SRC_IN));
        for(int i=0;i<text.length();i++,x+=advance){
            int col=HEADING.indexOf(text.charAt(i));
            if(col<0)continue;
            src.set(48*col,0,48*(col+1),48);
            rect.set(x,y,x+size,y+size);
            c.drawBitmap(sheet,src,rect,p);
        }
        p.setColorFilter(null);
    }
    private void rupees(Canvas c,float center,float y,boolean onPaper){
        String digits=String.format(java.util.Locale.ROOT,"%03d",word(6));
        float x=center-(digits.length()*31+44)/2f;
        image(c,"rupee.png",x,y-26,32,51);
        heading(c,digits,x+38,y-22,42,31,onPaper?0xff503115:0xffffefb0);
    }
    private void restore(String name,float x,float y, float l,float t,float r,float b,
                         float radius,float gain){
        Bitmap tile=art(name);
        if(tile==null)return;
        Paint brush=new Paint(Paint.FILTER_BITMAP_FLAG|Paint.ANTI_ALIAS_FLAG);
        BitmapShader shader=new BitmapShader(tile,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP);
        Matrix m=new Matrix();
        m.setScale(.625f,.625f);m.postTranslate(x,y);shader.setLocalMatrix(m);
        brush.setShader(shader);
        ColorMatrix tone=new ColorMatrix();tone.setScale(gain,gain,gain,1);
        brush.setColorFilter(new ColorMatrixColorFilter(tone));
        brush.setMaskFilter(new BlurMaskFilter(radius,BlurMaskFilter.Blur.NORMAL));
        Canvas target=new Canvas(collection);
        target.drawRect(l,t,r,b,brush);
    }
    private void prepareCollection(){
        if(collection.getWidth()!=1200 || collection.getHeight()!=720)return;
        clearWalletFocus();
        // Reopening collection can leave the focus on Save or Options.
        // Remove only the gold tips that cross into the row above.
        for(int x0:new int[]{74,369,790,1088}){
            for(int y=609;y<630;y++)for(int x=x0;x<x0+36;x++){
                int color=collection.getPixel(x,y);
                if(Color.red(color)>95 && Color.green(color)-Color.blue(color)>40){
                    int adjacent=x+(x0==74 || x0==790?18:-18);
                    collection.setPixel(x,y,collection.getPixel(adjacent,y));
                }
            }
        }
        restore("backdrop_br.png",600,360,735,422,1190,635,16,.90f);
        restore("backdrop_tr.png",600,22.5f,994,49,1210,166,15,1);
        restore("backdrop_bl.png",0,360,72,619,408,701,4,1);
        restore("backdrop_br.png",600,360,790,619,1130,701,4,1);
    }
    private void original(Canvas c){
        p.setColor(Color.WHITE);
        rect.set(0,0,1200,720);c.drawBitmap(collection,null,rect,p);
        Rect line=new Rect(462,655,465,663);
        c.drawBitmap(collection,line,new Rect(0,655,465,663),p);
        c.drawBitmap(collection,line,new Rect(747,655,1200,663),p);
        animate(c);
        if(mode==7){
            if(slot<3)heading(c,"旅程记录"+"一二三".charAt(slot),779,490,38,38,0xff80511d);
            else heading(c,"返回",779,490,38,38,0xff80511d);
            return;
        }
        heading(c,"旅程记录"+"一二三".charAt(slot),779,454,38,38,0xff80511d);
        rupees(c,849,547,true);
        int n=word(2)/5;
        for(int i=0;i<n;i++)image(c,"heart.png",1116-(i%10)*30,79+i/10*32,33,31);
    }
    private static final int[] ids={63,40,41,43,42,44,47,49,48};
    private static final String[] gear={"im_kinobou_48","tt_kokirinoken_s3_tc","ni_mastersword_48",
        "ni_kinotate_48","ttdelunotate_s3_tc","ni_hairianotate_48","tt_itumonofuku_s3tc",
        "ni_zouranofuku_48","ni_magicarmor_48"};
    private int loadedSlot,drawnSlot=-1;
    private void record(Canvas c,float t){
        drawnSlot=slot;
        if(valid==1 && collection!=null){original(c);return;}
        c.drawColor(0xff12100b);
        image(c,"back1.png",0,0,601,720);
        c.save();c.translate(1200,0);c.scale(-1,1);image(c,"back1.png",0,0,600,720);c.restore();
        if(slot<3)heading(c,"旅程记录"+"一二三".charAt(slot),483,65,47,47,0xffffeb9b);
        else heading(c,"返回",553,65,47,47,0xffffeb9b);
        rule(c,600,139,382);
        if(valid<=0){
            emblem(c,600,298,t);
            heading(c,valid==0?"新！":"无法读取",valid==0?539:460,421,70,70,0xffffebaa);return;
        }
        image(c,"itembg.png",157,160,886,450);
        int hearts=word(2)/5;
        for(int i=0;i<hearts;i++)
            image(c,"heart.png",220+(i%10)*39,207+(i/10)*39,43,41);
        rupees(c,842,247,false);
        rule(c,600,317,365);
        for(int i=0;i<9;i++){
            float x=226+i%5*154+(i<5?0:77),y=341+i/5*121;
            p.setColor(0x9914120d);c.drawRoundRect(x,y,x+124,y+108,12,12,p);
            p.setColor(0xafa79562);p.setStyle(Paint.Style.STROKE);
            c.drawRoundRect(x,y,x+124,y+108,12,12,p);p.setStyle(Paint.Style.FILL);
            if(owns(ids[i]) || (i==2 && owns(73)))image(c,gear[i]+".png",x+11,y+3,102,102);
        }
        rule(c,600,650,296);
    }
    // Continue the lower edge of the original boot art into the second panel.
    private void boot(Canvas c,float time){
        c.drawColor(0xff161419);
        Bitmap stone=art("stone.jpg");
        if(stone!=null){
            BitmapShader shader=new BitmapShader(stone,Shader.TileMode.MIRROR,Shader.TileMode.MIRROR);
            Matrix m=new Matrix();m.setScale(.8f,-.8f);shader.setLocalMatrix(m);
            p.setColor(Color.WHITE);p.setShader(shader);c.drawRect(0,0,960,720,p);p.setShader(null);
        }
        fill(c,new LinearGradient(0,0,0,720,new int[]{0x00171821,0xdc161419,0xa907141a,0xfe090909},
                new float[]{0,.24f,.61f,1},Shader.TileMode.CLAMP));
        image(c,"twilight_crest.png",145,108,670,462);
        for(int i=0;i<39;i++){
            float k=(time*(22+i%18)+i*123)%708;
            int a=(int)(165*Math.sin(k*Math.PI/708));
            p.setColor(i%4==0?0xff60ece0:0xffebbd65);p.setAlpha(a);
            float x=15+(i*257)%925,y=720-k,r=2+i%5;
            c.drawRect(x,y,x+r,y+r,p);
        }
        postInvalidateDelayed(40);
    }
    @Override protected void onDraw(Canvas c){
        if(mode==0)return;
        c.scale(getWidth()/(top?1200f:960f),getHeight()/720f);
        float t=(SystemClock.uptimeMillis()-began)*.001f;
        if(top)record(c,t);
        else if(mode==8 || mode==1 || mode==5)boot(c,t);
        else if(mode==2 && titleBlend!=0){
            long now=SystemClock.uptimeMillis();
            float mix=ramp(now-titleBlend);
            if(mix<1){
                boot(c,(now-bootClock)*.001f);
                int layer=c.saveLayerAlpha(0,0,960,720,Math.round(255*mix));
                dusk(c,t);
                c.restoreToCount(layer);
                postInvalidateOnAnimation();
            }else {titleBlend=0;dusk(c,t);}
        }else dusk(c,t);
        if(mode==5){
            long now=SystemClock.uptimeMillis();
            float light=loadExit==0?ramp(now-began):loadLevel*(1-ramp(now-loadExit));
            c.drawColor(Math.round(255*(1-light))<<24);
            if(light<1)postInvalidateOnAnimation();
        }else if(dark!=0)c.drawColor(dark<<24);
    }
}
