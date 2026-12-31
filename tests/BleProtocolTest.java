package es.kelele.granled;

import java.util.Arrays;
import java.util.Objects;

public final class BleProtocolTest {
    static void same(Object a,Object b){if(!Objects.equals(a,b))throw new AssertionError(a+" != "+b);}
    static void packet(byte[] actual,int... expected){
        if(!Arrays.equals(actual,BleProfiles.bytes(expected)))throw new AssertionError(Arrays.toString(actual));
    }
    public static void main(String[] args){
        using(BleProfiles.Profile.ELK,"fff0","fff3");
        using(BleProfiles.Profile.LEDBLE,"ffe5","ffe9");
        using(BleProfiles.Profile.BJ,"ee00","ee01");
        using(BleProfiles.Profile.MAGIC,"ffe0","ffe1");
        same(false,BleProfiles.Profile.ELK.supports(BleProfiles.uuid("180d"),BleProfiles.uuid("fff3")));
        packet(BleProfiles.Profile.ELK.rgb(10,20,30),0x7e,0x07,0x05,0x03,10,20,30,0x10,0xef);
        packet(BleProfiles.Profile.LEDBLE.rgb(1,2,3),0x7e,0,0x05,0x03,1,2,3,0,0xef);
        packet(BleProfiles.Profile.BJ.rgb(255,1,0),0x69,0x96,0x05,0x02,255,1,0);
        packet(BleProfiles.Profile.MAGIC.rgb(1,2,3),0x56,1,2,3,0,0xf0,0xaa);
        packet(BleProfiles.Profile.MAGIC.power(false),0xcc,0x24,0x33);
        packet(BleProfiles.Profile.BJ.power(true),0x69,0x96,0x02,0x01,1);
        same(12,BleProfiles.Profile.values().length);
        using(BleProfiles.Profile.LOTUS,"fff0","fff3");
        using(BleProfiles.Profile.ELK_BLEDOB,"fff0","fff3");
        using(BleProfiles.Profile.ELK_CLASSIC,"fff0","fff3");
        using(BleProfiles.Profile.MELK_OX,"fff0","fff3");
        using(BleProfiles.Profile.MAGIC,"ffd5","ffd9");
        using(BleProfiles.Profile.MAGIC,"ffe5","ffe9");
        using(BleProfiles.Profile.LEDBLE,"ffe0","ffe1");
        using(BleProfiles.Profile.DAYBETTER,"e031","a031");
        using(BleProfiles.Profile.KEEPSMILE,"afd0","afd1");
        same(true,BleProfiles.Profile.GOVEE_02.supports(BleProfiles.GOVEE_SERVICE,BleProfiles.GOVEE_WRITE));
        same(true,BleProfiles.Profile.GOVEE_0D.supports(BleProfiles.GOVEE_SERVICE,BleProfiles.GOVEE_WRITE));
        same(false,BleProfiles.Profile.GOVEE_02.supports(BleProfiles.uuid("fff0"),BleProfiles.GOVEE_WRITE));
        packet(BleProfiles.Profile.LOTUS.power(true),0x7e,0x04,0x04,1,0,1,0xff,0,0xef);
        packet(BleProfiles.Profile.ELK_BLEDOB.rgb(255,0,0),0x7e,7,5,3,255,0,0,10,0xef);
        packet(BleProfiles.Profile.ELK_CLASSIC.power(true),0x7e,0,4,0xf0,0,1,0xff,0,0xef);
        packet(BleProfiles.Profile.DAYBETTER.rgb(255,0,0),0xa0,0x15,0x06,0xff,0,0,0x25,0xc0);
        packet(BleProfiles.Profile.KEEPSMILE.power(false),0x5b,0x0f,0,0xb5);
        packet(BleProfiles.Profile.KEEPSMILE.rgb(1,2,3),0x5a,0,1,1,2,3,0,100,0,0xa5);
        for(BleProfiles.Profile p: new BleProfiles.Profile[]{BleProfiles.Profile.GOVEE_02,BleProfiles.Profile.GOVEE_0D}){
            byte[] b=p.rgb(255,12,23);same(20,b.length);int xor=0;
            for(byte v:b)xor^=v&255;
            same(0,xor);same(0x33,b[0]&255);same(5,b[1]&255);
        }
        same(true,BleProfiles.Profile.MELK_OX.rank("MELK-OA10")>BleProfiles.Profile.ELK.rank("MELK-OA10"));
        same(128,BleProfiles.scale(255,50));same(0,BleProfiles.scale(100,-10));same(0xff800000,BleProfiles.rgb(0xffff0000,50));
        same(0xff553322,BleEffects.color(0xff553322,0,1000,255));
        for(int effect=0;effect<40;effect++)for(int t=0;t<5000;t+=250){
            int rgb=BleEffects.color(0xff36a4ff,effect,t,80);
            same(255,(rgb>>>24));
        }
        same("DOUBLE",Detector.shotEvent("D20",40));same("DOUBLE",Detector.shotEvent("40 D20",40));
        same("TRIPLE",Detector.shotEvent("T10",30));same("TRIPLE",Detector.shotEvent("57",57));
        same(null,Detector.shotEvent("40",40));same(null,Detector.shotEvent("30",30));same("T20",Detector.shotEvent("60",60));
        Detector d=new Detector();
        for(int i=0;i<2;i++)d.frame(new String[]{"-","-","-"},"","",true,false);
        d.frame(new String[]{"D20","-","-"},"","",true,false);
        same("DOUBLE",Detector.top(d.frame(new String[]{"D20","-","-"},"","",true,false)));
        System.out.println("Perfiles, paquetes, efectos RGB y detección doble/triple: pruebas superadas.");
    }
    static void using(BleProfiles.Profile p,String service,String charId){
        same(true,p.supports(BleProfiles.uuid(service),BleProfiles.uuid(charId)));
        same(false,p.supports(BleProfiles.uuid(service),BleProfiles.uuid("2a00")));
    }
}
