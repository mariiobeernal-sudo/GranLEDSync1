package es.kelele.granled;

import java.util.Locale;
import java.util.UUID;

/**
 * Independent implementation of documented and experimental BLE RGB command
 * families. Candidates are constrained by their writable GATT interfaces.
 * A successful write is not evidence that the controller applied the command.
 */
final class BleProfiles {
    private static final String BASE="-0000-1000-8000-00805f9b34fb";
    static UUID uuid(String id){return UUID.fromString("0000"+id+BASE);}
    static final UUID GOVEE_SERVICE=UUID.fromString("00010203-0405-0607-0809-0a0b0c0d1910");
    static final UUID GOVEE_WRITE=UUID.fromString("00010203-0405-0607-0809-0a0b0c0d2b11");
    static boolean pair(UUID s,UUID c,String service,String characteristic){return uuid(service).equals(s)&&uuid(characteristic).equals(c);}
    static boolean elkPair(UUID s,UUID c){return pair(s,c,"fff0","fff3")||pair(s,c,"fff0","fff0")||pair(s,c,"ffe5","ffe9");}
    static boolean ledBlePair(UUID s,UUID c){return elkPair(s,c)||pair(s,c,"ffe0","ffe1");}
    enum Profile {
        ELK("ELK-BLEDOM · 7E 07/10"),
        LOTUS("Lotus Lantern · 7E 07/10 (ON 01)"),
        ELK_BLEDOB("ELK-BLEDOB · 7E 07/0A"),
        ELK_CLASSIC("ELK-BLEDOM clásico · 7E 00/F0"),
        LEDBLE("LED BLE / MELK genérico · 7E 00/01"),
        MELK_OX("MELK-Ox · 7E 00/04"),
        BJ("BJ_LED · 69 96"),
        MAGIC("Triones / Magic Blue / Zengge · 56"),
        DAYBETTER("DAYBETTER · A0 + CRC16"),
        KEEPSMILE("KeepSmile KS03~ · 5A"),
        GOVEE_02("Govee RGB · 33 05 02"),
        GOVEE_0D("Govee RGB nueva · 33 05 0D");
        final String label; Profile(String label){this.label=label;}
        boolean supports(UUID s,UUID c){
            switch(this){
                case ELK: case LOTUS: case ELK_BLEDOB: case ELK_CLASSIC: case MELK_OX: return elkPair(s,c);
                case LEDBLE: return ledBlePair(s,c);
                case BJ: return uuid("ee01").equals(c);
                case MAGIC: return pair(s,c,"ffd5","ffd9")||pair(s,c,"ffe5","ffe9")||pair(s,c,"ffe0","ffe1");
                case DAYBETTER: return pair(s,c,"e031","a031");
                case KEEPSMILE: return pair(s,c,"afd0","afd1");
                case GOVEE_02: case GOVEE_0D: return GOVEE_SERVICE.equals(s)&&GOVEE_WRITE.equals(c);
                default: return false;
            }
        }
        // Name only sorts candidates: it can never authorize a connection or a write.
        int rank(String name){
            String n=name==null?"":name.toUpperCase(Locale.ROOT);
            switch(this){
                case ELK_BLEDOB:return n.startsWith("ELK-BLEDOB")?100:10;
                case ELK_CLASSIC:return n.startsWith("ELK-BLEDOM")?95:20;
                case ELK:return n.startsWith("ELK")||n.startsWith("MELK")?80:30;
                case LOTUS:return n.contains("LOTUS")?95:n.startsWith("ELK")?75:30;
                case LEDBLE:return n.startsWith("LEDBLE")||n.startsWith("MELK")||n.startsWith("LED-")?95:25;
                case MELK_OX:return n.startsWith("MELK-O")?100:n.startsWith("MELK")?90:15;
                case BJ:return n.startsWith("BJ")?100:50;
                case MAGIC:return n.startsWith("TRIONES")||n.startsWith("LEDBLUE")||n.contains("MAGIC")||n.contains("QHM")||n.contains("DREAM")?100:50;
                case DAYBETTER:return n.toUpperCase(Locale.ROOT).contains("DAYBETTER")?100:50;
                case KEEPSMILE:return n.startsWith("KS03~")?100:50;
                case GOVEE_02:return 80;
                case GOVEE_0D:return 75;
                default:return 0;
            }
        }
        byte[] rgb(int r,int g,int b){
            switch(this){
                case ELK:case LOTUS:return bytes(0x7e,0x07,0x05,0x03,r,g,b,0x10,0xef);
                case ELK_BLEDOB:return bytes(0x7e,0x07,0x05,0x03,r,g,b,0x0a,0xef);
                case ELK_CLASSIC:case LEDBLE:case MELK_OX:return bytes(0x7e,0,0x05,0x03,r,g,b,0,0xef);
                case BJ:return bytes(0x69,0x96,0x05,0x02,r,g,b);
                case MAGIC:return bytes(0x56,r,g,b,0,0xf0,0xaa);
                case DAYBETTER:return daybetter(0x15,r,g,b);
                case KEEPSMILE:return bytes(0x5a,0,1,r,g,b,0,100,0,0xa5);
                case GOVEE_02:return govee(0x33,0x05,0x02,r,g,b);
                case GOVEE_0D:return govee(0x33,0x05,0x0d,r,g,b,0,0,0,0,0);
                default:throw new IllegalStateException("Perfil no implementado");
            }
        }
        byte[] power(boolean on){
            switch(this){
                case ELK:case MELK_OX:return bytes(0x7e,0x04,0x04,on?0xf0:0,0,on?1:0,0xff,0,0xef);
                case LOTUS:return bytes(0x7e,0x04,0x04,on?1:0,0,on?1:0,0xff,0,0xef);
                case ELK_BLEDOB:return bytes(0x7e,0x07,0x04,on?0xff:0,0,on?1:0,2,1,0xef);
                case ELK_CLASSIC:return bytes(0x7e,0x00,0x04,on?0xf0:0,0,on?1:0,0xff,0,0xef);
                case LEDBLE:return bytes(0x7e,0,0x04,on?1:0,0,0,on?0:0xff,0,0xef);
                case BJ:return bytes(0x69,0x96,0x02,0x01,on?1:0);
                case MAGIC:return bytes(0xcc,on?0x23:0x24,0x33);
                case DAYBETTER:return daybetter(0x11,on?1:0);
                case KEEPSMILE:return bytes(0x5b,on?0xf0:0x0f,0,0xb5);
                case GOVEE_02:case GOVEE_0D:return govee(0x33,0x01,on?1:0);
                default:throw new IllegalStateException("Perfil no implementado");
            }
        }
    }
    static String knownUnimplemented(UUID c){
        if(uuid("ff01").equals(c))return "LEDnetWF / IOTWF: requiere identificar firmware y protocolo de notificaciones";
        if(c.toString().startsWith("0000ac5"))return "iStrip+: dialecto específico pendiente";
        return "";
    }
    static byte[] govee(int... values){
        if(values.length>19)throw new IllegalArgumentException("Payload");
        byte[] b=new byte[20];int xor=0;
        for(int i=0;i<values.length;i++){b[i]=(byte)values[i];xor^=values[i]&255;}
        b[19]=(byte)xor;return b;
    }
    static byte[] daybetter(int command,int... payload){
        byte[] b=new byte[5+payload.length];
        b[0]=(byte)0xa0;b[1]=(byte)command;b[2]=(byte)(payload.length+3);
        for(int i=0;i<payload.length;i++)b[i+3]=(byte)payload[i];
        int crc=0xffff;for(int i=0;i<b.length-2;i++){
            crc^=b[i]&255;for(int bit=0;bit<8;bit++)crc=((crc&1)!=0)?(crc>>>1)^0xa001:crc>>>1;
        }
        b[b.length-2]=(byte)crc;b[b.length-1]=(byte)(crc>>>8);return b;
    }
    static byte[] bytes(int... v){byte[] b=new byte[v.length];for(int i=0;i<v.length;i++)b[i]=(byte)(v[i]&255);return b;}
    static int scale(int value,int brightness){return Math.max(0,Math.min(255,Math.round(value*Math.max(0,Math.min(100,brightness))/100f)));}
    static int rgb(int color,int brightness){
        return 0xff000000|(scale((color>>16)&255,brightness)<<16)|(scale((color>>8)&255,brightness)<<8)|scale(color&255,brightness);
    }
    private BleProfiles(){}
}
