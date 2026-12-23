package dev.focusread.app;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.graphics.*;
import android.hardware.HardwareBuffer;
import android.os.Handler;
import com.googlecode.tesseract.android.TessBaseAPI;
import java.io.*;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Optional API 34+ reader. A window capture leaves the accessibility overlay out of the image. */
final class ImageText {
    private TessBaseAPI engine;
    private int[] previous;
    private String recognized="";
    private static void installModel(Context c,File base)throws IOException{
        File data=new File(base,"tessdata");
        if(!data.isDirectory()&&!data.mkdirs())throw new IOException();
        File model=new File(data,"eng.traineddata");
        if(model.length()==4113088)return;
        File tmp=File.createTempFile("english",".tmp",data);
        try{
            try(InputStream in=c.getAssets().open("eng.traineddata");OutputStream out=new FileOutputStream(tmp)){
                byte[] buf=new byte[32768];int n;
                while((n=in.read(buf))!=-1)out.write(buf,0,n);
            }
            if(tmp.length()!=4113088||!tmp.renameTo(model))throw new IOException();
        }finally{tmp.delete();}
    }
    private void initialize(Context context)throws IOException{
        if(engine!=null)return;
        File base=new File(context.getNoBackupFilesDir(),"ocr");
        installModel(context,base);
        TessBaseAPI t=new TessBaseAPI();
        if(!t.init(base.getAbsolutePath(),"eng",TessBaseAPI.OEM_LSTM_ONLY)){
            t.recycle();throw new IOException();
        }
        t.setPageSegMode(TessBaseAPI.PageSegMode.PSM_SINGLE_BLOCK);engine=t;
    }
    void read(AccessibilityService service,Handler worker,ScreenText.Result frame,Rect area,
              BooleanSupplier valid,Consumer<ScreenText.Result> complete){
        service.takeScreenshotOfWindow(frame.windowId,r->{if(!worker.post(r))r.run();},
            new AccessibilityService.TakeScreenshotCallback(){
                @Override public void onSuccess(AccessibilityService.ScreenshotResult shot){
                    try(HardwareBuffer buffer=shot.getHardwareBuffer()){
                        if(!valid.getAsBoolean())return;
                        Bitmap wrapped=Bitmap.wrapHardwareBuffer(buffer,shot.getColorSpace());
                        if(wrapped==null)throw new IOException();
                        try{
                            Rect window=frame.window;
                            Rect region=new Rect(area);
                            if(!region.intersect(window))throw new IOException();
                            float sx=(float)wrapped.getWidth()/window.width(),sy=(float)wrapped.getHeight()/window.height();
                            int x=Math.max(0,Math.round((region.left-window.left)*sx));
                            int y=Math.max(0,Math.round((region.top-window.top)*sy));
                            int w=Math.min(wrapped.getWidth()-x,Math.round(region.width()*sx));
                            int h=Math.min(wrapped.getHeight()-y,Math.round(region.height()*sy));
                            if(w<2||h<2)throw new IOException();
                            Bitmap tile=Bitmap.createBitmap(wrapped,x,y,w,h);
                            Bitmap pixels;
                            try{pixels=tile.copy(Bitmap.Config.ARGB_8888,true);}
                            finally{if(tile!=wrapped)tile.recycle();}
                            if(pixels==null)throw new IOException();
                            try{
                                Canvas canvas=new Canvas(pixels);Paint mask=new Paint();mask.setColor(Color.WHITE);
                                for(Rect redaction:frame.redactions){
                                    canvas.drawRect((redaction.left-region.left)*sx-2,(redaction.top-region.top)*sy-2,
                                            (redaction.right-region.left)*sx+2,(redaction.bottom-region.top)*sy+2,mask);
                                }
                                if(valid.getAsBoolean())frame.text=recognize(service,pixels);
                            }finally{pixels.recycle();}
                        }finally{wrapped.recycle();}
                    }catch(Exception|LinkageError|OutOfMemoryError e){frame.error="Image text unavailable";}
                    if(valid.getAsBoolean())complete.accept(frame);
                }
                @Override public void onFailure(int code){
                    frame.error="Cannot capture this window";
                    if(valid.getAsBoolean())complete.accept(frame);
                }
            });
    }
    private String recognize(Context c,Bitmap tile)throws IOException{
        int w=tile.getWidth(),h=tile.getHeight();
        Bitmap small=Bitmap.createScaledBitmap(tile,112,96,true);
        int[] signature=new int[112*96];small.getPixels(signature,0,112,0,0,112,96);
        if(small!=tile)small.recycle();
        if(java.util.Arrays.equals(previous,signature))return recognized;
        initialize(c);
        int dark=0;for(int p:signature)if(Color.green(p)<110)dark++;
        float scale=Math.min(2.0f,Math.min(1650f/w,2050f/h));
        if(w>800||h>1200)scale=Math.min(1f,scale);
        Bitmap clean=Bitmap.createBitmap(Math.round(w*scale)+24,Math.round(h*scale)+24,Bitmap.Config.ARGB_8888);
        try{
            Canvas cv=new Canvas(clean);cv.drawColor(Color.WHITE);
            Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG);
            ColorMatrix m=new ColorMatrix();m.setSaturation(0);
            if(dark>signature.length/2)m.postConcat(new ColorMatrix(new float[]{
                -1,0,0,0,255,0,-1,0,0,255,0,0,-1,0,255,0,0,0,1,0}));
            paint.setColorFilter(new ColorMatrixColorFilter(m));
            cv.drawBitmap(tile,null,new Rect(12,12,clean.getWidth()-12,clean.getHeight()-12),paint);
            engine.setImage(clean);
            String text=engine.getUTF8Text();
            recognized=text==null||engine.meanConfidence()<25?"":text.trim();
            previous=signature;return recognized;
        }finally{engine.clear();clean.recycle();}
    }
    void dispose(){
        previous=null;recognized="";
        if(engine!=null){engine.recycle();engine=null;}
    }
}
