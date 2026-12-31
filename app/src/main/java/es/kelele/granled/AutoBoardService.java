package es.kelele.granled;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.graphics.*;
import android.hardware.HardwareBuffer;
import android.os.*;
import android.view.accessibility.*;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.*;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import java.util.*;

/** Optional, user-enabled Android 14+ visual understanding of one named game window.
 * Never takes a whole-display screenshot, injects gestures, reads text nodes or stores frames on disk. */
public final class AutoBoardService extends AccessibilityService {
    static final String GRANDARTS="jp.luxza.GranDarts", GRANBOARD="jp.luxza.granboard";
    static volatile boolean connected=false, active=false;
    static volatile String status="Permiso automático pendiente";
    static volatile long referenceUntil=0;
    private static final int ROW=180, WIDTH=850;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Detector detector=new Detector();
    private Config cfg;
    private TextRecognizer recognizer;
    private boolean busy=false, stopped=false, priorAuto=false;
    private int window=-1, generation=0;
    private String zoneSignature="";
    private final Runnable ticker=new Runnable(){@Override public void run(){poll();if(!stopped)main.postDelayed(this,850);}};
    static boolean supported(){return Build.VERSION.SDK_INT>=34;}
    static boolean targetPackage(CharSequence p){return p!=null&&(GRANDARTS.contentEquals(p)||GRANBOARD.contentEquals(p));}
    static void requestReference(){referenceUntil=SystemClock.elapsedRealtime()+60000;}
    @Override protected void onServiceConnected(){
        super.onServiceConnected();cfg=new Config(this);stopped=false;connected=true;status="Esperando GranDarts";
        if(supported()){recognizer=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);main.removeCallbacks(ticker);main.post(ticker);}
        else status="Modo automático requiere Android 14 o posterior";
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent event){
        // On transition, invalidate queued OCR/screen results immediately; do not read event text.
        if(event!=null&&(event.getEventType()==AccessibilityEvent.TYPE_WINDOWS_CHANGED||event.getEventType()==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)){
            if(window!=-1 && currentGameWindow()!=window)resetWindow(-1);
        }
    }
    @Override public void onInterrupt(){resetWindow(-1);}
    @Override public void onDestroy(){
        stopped=true;connected=false;active=false;referenceUntil=0;generation++;main.removeCallbacks(ticker);detector.reset();
        if(recognizer!=null)recognizer.close();status="Permiso automático desactivado";
        super.onDestroy();
    }
    private int currentGameWindow(){
        try{
            KeyguardManager km=getSystemService(KeyguardManager.class);
            if(km!=null&&km.isKeyguardLocked())return -1;
            for(AccessibilityWindowInfo w:getWindows()){
                if(w.getType()!=AccessibilityWindowInfo.TYPE_APPLICATION||!w.isActive()||!w.isFocused())continue;
                AccessibilityNodeInfo root=w.getRoot();
                if(root!=null){try{if(targetPackage(root.getPackageName()))return w.getId();}finally{root.recycle();}}
            }
        }catch(Exception ignored){}
        return -1;
    }
    private void resetWindow(int id){
        if(window!=id){window=id;generation++;detector.reset();zoneSignature="";active=false;}
    }
    private void poll(){
        if(stopped||cfg==null||!supported())return;
        if(!cfg.watch()||CaptureService.running){referenceUntil=0;resetWindow(-1);active=false;status="Modo automático en pausa";return;}
        int id=currentGameWindow();resetWindow(id);
        if(id<0){active=false;status="Esperando que abras GranDarts";return;}
        active=true;
        Lights.resume(this);
        boolean wantRef=referenceUntil>SystemClock.elapsedRealtime();
        if(!wantRef)referenceUntil=0;
        boolean auto=cfg.auto();
        if(auto!=priorAuto){detector.reset();priorAuto=auto;}
        if(!wantRef&&(!cfg.ready()||!auto)){status=cfg.ready()?"GranDarts detectado · reacción en pausa":"GranDarts detectado · falta calibrar";return;}
        if(busy)return;
        final int requestGeneration=generation, requestWindow=id;
        busy=true;
        try{
            takeScreenshotOfWindow(id,getMainExecutor(),new TakeScreenshotCallback(){
                @Override public void onSuccess(ScreenshotResult result){
                    HardwareBuffer buffer=result.getHardwareBuffer();Bitmap hw=null,frame=null;
                    try{
                        if(!valid(requestGeneration,requestWindow))return;
                        hw=Bitmap.wrapHardwareBuffer(buffer,result.getColorSpace());
                        if(hw==null)return;
                        frame=hw.copy(Bitmap.Config.ARGB_8888,false);
                        if(frame==null||black(frame)){status="Ventana protegida o sin imagen";return;}
                        long now=SystemClock.elapsedRealtime();
                        if(referenceUntil>now){
                            CaptureService.snapshot=frame.copy(Bitmap.Config.ARGB_8888,false);
                            CaptureService.snapshotAt=System.currentTimeMillis();referenceUntil=0;
                            status="Referencia lista · vuelve a GranLED";
                        }
                        if(!cfg.auto()||!cfg.ready()){busy=false;return;}
                        if(!cfg.shapeMatches(frame.getWidth(),frame.getHeight())){status="Cambió el tamaño del juego: recalibra";return;}
                        Bitmap composite=combine(frame);
                        if(composite==null)return;
                        String sig=signature();
                        // The callback owns composite until completion. Release busy only when OCR is complete.
                        try{
                            recognizer.process(InputImage.fromBitmap(composite,0))
                            .addOnSuccessListener(getMainExecutor(),resultText->{
                                if(!valid(requestGeneration,requestWindow)||!cfg.auto()||!sig.equals(signature()))return;
                                if(!zoneSignature.equals(sig)){zoneSignature=sig;detector.reset();}
                                String[] text=new String[5];Arrays.fill(text,"");
                                for(Text.TextBlock block:resultText.getTextBlocks())for(Text.Line line:block.getLines()){
                                    Rect r=line.getBoundingBox();if(r==null)continue;int row=r.centerY()/ROW;
                                    if(row>=0&&row<5)text[row]=(text[row]+" "+line.getText()).trim();
                                }
                                CaptureService.reading="D1: "+clean(text[0])+" · D2: "+clean(text[1])+" · D3: "+clean(text[2])+"\nAviso: "+clean(text[3])+" · Restante: "+clean(text[4]);
                                String event=Detector.top(detector.frame(new String[]{text[0],text[1],text[2]},text[3],text[4],cfg.slots(),cfg.zone(4)!=null));
                                if(event!=null){CaptureService.lastEvent=Config.TITLES[Config.index(event)];if(!cfg.dryRun())Lights.trigger(AutoBoardService.this,event,false);}
                                status="GranDarts detectado · analizando";
                            }).addOnFailureListener(getMainExecutor(),e->{if(valid(requestGeneration,requestWindow))status="OCR: "+e.getClass().getSimpleName();})
                              .addOnCompleteListener(getMainExecutor(),t->{composite.recycle();busy=false;});
                            processing=true;
                        }catch(Exception e){composite.recycle();status="OCR no disponible";}
                    }catch(Exception e){status="Lectura no disponible: "+e.getClass().getSimpleName();}
                    finally{if(frame!=null)frame.recycle();if(hw!=null)hw.recycle();buffer.close();if(!processing)busy=false;}
                }
                private boolean processing=false;
                @Override public void onFailure(int code){
                    busy=false;
                    if(valid(requestGeneration,requestWindow))status="Ventana no capturable · código "+code;
                }
            });
        }catch(Exception e){busy=false;status="No se puede leer esta ventana";}
    }
    private boolean valid(int g,int id){return !stopped && cfg.watch()&&!CaptureService.running &&g==generation&&id==window&&currentGameWindow()==id;}
    private String signature(){StringBuilder s=new StringBuilder();for(int i=0;i<5;i++)s.append(cfg.zone(i)).append(';');return s.toString();}
    private static int clamp(int x,int a,int b){return Math.max(a,Math.min(x,b));}
    private static String clean(String s){return s.isEmpty()?"—":s.length()>28?s.substring(0,28):s;}
    private static boolean black(Bitmap b){int informative=0;for(int y=1;y<10;y++)for(int x=1;x<10;x++){int p=b.getPixel(b.getWidth()*x/10,b.getHeight()*y/10);if(Color.red(p)+Color.green(p)+Color.blue(p)>28)informative++;}return informative<2;}
    private Bitmap combine(Bitmap frame){
        Bitmap out=Bitmap.createBitmap(WIDTH,ROW*5,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(out);c.drawColor(Color.WHITE);
        Paint p=new Paint(Paint.FILTER_BITMAP_FLAG);int count=0;
        for(int i=0;i<5;i++){
            RectF z=cfg.zone(i);if(z==null)continue;
            int l=clamp(Math.round(z.left*frame.getWidth()),0,frame.getWidth()-1),t=clamp(Math.round(z.top*frame.getHeight()),0,frame.getHeight()-1),r=clamp(Math.round(z.right*frame.getWidth()),l+1,frame.getWidth()),b=clamp(Math.round(z.bottom*frame.getHeight()),t+1,frame.getHeight());
            Rect src=new Rect(l,t,r,b);float scale=Math.min((WIDTH-30f)/src.width(),(ROW-26f)/src.height());float dw=src.width()*scale,dh=src.height()*scale;
            c.drawBitmap(frame,src,new RectF(15,i*ROW+(ROW-dh)/2,15+dw,i*ROW+(ROW+dh)/2),p);count++;
        }
        if(count==0){out.recycle();return null;}return out;
    }
}
