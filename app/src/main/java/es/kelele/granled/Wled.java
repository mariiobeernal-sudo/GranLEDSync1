package es.kelele.granled;
import android.content.Context;
import android.graphics.Color;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;

final class Wled {
    private static final ScheduledExecutorService io=Executors.newSingleThreadScheduledExecutor();
    static volatile String status="Sin comprobar";
    static volatile String last="—";
    private static ScheduledFuture<?> pending;
    private static String effectIP=""; private static JSONArray effects;
    private Wled(){}
    static void cancel(){io.execute(()->{if(pending!=null)pending.cancel(false);pending=null;});}
    static void check(Context c){Config cfg=new Config(c);io.execute(()->{try{JSONObject info=new JSONObject(request(cfg.ip(),"/json/info",null));if(!info.has("ver"))throw new IOException("No parece un WLED");effects=new JSONArray(request(cfg.ip(),"/json/eff",null));effectIP=cfg.ip();status="Conectado · WLED "+info.optString("ver");}catch(Exception e){status="No conecta: "+msg(e);}});}
    static void trigger(Context c,String key,boolean manual){Config cfg=new Config(c);int i=Config.index(key);if(i<0||(!manual&&!cfg.enabled(i)))return;last=Config.TITLES[i];io.execute(()->{
        if(pending!=null)pending.cancel(false);
        try{
            if(cfg.preset(i)>0)send(cfg.ip(),new JSONObject().put("on",true).put("ps",cfg.preset(i)).put("bri",brightness(cfg)));
            else apply(cfg,cfg.color(i),effect(cfg,cfg.effect(i)),cfg.speed(i));
            status="Conectado · "+Config.TITLES[i];pending=io.schedule(()->{try{apply(cfg,cfg.ambient(),0,80);status="Conectado · ambiente";}catch(Exception e){status="Error: "+msg(e);}},cfg.duration(i),TimeUnit.MILLISECONDS);
        }catch(Exception e){status="Error: "+msg(e);}
    });}
    static void preview(Context c,int fx,int speed){Config cfg=new Config(c);io.execute(()->{
        if(pending!=null)pending.cancel(false);
        try{apply(cfg,cfg.ambient(),effect(cfg,fx),speed);status="Conectado · "+Config.EFFECT_LABELS[fx];
            pending=io.schedule(()->{try{apply(cfg,cfg.ambient(),0,80);status="Conectado · ambiente";}catch(Exception e){status="Error: "+msg(e);}},4,TimeUnit.SECONDS);
        }catch(Exception e){status="Error: "+msg(e);}
    });}
    static void ambient(Context c){Config cfg=new Config(c);io.execute(()->{if(pending!=null)pending.cancel(false);try{apply(cfg,cfg.ambient(),0,80);status="Conectado · ambiente";}catch(Exception e){status="Error: "+msg(e);}});}
    static void off(Context c){Config cfg=new Config(c);io.execute(()->{if(pending!=null)pending.cancel(false);try{send(cfg.ip(),new JSONObject().put("on",false));status="Conectado · apagado";}catch(Exception e){status="Error: "+msg(e);}});}
    private static int brightness(Config c){return Math.max(1,Math.min(255,Math.round(c.brightness()*255f/100)));}
    private static int effect(Config cfg,int fx)throws Exception {if(fx==0)return 0;if(effects==null||!effectIP.equals(cfg.ip())){effects=new JSONArray(request(cfg.ip(),"/json/eff",null));effectIP=cfg.ip();}String wanted=Config.EFFECTS[Math.max(0,Math.min(Config.EFFECTS.length-1,fx))];for(int i=0;i<effects.length();i++)if(wanted.equalsIgnoreCase(effects.optString(i)))return i;throw new IOException("Efecto no disponible en este WLED: "+wanted);}
    private static void apply(Config cfg,int color,int fx,int speed)throws Exception{
        JSONArray rgb=new JSONArray().put(Color.red(color)).put(Color.green(color)).put(Color.blue(color));
        JSONObject seg=new JSONObject().put("col",new JSONArray().put(rgb)).put("fx",fx).put("sx",speed).put("ix",128);
        send(cfg.ip(),new JSONObject().put("on",true).put("bri",brightness(cfg)).put("transition",2).put("seg",seg));
    }
    private static void send(String ip,JSONObject data)throws Exception{request(ip,"/json/state",data);}
    private static String request(String ip,String path,JSONObject body)throws Exception{
        if(!Config.localIP(ip))throw new IOException("IP privada no válida");
        HttpURLConnection conn=(HttpURLConnection)new URL("http://"+ip.trim()+path).openConnection(Proxy.NO_PROXY);
        conn.setConnectTimeout(2200);conn.setReadTimeout(2200);conn.setInstanceFollowRedirects(false);
        try{if(body!=null){conn.setRequestMethod("POST");conn.setDoOutput(true);conn.setRequestProperty("Content-Type","application/json");try(OutputStream os=conn.getOutputStream()){os.write(body.toString().getBytes(StandardCharsets.UTF_8));}}
            int code=conn.getResponseCode();if(code<200||code>=300)throw new IOException("HTTP "+code);try(InputStream in=conn.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1){out.write(b,0,n);if(out.size()>1048576)throw new IOException("Respuesta demasiado grande");}return out.toString("UTF-8");}
        }finally{conn.disconnect();}
    }
    private static String msg(Exception e){String m=e.getMessage();return m==null?e.getClass().getSimpleName():m;}
}
