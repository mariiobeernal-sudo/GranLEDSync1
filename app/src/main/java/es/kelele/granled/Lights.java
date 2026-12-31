package es.kelele.granled;
import android.content.Context;

/** Common transport for the existing OCR event detector and manual effect buttons. */
final class Lights {
    static String status(Context c){return new Config(c).ble()?BleLed.status:Wled.status;}
    static String last="—";
    static void resume(Context c){if(new Config(c).ble())BleLed.ensureSaved(c);}
    static void ambient(Context c){if(new Config(c).ble())BleLed.ambient(c);else Wled.ambient(c);}
    static void off(Context c){if(new Config(c).ble())BleLed.off(c);else Wled.off(c);}
    static void trigger(Context c,String key,boolean manual){
        Config cfg=new Config(c);int i=Config.index(key);
        if(i<0||(!manual&&!cfg.enabled(i)))return;
        last=Config.TITLES[i];
        if(cfg.ble())BleLed.effect(c,cfg.color(i),cfg.effect(i),cfg.speed(i),cfg.duration(i),last);
        else Wled.trigger(c,key,manual);
    }
    static void preview(Context c,int fx,int speed){Config cfg=new Config(c);if(cfg.ble())BleLed.effect(c,cfg.ambient(),fx,speed,4000,Config.EFFECT_LABELS[fx]);else Wled.preview(c,fx,speed);}
    private Lights(){}
}
