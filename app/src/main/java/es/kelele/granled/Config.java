package es.kelele.granled;
import android.content.*;
import android.graphics.Color;
import android.graphics.RectF;
import java.util.*;

final class Config {
    static final String[] KEYS={"T20","BULL","180","TURN","WIN","BUST","DOUBLE","TRIPLE"};
    static final String[] TITLES={"Triple 20","Diana (25 / 50)","180 puntos","Cambio de turno","Victoria / ganador","BUST (pasado)","Doble","Triple (otros)"};
    static final String[] ZONES={"Dardo 1","Dardo 2","Dardo 3","Avisos (opcional)","Marcador restante (alternativo)"};
    static final String[] EFFECTS={"Solid","Breathe","Rainbow","Chase","Fade","Colorloop","Candle","Candle Multi","Lake","Pacifica","Aurora","Fire 2012","Fire Flicker","Flow","Flow Stripe","Colorwaves","Colorful","Random Colors","Pride 2015","Plasma","Chase 2","Chase 3","Chase Rainbow","Theater","Theater Rainbow","Scan","Scan Dual","Scanner","Scanner Dual","Running","Running Dual","Meteor","Meteor Smooth","Multi Comet","Sparkle","Twinkle","Twinklefox","Solid Glitter","Fireworks Starburst","Heartbeat"};
    static final String[] EFFECT_LABELS={"Fijo","Respiración","Arcoíris","Persecución","Fundido suave","Ciclo de color","Vela","Velas múltiples","Lago tranquilo","Océano","Aurora boreal","Fuego","Llama viva","Flujo cromático","Franjas neón","Olas de color","Fiesta de colores","Colores sorpresa","Espectro dinámico","Plasma","Persecución doble","Persecución triple","Carrera arcoíris","Marquesina","Marquesina RGB","Escáner","Escáner doble","Escáner con estela","Doble estela","Onda en carrera","Ondas enfrentadas","Meteoro","Meteoro suave","Lluvia de cometas","Chispas","Destellos suaves","Estrellas","Brillo de victoria","Fuegos artificiales","Latido"};
    static final int[] DEFAULT_COL={0xffff384d,0xff25e89f,0xffffbf54,0xff489bff,0xffb779ff,0xffff384d,0xff489bff,0xff25e89f};
    static final int[] DEFAULT_FX={1,1,2,0,2,1,1,1};
    static final int[] DEFAULT_MS={1600,1800,3500,1000,4000,1800,1400,1400};
    static final String[] COLOR_NAMES={"Rojo","Verde","Ámbar","Azul","Morado","Blanco","Turquesa"};
    static final int[] COLORS={0xffff384d,0xff25e89f,0xffffbf54,0xff489bff,0xffb779ff,0xfff6f7ff,0xff5fe0cf};
    final SharedPreferences p;
    Config(Context c){p=c.getApplicationContext().getSharedPreferences("settings",0);}
    boolean ble(){return p.getBoolean("useBle",true);}
    String bleAddress(){return p.getString("bleAddress","");}
    String bleName(){return p.getString("bleName","");}
    String bleProfile(){return p.getString("bleProfile","");}
    String bleService(){return p.getString("bleService","");}
    String bleChar(){return p.getString("bleChar","");}
    String ip(){return p.getString("ip", "");}
    int brightness(){return p.getInt("brightness",45);}
    int ambient(){return p.getInt("ambient",0xfff6f7ff);}
    boolean dryRun(){return p.getBoolean("dryRun",true);}
    boolean watch(){return p.getBoolean("watchBoard",false);}
    void watch(boolean b){p.edit().putBoolean("watchBoard",b).apply();}
    boolean auto(){return p.getBoolean("auto",false);}
    void auto(boolean b){p.edit().putBoolean("auto",b).apply();}
    boolean enabled(int i){return p.getBoolean("enabled"+i,true);}
    int color(int i){return p.getInt("color"+i,DEFAULT_COL[i]);}
    int effect(int i){return p.getInt("fx"+i,DEFAULT_FX[i]);}
    int speed(int i){return p.getInt("speed"+i,80);}
    int duration(int i){return p.getInt("ms"+i,DEFAULT_MS[i]);}
    int preset(int i){return p.getInt("preset"+i,0);}
    RectF zone(int i){try{String[] a=p.getString("zone"+i,"").split(",");if(a.length!=4)return null;return new RectF(Float.parseFloat(a[0]),Float.parseFloat(a[1]),Float.parseFloat(a[2]),Float.parseFloat(a[3]));}catch(Exception e){return null;}}
    void zone(int i,RectF r){if(r==null)p.edit().remove("zone"+i).apply();else p.edit().putString("zone"+i,r.left+","+r.top+","+r.right+","+r.bottom).apply();}
    boolean slots(){return zone(0)!=null&&zone(1)!=null&&zone(2)!=null;}
    boolean ready(){return slots()||zone(4)!=null;}
    void shape(int w,int h){p.edit().putFloat("ratio",(float)w/h).apply();}
    boolean shapeMatches(int w,int h){float old=p.getFloat("ratio",0);return old==0||Math.abs((float)w/h-old)/old<0.08;}
    static int index(String event){for(int i=0;i<KEYS.length;i++)if(KEYS[i].equals(event))return i;return -1;}
    static boolean localIP(String ip){if(ip==null)return false;String[] s=ip.trim().split("\\.",-1);if(s.length!=4)return false;int[] a=new int[4];try{for(int i=0;i<4;i++){if(!s[i].matches("[0-9]{1,3}"))return false;a[i]=Integer.parseInt(s[i]);if(a[i]>255)return false;}}catch(Exception e){return false;}return a[0]==10||(a[0]==192&&a[1]==168)||(a[0]==172&&a[1]>=16&&a[1]<=31)||(a[0]==169&&a[1]==254);}
}
