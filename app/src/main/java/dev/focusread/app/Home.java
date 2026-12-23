package dev.focusread.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import static dev.focusread.app.Design.*;

public final class Home extends Activity {
    private final Handler h=new Handler(Looper.getMainLooper());
    private final WordStream sample=new WordStream();
    private Design ui;
    private Design.Words preview;
    private Button primary;
    private TextView info;
    private ImageButton play;
    private boolean playing;
    private final Runnable state=new Runnable(){
        public void run(){
            ReaderService s=ReaderService.connected;
            boolean active=s!=null&&s.active();
            String action=s==null?"Set up accessibility":active?"Stop reader":"Start reader";
            if(!action.contentEquals(primary.getText())){
                primary.setText(action);
                info.setText(s==null?"Enable FocusRead in Accessibility, then return here.":active?
                    "Open an app and tap Select. Drag over the text you want to follow.":
                    "After starting, open an app and tap Select to choose the reading area.");
            }
            h.postDelayed(this,700);
        }
    };
    private final Runnable step=new Runnable(){
        public void run(){
            if(!playing)return;
            if(!sample.advance()){playing=false;paintPreview();return;}
            paintPreview();h.postDelayed(this,sample.delay(ui.speed()));
        }
    };
    @Override public void onCreate(Bundle b){
        super.onCreate(b);ui=new Design(this);
        ScrollView pane=new ScrollView(this);pane.setFillViewport(true);pane.setBackgroundColor(PAPER);
        if(Build.VERSION.SDK_INT>=30){
            getWindow().setDecorFitsSystemWindows(false);
            pane.setOnApplyWindowInsetsListener((v,in)->{
                android.graphics.Insets a=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                v.setPadding(a.left,a.top,a.right,a.bottom);return in;
            });
        }
        LinearLayout body=ui.box(false);
        body.setGravity(Gravity.CENTER_HORIZONTAL|Gravity.CENTER_VERTICAL);
        int x=ui.dp(19);
        body.setPadding(x,x,x,x);
        pane.addView(body, FULL,WRAP);
        LinearLayout col=ui.box(false);
        int width=Math.min(ui.dp(470),getResources().getDisplayMetrics().widthPixels-2*x);
        body.addView(col,width>ui.dp(450)?width:FULL,WRAP);
        LinearLayout brand=ui.box(true);
        ImageView logo=new ImageView(this);logo.setImageResource(R.drawable.brand);logo.setBackground(ui.bg(INK,13));
        brand.addView(logo,ui.dp(44),ui.dp(44));ui.gap(brand,10);
        ui.flex(brand,ui.label("FocusRead",24,INK,true),WRAP);
        ImageButton help=ui.icon(R.drawable.options,"Instructions and privacy",LIGHT,TEAL,this::help);
        brand.addView(help,ui.dp(44),ui.dp(44));col.addView(brand,FULL,WRAP);
        ui.gap(col,20);
        LinearLayout card=ui.box(false);card.setBackground(ui.bg(INK,23));card.setPadding(0,ui.dp(4),0,ui.dp(13));
        LinearLayout bar=ui.box(true);bar.setPadding(ui.dp(17),0,ui.dp(6),0);
        ui.flex(bar,ui.label("Lens preview",14,SOFT,true),WRAP);
        play=ui.icon(R.drawable.play,"Play preview",0,MINT,this::toggle);
        bar.addView(play,ui.dp(44),ui.dp(44));card.addView(bar,FULL,WRAP);
        preview=new Design.Words(this);preview.setOnClickListener(v->toggle());card.addView(preview,FULL,ui.dp(78));
        col.addView(card,FULL,WRAP);
        sample.update("Sunlight bends inside raindrops. The colors spread out into a rainbow.",0,false);
        for(int i=0;i<6;i++)sample.advance();
        paintPreview();ui.gap(col,23);ui.tuning(col,this::paintPreview);
        ui.gap(col,4);
        col.addView(ui.check("chat","Skip right-aligned chat bubbles",true),FULL,WRAP);
        col.addView(ui.check("follow","Keep the area when switching apps",false),FULL,WRAP);
        ui.gap(col,13);primary=ui.button("",TEAL,WHITE,this::action);col.addView(primary,FULL,WRAP);
        info=ui.label("",14,GREY,false);info.setLineSpacing(ui.dp(2),1f);info.setGravity(Gravity.CENTER);
        ui.gap(col,11);col.addView(info,FULL,WRAP);
        ui.gap(col,3);
        Button how=ui.button("How it works  ·  Privacy",0,TEAL,this::help);how.setTextSize(13);col.addView(how,FULL,WRAP);
        setContentView(pane);
    }
    private void paintPreview(){
        preview.show(sample.at(-1),sample.at(0),sample.at(1),ui.size(),(sample.index()+1f)/sample.size(),"");
        play.setImageResource(playing?R.drawable.pause:sample.canAdvance()?R.drawable.play:R.drawable.again);
        play.setContentDescription(playing?"Pause preview":"Play preview");
    }
    private void toggle(){
        h.removeCallbacks(step);
        if(playing){playing=false;paintPreview();return;}
        if(!sample.canAdvance())sample.rewind();
        playing=true;step.run();
    }
    @Override protected void onResume(){super.onResume();h.removeCallbacks(state);state.run();}
    @Override protected void onPause(){h.removeCallbacksAndMessages(null);playing=false;paintPreview();super.onPause();}
    private void action(){
        ReaderService s=ReaderService.connected;
        if(s==null){
            new AlertDialog.Builder(this).setTitle("Allow screen reading?")
                .setMessage("Accessibility gives FocusRead broad access to on-screen content. After you start the reader and select an area, the app reads text there and draws a floating lens. Optional image mode captures the active app window for on-device text recognition.\n\nNo network access or reading history. Stop with the X on the lens. Enable FocusRead under Accessibility, then return here.")
                .setPositiveButton("Open settings",(d,w)->accessibility()).setNegativeButton("Cancel",null).show();
        }else if(s.active()){s.stopReading();primary.setText("");}
        else{s.arm();moveTaskToBack(true);}
    }
    private void accessibility(){
        try{startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));}
        catch(RuntimeException e){Toast.makeText(this,"Open Accessibility in Settings.",Toast.LENGTH_LONG).show();}
    }
    private void help(){
        new AlertDialog.Builder(this).setTitle("Reading across apps")
          .setMessage("1. Enable FocusRead in Accessibility and tap Start reader.\n\n2. Go to your app, tap Select and drag a box around the text. Choose New only to skip text already there. Use Image text for pictures on Android 14+.\n\n3. Tap the words to pause. Use the arrows to step, the sliders to adjust the pace or the frame to select again. Tap X to stop.\n\nThe center word is twice the side size. Long groups shrink to fit. The lens waits when it catches up.\n\nAccessibility can expose sensitive information. Avoid private screens. The reader keeps text in memory while active and saves only preferences. Image text processes an app-window screenshot locally and may make mistakes. Locking the phone stops reading.")
          .setPositiveButton("Done",null).setNeutralButton("Accessibility",(d,w)->accessibility()).show();
    }
}
