package dev.focusread.app;

import android.graphics.*;
import android.os.Build;
import android.view.*;
import android.widget.*;
import static dev.focusread.app.Design.*;

final class Selector extends FrameLayout {
    private final Design ui;
    private final ReaderService service;
    private final LinearLayout panel;
    private final BoxView field;
    private CheckBox image,changes;
    private final Rect previous;
    Selector(ReaderService host,Rect earlier){
        super(host);service=host;ui=host.ui;previous=earlier==null?null:new Rect(earlier);
        field=new BoxView();addView(field,FULL,FULL);
        panel=ui.box(false);panel.setBackground(ui.bg(PAPER,20));
        panel.setPadding(ui.dp(14),ui.dp(9),ui.dp(14),ui.dp(12));
        TextView title=ui.label("Drag a box around the text",16,INK,true);
        LinearLayout first=ui.box(true);ui.flex(first,title,WRAP);
        first.addView(ui.icon(R.drawable.cross,"Cancel selection",0,INK,host::arm),ui.dp(44),ui.dp(44));
        panel.addView(first,FULL,WRAP);
        LinearLayout toggles=ui.box(true);
        changes=ui.check("onlyNew","New only",false);ui.flex(toggles,changes,WRAP);
        if(Build.VERSION.SDK_INT>=34){
            image=ui.check("image","Image text",false);ui.flex(toggles,image,WRAP);
        }
        panel.addView(toggles,FULL,WRAP);
        LinearLayout buttons=ui.box(true);
        ui.flex(buttons,ui.button("Full area",LIGHT,INK,()->{field.fill();movePanel(false);}),WRAP);
        ui.gap(buttons,8);
        ui.flex(buttons,ui.button("Use area",TEAL,WHITE,this::confirm),WRAP);
        panel.addView(buttons,FULL,WRAP);
        FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(Math.min(ui.dp(420),
               getResources().getDisplayMetrics().widthPixels-ui.dp(20)),WRAP,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
        p.setMargins(0,ui.dp(10),0,ui.dp(10));addView(panel,p);
        post(()->{if(field.rect.isEmpty())field.fill();movePanel(false);});
    }
    private void movePanel(boolean after){
        LayoutParams p=(LayoutParams)panel.getLayoutParams();
        boolean top=field.rect.centerY()>getHeight()*.53f;
        p.gravity=Gravity.CENTER_HORIZONTAL|(top?Gravity.TOP:Gravity.BOTTOM);
        panel.setLayoutParams(p);panel.setVisibility(VISIBLE);
    }
    private void confirm(){
        Rect region=new Rect(field.rect);
        if(region.width()<ui.dp(20)||region.height()<ui.dp(12)){
            Toast.makeText(service,"Drag a larger box around the text.",Toast.LENGTH_SHORT).show();return;
        }
        int[] xy=new int[2];field.getLocationOnScreen(xy);region.offset(xy[0],xy[1]);
        service.watch(region,changes.isChecked(),image!=null&&image.isChecked());
    }
    private final class BoxView extends View {
        final Rect rect=new Rect();
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        int a,b;boolean moved;
        final Rect old=new Rect();
        BoxView(){super(service);setContentDescription("Drag across the text you want to read");setClickable(true);}
        void fill(){
            rect.set(ui.dp(5),ui.dp(5),getWidth()-ui.dp(5),getHeight()-ui.dp(5));invalidate();
        }
        @Override protected void onSizeChanged(int w,int h,int ow,int oh){
            if(w<=0||h<=0)return;
            if(previous==null){
                rect.set(ui.dp(14),h/6,w-ui.dp(14),h*3/5);
            }else{
                int[] loc=new int[2];getLocationOnScreen(loc);rect.set(previous);rect.offset(-loc[0],-loc[1]);
                if(!rect.intersect(0,0,w,h))fill();
            }
        }
        @Override protected void onDraw(Canvas c){
            int w=getWidth(),h=getHeight();
            p.setStyle(Paint.Style.FILL);p.setColor(0x8c061922);
            c.drawRect(0,0,w,rect.top,p);c.drawRect(0,rect.bottom,w,h,p);
            c.drawRect(0,rect.top,rect.left,rect.bottom,p);c.drawRect(rect.right,rect.top,w,rect.bottom,p);
            p.setColor(0x116df0c8);c.drawRect(rect,p);
            p.setColor(MINT);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(ui.dp(2));c.drawRect(rect,p);
            p.setStyle(Paint.Style.FILL);
            for(int x:new int[]{rect.left,rect.right})for(int y:new int[]{rect.top,rect.bottom}){
                p.setColor(INK);c.drawCircle(x,y,ui.dp(8),p);p.setColor(MINT);c.drawCircle(x,y,ui.dp(6),p);
            }
        }
        @Override public boolean onTouchEvent(MotionEvent e){
            int x=Math.max(0,Math.min(getWidth(),(int)e.getX())),y=Math.max(0,Math.min(getHeight(),(int)e.getY()));
            switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                old.set(rect);a=x;b=y;moved=false;
                for(int cx:new int[]{rect.left,rect.right})for(int cy:new int[]{rect.top,rect.bottom}){
                    if(Math.hypot(x-cx,y-cy)<ui.dp(19)){a=cx==rect.left?rect.right:rect.left;b=cy==rect.top?rect.bottom:rect.top;}
                }
                panel.setVisibility(INVISIBLE);return true;
            case MotionEvent.ACTION_MOVE:
            case MotionEvent.ACTION_UP:
                moved|=e.getActionMasked()==MotionEvent.ACTION_MOVE;
                rect.set(Math.min(x,a),Math.min(y,b),Math.max(x,a),Math.max(y,b));
                if(e.getActionMasked()==MotionEvent.ACTION_UP){
                    if(!moved||rect.width()<ui.dp(12)||rect.height()<ui.dp(8))rect.set(old);
                    movePanel(true);
                }
                invalidate();return true;
            case MotionEvent.ACTION_CANCEL:rect.set(old);movePanel(false);invalidate();return true;
            default:return true;
            }
        }
    }
}
