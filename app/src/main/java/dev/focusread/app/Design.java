package dev.focusread.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.util.Locale;

final class Design {
    static final int PAPER=0xfff5f8f9, INK=0xff102632, MINT=0xff6df0c8, TEAL=0xff007965;
    static final int WHITE=0xfff9fcff, SOFT=0xffc6d9df, GREY=0xff506574, LIGHT=0xffe2ebee;
    static final int FULL=-1,WRAP=-2;
    private final Context c;
    final SharedPreferences prefs;
    Design(Context context){
        c=context;prefs=c.getSharedPreferences("reader_options",Context.MODE_PRIVATE);
    }
    int speed(){return prefs.getInt("wpm",160);}
    int size(){return prefs.getInt("size",40);}
    int dp(float n){return Math.round(n*c.getResources().getDisplayMetrics().density);}
    LinearLayout box(boolean horizontal){
        LinearLayout v=new LinearLayout(c);
        v.setOrientation(horizontal?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        v.setGravity(horizontal?Gravity.CENTER_VERTICAL:Gravity.CENTER_HORIZONTAL);
        v.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        return v;
    }
    void gap(LinearLayout parent,int n){parent.addView(new View(c),dp(n),dp(n));}
    void flex(LinearLayout parent,View v,int h){parent.addView(v,new LinearLayout.LayoutParams(0,h,1));}
    GradientDrawable bg(int color,float r){
        GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(r));return g;
    }
    RippleDrawable ripple(int color,int radius){
        return new RippleDrawable(ColorStateList.valueOf(color==INK?0x44ffffff:0x25132f35),bg(color,radius),bg(0xffffffff,radius));
    }
    TextView label(String text,int size,int color,boolean bold){
        TextView t=new TextView(c);
        t.setText(text);t.setTextColor(color);t.setTextSize(size);
        t.setTypeface(Typeface.create("sans-serif",bold?Typeface.BOLD:Typeface.NORMAL));
        t.setIncludeFontPadding(false);t.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
        return t;
    }
    Button button(String text,int bg,int fg,Runnable click){
        Button b=new Button(c);b.setText(text);b.setAllCaps(false);b.setTextColor(fg);
        b.setTextSize(15);b.setTypeface(Typeface.DEFAULT_BOLD);b.setPadding(dp(10),dp(9),dp(10),dp(9));
        b.setBackground(ripple(bg,16));b.setMinWidth(0);b.setMinimumWidth(0);
        b.setMinHeight(dp(48));b.setStateListAnimator(null);b.setOnClickListener(v->click.run());return b;
    }
    ImageButton icon(int resource,String hint,int bg,int fg,Runnable click){
        ImageButton b=new ImageButton(c);b.setImageResource(resource);b.setColorFilter(fg);
        b.setContentDescription(hint);b.setBackground(ripple(bg,60));b.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        b.setPadding(dp(10),dp(10),dp(10),dp(10));b.setOnClickListener(v->click.run());return b;
    }
    CheckBox check(String key,String title,boolean initial){
        CheckBox v=new CheckBox(c);v.setText(title);v.setTextColor(INK);v.setTextSize(14);v.setMinHeight(dp(44));
        v.setButtonTintList(ColorStateList.valueOf(TEAL));v.setChecked(prefs.getBoolean(key,initial));
        v.setOnCheckedChangeListener((b,on)->prefs.edit().putBoolean(key,on).apply());
        return v;
    }
    void tuning(LinearLayout parent,Runnable changed){
        slider(parent,"Reading speed","wpm",60,360,10,speed(),changed);
        gap(parent,4);
        slider(parent,"Center  /  side words","size",24,56,2,size(),changed);
    }
    private void slider(LinearLayout v,String title,String key,int min,int max,int step,int initial,Runnable changed){
        LinearLayout row=box(true);
        TextView name=label(title,15,INK,true),value=label("",14,TEAL,true);
        flex(row,name,WRAP);row.addView(value);v.addView(row,FULL,WRAP);
        SeekBar bar=new SeekBar(c);bar.setContentDescription(title);bar.setMax((max-min)/step);
        bar.setProgress((initial-min)/step);bar.setPadding(dp(11),0,dp(11),0);
        bar.setThumbTintList(ColorStateList.valueOf(TEAL));
        bar.setProgressTintList(ColorStateList.valueOf(TEAL));
        bar.setProgressBackgroundTintList(ColorStateList.valueOf(0xffcfdee1));
        value.setText(format(key,initial));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar b,int p,boolean user){
                int x=min+p*step;value.setText(format(key,x));prefs.edit().putInt(key,x).apply();changed.run();
            }
            public void onStartTrackingTouch(SeekBar b){}
            public void onStopTrackingTouch(SeekBar b){}
        });
        v.addView(bar,FULL,dp(46));
    }
    private String format(String k,int n){
        return k.equals("size")?n+" / "+n/2+" sp":n+" wpm";
    }

    /** One stationary center with context on either side. Both neighbors are exactly half size. */
    static final class Words extends View {
        private final Paint middle=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
        private final Paint side=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
        private final Paint track=new Paint(Paint.ANTI_ALIAS_FLAG);
        private String left="",right="",current="",tip="";private int size=40;
        private float progress;
        Words(Context c){
            super(c);middle.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));
            middle.setTextAlign(Paint.Align.CENTER);setFocusable(true);
        }
        void show(String a,String b,String d,int sp,float part,String message){
            left=a;current=b;right=d;size=sp;progress=part;tip=message;
            String desc=b.isEmpty()?message:a+" "+b+" "+d;
            if(!desc.contentEquals(getContentDescription()==null?"":getContentDescription()))setContentDescription(desc);
            invalidate();
        }
        @Override protected void onDraw(Canvas canvas){
            float density=getResources().getDisplayMetrics().density;
            float w=getWidth(),h=getHeight(),mid=w/2,margin=11*density;
            float gap=8*density,avail=w-2*margin;
            middle.setTextScaleX(1);side.setTextScaleX(1);
            if(current.isEmpty()){
                middle.setTextSize(16*density);middle.setColor(SOFT);
                middle.setTextScaleX(Math.min(1,avail/Math.max(1,middle.measureText(tip))));
                text(canvas,tip,mid,h/2,middle);
            }else{
                float sp=getResources().getDisplayMetrics().scaledDensity;
                float px=Math.min(size*sp,h*.79f);
                middle.setTextSize(px);side.setTextSize(px*.5f);
                float centerWidth=middle.measureText(current);
                float context=Math.max(side.measureText(left),side.measureText(right));
                float nativeWidth=centerWidth+2*context;
                float factor=Math.min(1,(avail-2*gap)/Math.max(1,nativeWidth));
                // First shrink all three as a unit. Mild horizontal condensation helps longer words.
                float scale=(float)Math.sqrt(factor);
                if(scale<.64f)scale=.64f;
                middle.setTextSize(px*scale);side.setTextSize(px*scale/2);
                middle.setTextScaleX(factor/scale);side.setTextScaleX(factor/scale);
                middle.setColor(WHITE);
                float shift=middle.measureText(current)/2+gap;
                side.setColor(SOFT);side.setTextAlign(Paint.Align.RIGHT);text(canvas,left,mid-shift,h/2,side);
                text(canvas,current,mid,h/2,middle);
                side.setColor(MINT);side.setTextAlign(Paint.Align.LEFT);text(canvas,right,mid+shift,h/2,side);
            }
            float inset=16*density,base=h-5*density;
            track.setColor(0xff34505e);canvas.drawRoundRect(inset,base,w-inset,base+3*density,density,density,track);
            if(progress>0){track.setColor(MINT);canvas.drawRoundRect(inset,base,inset+(w-2*inset)*progress,base+3*density,density,density,track);}
        }
        private void text(Canvas c,String s,float x,float y,Paint p){
            c.drawText(s,x,y-(p.ascent()+p.descent())/2,p);
        }
    }
}
