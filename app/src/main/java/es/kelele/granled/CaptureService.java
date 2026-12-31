package es.kelele.granled;
import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.graphics.*;
import android.hardware.display.*;
import android.media.*;
import android.media.projection.*;
import android.os.*;
import android.util.DisplayMetrics;
import android.view.WindowManager;
import android.widget.Toast;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.*;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import java.nio.ByteBuffer;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

public final class CaptureService extends Service {
    static final String STOP="es.kelele.granled.STOP", SNAP="es.kelele.granled.SNAPSHOT";
    static volatile boolean running=false, visible=true;
    static volatile String status="Captura detenida", reading="—", lastEvent="—";
    static volatile Bitmap snapshot;
    static volatile long snapshotAt=0;
    private MediaProjection projection; private VirtualDisplay display; private ImageReader reader;
    private HandlerThread thread; private Handler worker; private final Handler main=new Handler(Looper.getMainLooper());
    private final AtomicBoolean busy=new AtomicBoolean(false); private TextRecognizer recognizer;
    private final Detector detector=new Detector(); private Config cfg;
    private volatile long requestSnapshot=0, lastFrame=0;
    private volatile boolean ended=false, priorAuto=false;
    private volatile String zoneSignature="";
    private int density=320;
    private final MediaProjection.Callback callback=new MediaProjection.Callback(){
        @Override public void onStop(){stopSelf();}
        @Override public void onCapturedContentResize(int width,int height){if(worker!=null)worker.post(()->resize(width,height));}
        @Override public void onCapturedContentVisibilityChanged(boolean v){visible=v;}
    };
    @Override public IBinder onBind(Intent intent){return null;}
    @Override public void onCreate(){super.onCreate();cfg=new Config(this);thread=new HandlerThread("GranLED captura");thread.start();worker=new Handler(thread.getLooper());NotificationManager nm=getSystemService(NotificationManager.class);nm.createNotificationChannel(new NotificationChannel("sync","Sincronización GranLED",NotificationManager.IMPORTANCE_LOW));}
    private Notification notification(){
        Intent open=new Intent(this,MainActivity.class);open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pi=PendingIntent.getActivity(this,1,open,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent snap=PendingIntent.getService(this,2,new Intent(this,CaptureService.class).setAction(SNAP),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent stop=PendingIntent.getService(this,3,new Intent(this,CaptureService.class).setAction(STOP),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this,"sync").setSmallIcon(android.R.drawable.ic_menu_camera).setContentTitle("GranLED Sync · captura activa").setContentText("Solo análisis local. Detén cuando termines.").setOngoing(true).setContentIntent(pi).addAction(new Notification.Action.Builder(null,"Referencia",snap).build()).addAction(new Notification.Action.Builder(null,"Detener",stop).build()).build();
    }
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        if(intent==null){stopSelf();return START_NOT_STICKY;}
        if(STOP.equals(intent.getAction())){stopSelf();return START_NOT_STICKY;}
        if(SNAP.equals(intent.getAction())){if(running){requestSnapshot=SystemClock.elapsedRealtime()+intent.getLongExtra("delay",2500);status="Guardando referencia programada…";}return START_NOT_STICKY;}
        if(running)return START_NOT_STICKY;
        Intent data=Build.VERSION.SDK_INT>=33?intent.getParcelableExtra("data",Intent.class):intent.getParcelableExtra("data");
        if(data==null){stopSelf();return START_NOT_STICKY;}
        try{
            startForeground(23,notification(),ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
            MediaProjectionManager manager=getSystemService(MediaProjectionManager.class);projection=manager.getMediaProjection(intent.getIntExtra("result",Activity.RESULT_CANCELED),data);
            if(projection==null)throw new IllegalStateException("Sin permiso de captura");
            projection.registerCallback(callback,main);
            WindowManager wm=getSystemService(WindowManager.class);Rect bounds=Build.VERSION.SDK_INT>=30?wm.getMaximumWindowMetrics().getBounds():new Rect(0,0,getResources().getDisplayMetrics().widthPixels,getResources().getDisplayMetrics().heightPixels);
            density=getResources().getDisplayMetrics().densityDpi;
            recognizer=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
            makeReader(bounds.width(),bounds.height());
            display=projection.createVirtualDisplay("GranLED",reader.getWidth(),reader.getHeight(),density,DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,reader.getSurface(),null,worker);
            running=true;visible=true;ended=false;status="Captura activa · esperando partida";
        }catch(Exception e){status="No se pudo iniciar: "+e.getClass().getSimpleName();stopSelf();}
        return START_NOT_STICKY;
    }
    private void makeReader(int w,int h){
        float scale=Math.min(1f,1400f/Math.max(w,h));int ww=Math.max(16,Math.round(w*scale)),hh=Math.max(16,Math.round(h*scale));
        reader=ImageReader.newInstance(ww,hh,PixelFormat.RGBA_8888,2);reader.setOnImageAvailableListener(this::onFrame,worker);
    }
    private void resize(int w,int h){if(ended||display==null||w<16||h<16)return;try{ImageReader old=reader;makeReader(w,h);display.resize(reader.getWidth(),reader.getHeight(),density);display.setSurface(reader.getSurface());if(old!=null)old.close();lastFrame=0;detector.reset();}catch(Exception e){status="Tamaño de captura no disponible";}}
    private void onFrame(ImageReader source){
        Image im=null;Bitmap frame=null;
        try{
            im=source.acquireLatestImage();if(im==null||ended)return;
            long now=SystemClock.elapsedRealtime();boolean capture=requestSnapshot>0&&now>=requestSnapshot;
            boolean auto=cfg.auto();if(auto!=priorAuto){detector.reset();priorAuto=auto;}
            if(!capture&&(!auto||!visible||busy.get()||now-lastFrame<450))return;
            if(!capture&&!cfg.ready()){status="Falta calibrar las zonas";return;}
            if(!capture&&!cfg.shapeMatches(im.getWidth(),im.getHeight())){status="La orientación cambió: recalibra";return;}
            Image.Plane plane=im.getPlanes()[0];int w=im.getWidth(),h=im.getHeight();int padded=plane.getRowStride()/plane.getPixelStride();ByteBuffer buf=plane.getBuffer();
            Bitmap tmp=Bitmap.createBitmap(padded,h,Bitmap.Config.ARGB_8888);tmp.copyPixelsFromBuffer(buf);frame=Bitmap.createBitmap(tmp,0,0,w,h);if(tmp!=frame)tmp.recycle();
            if(isBlack(frame)){status="Pantalla no visible o protegida";return;}
            if(capture){snapshot=frame.copy(Bitmap.Config.ARGB_8888,false);snapshotAt=System.currentTimeMillis();requestSnapshot=0;status="Referencia lista · vuelve a GranLED";main.post(()->{try{Toast.makeText(this,"Referencia capturada",Toast.LENGTH_SHORT).show();}catch(Exception ignored){}});}
            if(!auto||!visible||!cfg.ready()||!cfg.shapeMatches(w,h)||!busy.compareAndSet(false,true))return;
            lastFrame=now;
            Bitmap composite=combine(frame);
            if(composite==null){busy.set(false);return;}
            String signature=signature();
            recognizer.process(InputImage.fromBitmap(composite,0)).addOnSuccessListener(result->{
                String[] text=new String[5];Arrays.fill(text,"");
                for(Text.TextBlock block:result.getTextBlocks())for(Text.Line line:block.getLines()){
                    Rect r=line.getBoundingBox();if(r==null)continue;int row=r.centerY()/ROW;
                    if(row>=0&&row<5)text[row]=(text[row]+" "+line.getText()).trim();
                }
                worker.post(()->{
                    if(!ended&&cfg.auto()&&signature.equals(signature())){
                        if(!zoneSignature.equals(signature)){zoneSignature=signature;detector.reset();}
                        reading="D1: "+clean(text[0])+" · D2: "+clean(text[1])+" · D3: "+clean(text[2])+"\nAviso: "+clean(text[3])+" · Restante: "+clean(text[4]);
                        Lights.resume(this);
                        String event=Detector.top(detector.frame(new String[]{text[0],text[1],text[2]},text[3],text[4],cfg.slots(),cfg.zone(4)!=null));
                        if(event!=null){lastEvent=Config.TITLES[Config.index(event)];if(!cfg.dryRun())Lights.trigger(this,event,false);}
                        status="Analizando · "+(cfg.slots()?"3 dardos":"marcador alternativo");
                    }
                });
            }).addOnFailureListener(e->status="OCR: "+e.getClass().getSimpleName()).addOnCompleteListener(t->{composite.recycle();busy.set(false);});
        }catch(Exception e){status="Captura: "+e.getClass().getSimpleName();busy.set(false);}finally{if(frame!=null)frame.recycle();if(im!=null)im.close();}
    }
    private static String clean(String s){return s.isEmpty()?"—":s.length()>28?s.substring(0,28):s;}
    private static boolean isBlack(Bitmap b){int informative=0;for(int y=1;y<10;y++)for(int x=1;x<10;x++){int p=b.getPixel(b.getWidth()*x/10,b.getHeight()*y/10);if(Color.red(p)+Color.green(p)+Color.blue(p)>28)informative++;}return informative<2;}
    static final int ROW=180, WIDTH=850;
    private Bitmap combine(Bitmap frame){Bitmap out=Bitmap.createBitmap(WIDTH,ROW*5,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(out);c.drawColor(Color.WHITE);Paint p=new Paint(Paint.FILTER_BITMAP_FLAG);int count=0;
        for(int i=0;i<5;i++){RectF z=cfg.zone(i);if(z==null)continue;int l=clamp(Math.round(z.left*frame.getWidth()),0,frame.getWidth()-1),t=clamp(Math.round(z.top*frame.getHeight()),0,frame.getHeight()-1),r=clamp(Math.round(z.right*frame.getWidth()),l+1,frame.getWidth()),b=clamp(Math.round(z.bottom*frame.getHeight()),t+1,frame.getHeight());Rect src=new Rect(l,t,r,b);float scale=Math.min((WIDTH-30f)/src.width(),(ROW-26f)/src.height());float dw=src.width()*scale,dh=src.height()*scale;RectF dst=new RectF(15,i*ROW+(ROW-dh)/2,15+dw,i*ROW+(ROW+dh)/2);c.drawBitmap(frame,src,dst,p);count++;}
        if(count==0){out.recycle();return null;}return out;
    }
    private String signature(){StringBuilder s=new StringBuilder();for(int i=0;i<5;i++)s.append(cfg.zone(i)).append(';');return s.toString();}
    private static int clamp(int x,int a,int b){return Math.max(a,Math.min(x,b));}
    @Override public void onDestroy(){ended=true;running=false;cfg.auto(false);visible=false;status="Captura detenida";snapshot=null;snapshotAt=0;reading="—";
        if(display!=null)display.release();if(reader!=null)reader.close();if(projection!=null){try{projection.unregisterCallback(callback);projection.stop();}catch(Exception ignored){}}if(recognizer!=null)recognizer.close();if(thread!=null)thread.quitSafely();stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();}
}
