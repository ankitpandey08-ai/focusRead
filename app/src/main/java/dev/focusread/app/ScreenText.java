package dev.focusread.app;

import android.accessibilityservice.AccessibilityService;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.Build;
import android.os.Bundle;
import android.os.Parcelable;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Locale;

final class ScreenText {
    static final class Result {
        String app="",text="",error="";
        final Rect window=new Rect();
        int windowId=-1,prompt;
        final ArrayList<Rect> redactions=new ArrayList<>();
        boolean sensitive;
    }
    static final class Row {
        Rect frame;String text;boolean outgoing;
        Row(Rect rect,String value,boolean right){frame=rect;text=value;outgoing=right;}
    }
    private final ArrayList<Row> rows=new ArrayList<>();
    private final Result result=new Result();
    private final Rect area;
    private final boolean chat, picture;
    private int visited,characters,refreshes;
    ScreenText(Rect region,boolean skipBubbles,boolean image){
        area=region;chat=skipBubbles;picture=image;
    }
    Result scan(AccessibilityService service,String allowed){
        AccessibilityNodeInfo root=service.getRootInActiveWindow();
        if(root==null){result.error="Waiting for an app";return result;}
        try{
            CharSequence pkg=root.getPackageName();
            if(pkg==null||pkg.toString().equals(service.getPackageName())){
                result.error="Switch to another app";return result;
            }
            result.app=pkg.toString();
            if(!allowed.isEmpty()&&!allowed.equals(result.app))return result;
            result.windowId=root.getWindowId();
            AccessibilityWindowInfo w=root.getWindow();
            if(w!=null){
                try{
                    if(w.getType()!=AccessibilityWindowInfo.TYPE_APPLICATION){
                        result.app="";result.error="Waiting for an app";return result;
                    }
                    w.getBoundsInScreen(result.window);
                }finally{w.recycle();}
            }else root.getBoundsInScreen(result.window);
            if(result.window.isEmpty()){result.error="Waiting for an app";return result;}
            walk(root,0);
            if(!picture)assemble();
            if(picture&&visited>=450)result.error="Choose a simpler window";
            return result;
        }finally{root.recycle();}
    }
    private void walk(AccessibilityNodeInfo node,int depth){
        if(depth>40||++visited>=450||characters>=24000)return;
        Rect r=new Rect();node.getBoundsInScreen(r);
        // TextView.append and virtual views may change without invalidating Android's
        // accessibility cache. Ask for the current node before reading its contents.
        // Bound synchronous calls on very large screens. The walk runs off the UI thread.
        if(Rect.intersects(r,area) && refreshes<32 &&
                (depth==0 || node.getChildCount()==0 || node.getText()!=null)){
            refreshes++;
            if(!node.refresh())return;
            node.getBoundsInScreen(r);
        }
        String cls=String.valueOf(node.getClassName());
        // TextView.append() changes the storage buffer to EDITABLE, even on a plain
        // display label. Only allow that narrow case when there is no input affordance.
        boolean plainLabel=cls.equals("android.widget.TextView") &&
                node.getInputType()==android.text.InputType.TYPE_NULL &&
                !node.isFocusable()&&!node.isFocused()&&!node.isClickable()&&!node.isLongClickable()&&
                node.getHintText()==null;
        if(node.isPassword()||(node.isEditable()&&!plainLabel)||cls.endsWith("EditText")||node.isShowingHintText()
                ||(Build.VERSION.SDK_INT>=34 && node.isAccessibilityDataSensitive())){
            if(Rect.intersects(r,area)){
                result.redactions.add(r);if(node.isPassword())result.sensitive=true;
            }
            return;
        }
        boolean visible=node.isVisibleToUser()&&Rect.intersects(r,area);
        if(!picture && visible && !cls.endsWith("Button")&&!cls.endsWith("Switch")&&!cls.endsWith("ProgressBar")){
            CharSequence t=node.getText();
            if(t==null && node.getChildCount()==0&&!node.isClickable()&&!cls.contains("Image")){
                CharSequence alt=node.getContentDescription();
                if(alt!=null&&alt.length()>12)t=alt;
            }
            if(t!=null && t.length()>0){
                String body=portion(node,t.toString(),r).trim();
                if(!body.isEmpty()&&!status(body)){
                    int width=result.window.width();
                    boolean right=chat&&r.left>result.window.left+width*.28f&&r.right>result.window.left+width*.8f;
                    rows.add(new Row(r,body,right));characters+=body.length();
                }
            }
        }
        int count=node.getChildCount();
        for(int i=0;i<count&&visited<450&&characters<24000;i++){
            AccessibilityNodeInfo child=node.getChild(i);
            if(child==null)continue;
            try{walk(child,depth+1);}finally{child.recycle();}
        }
    }
    private static boolean status(String s){
        String t=s.toLowerCase(Locale.ROOT).replace("…","").replace("...","").trim();
        return t.equals("thinking")||t.equals("typing")||t.equals("generating")||t.equals("loading")||
               t.equals("processing")||t.equals("searching")||t.equals("working")||t.equals("•")||t.isEmpty();
    }
    private void assemble(){
        rows.sort(Comparator.comparingInt((Row a)->a.frame.top).thenComparingInt(a->a.frame.left));
        StringBuilder b=new StringBuilder();
        Row previous=null;
        for(Row row:rows){
            if(row.outgoing){
                // A newly visible, right-aligned message marks the beginning of a fresh answer.
                result.prompt=31+row.text.hashCode();b.setLength(0);previous=null;continue;
            }
            if(previous!=null&&Rect.intersects(row.frame,previous.frame)){
                if(previous.text.contains(row.text))continue;
                if(row.text.contains(previous.text))b.setLength(Math.max(0,b.length()-previous.text.length()));
            }
            if(b.length()>0)b.append(' ');
            b.append(row.text);previous=row;
        }
        result.text=b.toString().trim();
    }
    private String portion(AccessibilityNodeInfo node,String value,Rect rect){
        if(value.length()>24000)value=value.substring(0,24000);
        if(area.contains(rect))return value;
        Rect inter=new Rect(rect);
        if(!inter.intersect(area))return "";
        if(node.getAvailableExtraData().contains(AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_KEY)){
            try{
                StringBuilder b=new StringBuilder();
                boolean located=false;
                for(int start=0;start<value.length();start+=1000){
                    int count=Math.min(1000,value.length()-start);
                    Bundle args=new Bundle();
                    args.putInt(AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_ARG_START_INDEX,start);
                    args.putInt(AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_ARG_LENGTH,count);
                    if(!node.refreshWithExtraData(AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_KEY,args))break;
                    Parcelable[] points=node.getExtras().getParcelableArray(AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_KEY);
                    if(points==null)break;
                    for(int i=0;i<Math.min(count,points.length);i++){
                        RectF p=points[i] instanceof RectF?(RectF)points[i]:null;
                        if(p!=null&&!p.isEmpty())located=true;
                        if(p!=null&&area.contains((int)p.centerX(),(int)p.centerY()))b.append(value.charAt(start+i));
                        else if(b.length()>0&&b.charAt(b.length()-1)!=' ')b.append(' ');
                    }
                }
                if(located)return b.toString();
            }catch(RuntimeException ignored){/* The host app may not implement character geometry. */}
        }
        // Some custom views supply a single text rectangle. Prefer complete words over guessed fragments.
        if(inter.width()>=rect.width()*.7f&&inter.height()>=rect.height()*.7f)return value;
        String[] lines=value.split("\\R");
        if(lines.length>1){
            StringBuilder b=new StringBuilder();
            for(int i=0;i<lines.length;i++){
                int y=rect.top+(int)((i+.5)*rect.height()/lines.length);
                if(y>=area.top&&y<area.bottom&&area.contains(rect.centerX(),y))b.append(lines[i]).append(' ');
            }
            return b.toString();
        }
        return area.contains(rect.centerX(),rect.centerY())?value:"";
    }
}
