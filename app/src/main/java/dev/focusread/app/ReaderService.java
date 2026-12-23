package dev.focusread.app;

import android.accessibilityservice.AccessibilityService;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.view.accessibility.AccessibilityEvent;
import android.widget.*;
import static dev.focusread.app.Design.*;

/** Every reading session starts in Home. No network, file history, gesture injection or boot-time reading. */
public final class ReaderService extends AccessibilityService {
    static volatile ReaderService connected;
    Design ui;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final WordStream stream=new WordStream();
    private HandlerThread workerThread;
    private Handler worker;
    private WindowManager wm;
    private View overlay;
    private WindowManager.LayoutParams layout;
    private Rect region,lastRegion;
    private String target="",message="";
    private int orientation;
    private volatile int generation;
    private boolean photo,onlyNew,reading,paused,busy,settings,waiting;
    private long scheduledAt,emptySince;
    private int failures,turns,steps;
    private Design.Words words;
    private LinearLayout top,controls,lensPanel;
    private boolean compactPanel;
    private ImageButton play,prev,next;
    private TextView status;
    private ImageText imageReader;
    private final BroadcastReceiver lockReceiver=new BroadcastReceiver(){
        public void onReceive(Context c,Intent i){stopReading();}
    };
    @Override protected void onServiceConnected(){
        super.onServiceConnected();
        if(connected==this)return;
        ui=new Design(this);wm=getSystemService(WindowManager.class);
        orientation=getResources().getConfiguration().orientation;
        workerThread=new HandlerThread("FocusRead-window");workerThread.start();worker=new Handler(workerThread.getLooper());
        IntentFilter f=new IntentFilter(Intent.ACTION_SCREEN_OFF);
        if(Build.VERSION.SDK_INT>=33)registerReceiver(lockReceiver,f,RECEIVER_NOT_EXPORTED);
        else registerReceiver(lockReceiver,f);
        connected=this;
    }
    @Override public void onDestroy(){
        if(connected==this)connected=null;
        stopReading();
        try{unregisterReceiver(lockReceiver);}catch(IllegalArgumentException ignored){}
        if(workerThread!=null)workerThread.quitSafely();
        super.onDestroy();
    }
    @Override public boolean onUnbind(Intent i){stopReading();connected=null;return super.onUnbind(i);}
    @Override public void onInterrupt(){if(reading){paused=true;clearTick();paint();}}
    @Override public void onConfigurationChanged(Configuration c){
        super.onConfigurationChanged(c);
        if(orientation!=c.orientation&&connected==this){
            orientation=c.orientation;lastRegion=null;
            if(active()){arm();toast("Select an area for the new orientation.");}
        }
    }
    boolean active(){return overlay!=null;}
    // Android's developer diagnostics expose counters only. Never log text, window IDs or source apps.
    @Override protected void dump(java.io.FileDescriptor fd,java.io.PrintWriter writer,String[] args){
        writer.println("FocusRead mode="+(reading?"reading":overlay==null?"off":overlay instanceof Selector?"selecting":"ready")
            +" turns="+turns+" steps="+steps+" words="+stream.size()+" cursor="+stream.index()
            +" paused="+paused+" caughtUp="+waiting+" failures="+failures);
    }
    private void toast(String msg){Toast.makeText(this,msg,Toast.LENGTH_SHORT).show();}
    private void detach(){
        if(overlay!=null){
            try{wm.removeViewImmediate(overlay);}catch(RuntimeException ignored){}
            overlay=null;
        }
    }
    private boolean attach(View view,int width,int height,int gravity,int x,int y){
        detach();
        int flags=WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL|
                WindowManager.LayoutParams.FLAG_SECURE;
        layout=new WindowManager.LayoutParams(width,height,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                flags,PixelFormat.TRANSLUCENT);
        layout.gravity=gravity;layout.x=x;layout.y=y;layout.setTitle("FocusRead");
        layout.windowAnimations=0;
        try{wm.addView(view,layout);overlay=view;return true;}
        catch(RuntimeException e){stopReading();toast("Could not show the lens. Check Accessibility settings.");return false;}
    }
    private void reset(){
        generation++;tickScheduled=false;main.removeCallbacksAndMessages(null);
        reading=busy=paused=settings=waiting=false;scheduledAt=emptySince=0;failures=turns=steps=0;
        target="";message="";region=null;stream.clear();
        if(imageReader!=null){ImageText old=imageReader;imageReader=null;worker.post(old::dispose);}
        words=null;top=controls=lensPanel=null;prev=play=next=null;status=null;
    }
    void stopReading(){reset();detach();lastRegion=null;}
    void arm(){
        reset();
        LinearLayout chip=ui.box(true);chip.setBackground(ui.bg(INK,27));
        chip.setPadding(ui.dp(5),ui.dp(3),ui.dp(2),ui.dp(3));
        Button pick=ui.button("Select",INK,MINT,this::select);
        pick.setCompoundDrawablesWithIntrinsicBounds(R.drawable.scan,0,0,0);pick.setCompoundDrawablePadding(ui.dp(6));
        chip.addView(pick,WRAP,ui.dp(48));
        chip.addView(ui.icon(R.drawable.cross,"Stop reader",0,WHITE,this::stopReading),ui.dp(44),ui.dp(44));
        attach(chip,WRAP,WRAP,Gravity.BOTTOM|Gravity.RIGHT,ui.dp(12),ui.dp(86));
    }
    private void select(){
        reset();attach(new Selector(this,lastRegion),FULL,FULL,Gravity.TOP|Gravity.LEFT,0,0);
    }
    void watch(Rect selection,boolean changesOnly,boolean image){
        reset();lastRegion=new Rect(selection);region=new Rect(selection);
        onlyNew=changesOnly;photo=image&&Build.VERSION.SDK_INT>=34;
        if(photo)imageReader=new ImageText();
        reading=true;message="Looking for text…";lens();
        request(Build.VERSION.SDK_INT<=28?400:145);
    }
    private final Runnable sample=this::read;
    private void request(int delay){
        if(!reading||busy)return;
        long t=SystemClock.uptimeMillis()+delay;
        if(scheduledAt!=0&&scheduledAt<=t)return;
        main.removeCallbacks(sample);scheduledAt=t;main.postAtTime(sample,t);
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent e){
        if(!reading||e==null||getPackageName().contentEquals(e.getPackageName()==null?"":e.getPackageName()))return;
        request(photo?460:110);
    }
    private final Runnable timeout=()->{
        if(reading&&busy){generation++;busy=false;message="Waiting for the app";paint();request(700);}
    };
    private void read(){
        scheduledAt=0;
        if(!reading||busy)return;
        if(getSystemService(android.app.KeyguardManager.class).isKeyguardLocked()){stopReading();return;}
        int id=generation;busy=true;main.postDelayed(timeout,photo?14000:6000);
        Rect chosen=new Rect(region);
        boolean chat=ui.prefs.getBoolean("chat",true),image=photo;
        String app=target;
        boolean follow=ui.prefs.getBoolean("follow",false);
        ImageText ocr=imageReader;
        worker.post(()->{
            if(id!=generation)return;
            try{
                ScreenText.Result res=new ScreenText(chosen,chat,image).scan(this,follow?"":app);
                if(id!=generation)return;
                if(!follow&&!app.isEmpty()&&!res.app.isEmpty()&&!app.equals(res.app)){
                    deliver(id,res);return;
                }
                if(res.sensitive){res.error="Password field in area";deliver(id,res);return;}
                if(image&&Build.VERSION.SDK_INT>=34&&res.error.isEmpty()){
                    ocr.read(this,worker,res,chosen,()->id==generation,r->deliver(id,r));
                }else deliver(id,res);
            }catch(RuntimeException|LinkageError e){
                ScreenText.Result err=new ScreenText.Result();err.error="Cannot read this window";deliver(id,err);
            }
        });
    }
    private void deliver(int id,ScreenText.Result res){
        main.post(()->{if(reading&&id==generation)accept(res);});
    }
    private void accept(ScreenText.Result res){
        busy=false;main.removeCallbacks(timeout);
        if(!res.app.isEmpty()&&!res.app.equals(target)){
            if(!target.isEmpty()){
                if(!ui.prefs.getBoolean("follow",false)){arm();return;}
                clearTick();stream.clear();paused=false;waiting=false;
            }
            target=res.app;
        }
        if(!res.error.isEmpty()){
            if(++failures>=2||stream.size()==0||res.sensitive){
                clearTick();stream.clear();message=res.error;waiting=true;paint();
            }
            request(photo?1400:630);return;
        }
        failures=0;
        if(res.text.isEmpty()&&res.prompt==0&&stream.size()>0){
            if(emptySince==0)emptySince=SystemClock.uptimeMillis();
            if(SystemClock.uptimeMillis()-emptySince<650){request(300);return;}
        }else emptySince=0;
        WordStream.Change change=stream.update(res.text,res.prompt,onlyNew);
        if(change==WordStream.Change.NEW)turns++;
        if(change==WordStream.Change.NEW||change==WordStream.Change.CLEARED){
            clearTick();paused=false;waiting=false;
        }
        message=stream.size()>0?"":onlyNew?"Waiting for new text…":"Waiting for text…";
        if(!paused&&!settings&&stream.canAdvance()&&!tickScheduled){
            advance();
        }else if(change!=WordStream.Change.SAME||stream.size()==0)paint();
        request(photo?850:560);
    }

    private boolean tickScheduled;
    private final Runnable tick=()->{tickScheduled=false;advance();};
    private void clearTick(){main.removeCallbacks(tick);tickScheduled=false;}
    private void scheduleTick(){clearTick();tickScheduled=true;main.postDelayed(tick,stream.delay(ui.speed()));}
    private void advance(){
        if(!reading||paused||settings)return;
        clearTick();
        if(stream.advance()){
            steps++;waiting=false;paint();scheduleTick();
        }else{waiting=true;paint();}
    }
    private void toggle(){
        if(!reading||settings)return;
        if(paused){
            paused=false;
            if(stream.index()<0){advance();return;}
            waiting=false;paint();scheduleTick();
        }else if(waiting&&stream.size()>0){
            stream.rewind();advance();
        }else{
            paused=true;clearTick();paint();
        }
    }
    private void step(int direction){
        paused=true;clearTick();
        if(direction<0)stream.back();else stream.advance();
        paint();
    }
    private int width(){return Math.min(ui.dp(510),getResources().getDisplayMetrics().widthPixels-ui.dp(20));}
    private void lens(){
        if(!reading)return;
        LinearLayout panel=ui.box(false);panel.setBackground(ui.bg(INK,22));
        lensPanel=panel;compactPanel=false;
        int d=ui.dp(46);
        top=ui.box(true);top.setPadding(ui.dp(16),0,ui.dp(3),0);
        status=ui.label("Following",12,MINT,true);
        ui.flex(top,status,WRAP);
        top.addView(ui.icon(R.drawable.cross,"Stop reader",0,SOFT,this::stopReading),d,d);
        panel.addView(top,FULL,d);
        words=new Design.Words(this);words.setOnClickListener(v->toggle());
        words.setOnLongClickListener(v->{stopReading();return true;});
        panel.addView(words,FULL,ui.dp(86));
        controls=ui.box(true);controls.setPadding(ui.dp(6),ui.dp(4),ui.dp(6),ui.dp(4));
        prev=ui.icon(R.drawable.back,"Previous word",0,WHITE,()->step(-1));
        play=ui.icon(R.drawable.pause,"Pause",MINT,INK,this::toggle);
        next=ui.icon(R.drawable.next,"Next word",0,WHITE,()->step(1));
        ui.flex(controls,ui.icon(R.drawable.scan,"Select a new area",0,WHITE,this::select),d);
        ui.flex(controls,prev,d);controls.addView(play,d,d);ui.flex(controls,next,d);
        ui.flex(controls,ui.icon(R.drawable.options,"Reading settings",0,WHITE,this::options),d);
        panel.addView(controls,FULL,WRAP);panel.setPadding(0,0,0,ui.dp(5));
        if(attach(panel,width(),WRAP,Gravity.CENTER,0,0))paint();
    }
    private void paint(){
        if(!reading||settings||words==null)return;
        boolean compact=!paused&&!waiting&&stream.index()>=0;
        if(compact!=compactPanel){
            compactPanel=compact;
            // Older window managers can stall while resizing a newly attached secure surface.
            // Keep the window dimensions stable there, but only draw the center strip during reading.
            boolean stable=Build.VERSION.SDK_INT<=28;
            int hidden=stable?View.INVISIBLE:View.GONE;
            top.setVisibility(compact?hidden:View.VISIBLE);
            controls.setVisibility(compact?hidden:View.VISIBLE);
            if(stable){
                lensPanel.setBackground(compact?null:ui.bg(INK,22));
                words.setBackground(compact?ui.bg(INK,22):null);
            }
        }
        String title=paused?"Paused":waiting||stream.size()==0?"Following":"Reading";
        status.setText(title+"   ·   "+ui.speed()+" wpm"+(photo?"   ·   Image":""));
        boolean replay=waiting&&stream.size()>0&&!paused;
        int icon=paused?R.drawable.play:replay?R.drawable.again:R.drawable.pause;
        play.setImageResource(icon);play.setContentDescription(paused?"Resume":replay?"Replay":"Pause");
        prev.setEnabled(stream.index()>0);prev.setAlpha(prev.isEnabled()?1f:.35f);
        next.setEnabled(stream.canAdvance());next.setAlpha(next.isEnabled()?1f:.35f);
        String after=stream.at(1);
        if(after.isEmpty()&&!waiting&&!paused&&stream.index()>=0)after="…";
        words.show(stream.at(-1),stream.at(0),after,ui.size(),(stream.index()+1f)/Math.max(1,stream.size()),message);
    }
    private void options(){
        settings=true;clearTick();
        LinearLayout p=ui.box(false);p.setBackground(ui.bg(PAPER,22));
        int pad=ui.dp(18);p.setPadding(pad,ui.dp(9),pad,pad);
        LinearLayout row=ui.box(true);ui.flex(row,ui.label("Live reader",18,INK,true),WRAP);
        row.addView(ui.button("Done",0,TEAL,()->{
            settings=false;lens();
            if(!paused&&stream.canAdvance())advance();
        }),WRAP,WRAP);
        p.addView(row,FULL,WRAP);
        Design.Words example=new Design.Words(this);example.setBackground(ui.bg(INK,16));
        Runnable demo=()->example.show("The","colors","spread",ui.size(),.5f,"");
        demo.run();p.addView(example,FULL,ui.dp(74));ui.gap(p,14);ui.tuning(p,demo);
        ScrollView wrap=new ScrollView(this);wrap.addView(p,FULL,WRAP);
        attach(wrap,width(),WRAP,Gravity.CENTER,0,0);
    }
}
