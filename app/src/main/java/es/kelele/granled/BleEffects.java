package es.kelele.granled;

/** Approximations for one-zone RGB strips. No pixel-level or native effect commands.
 * Updates are limited to <=4 per second. Interpolated colours; no strobe mode. */
final class BleEffects {
    static int color(int base,int fx,long elapsed,int speed){
        if(fx==0)return base;
        double period=2500-1500*Math.max(0,Math.min(255,speed))/255.0;
        double phase=(elapsed%period)/period;
        double wave=(1-Math.cos(phase*2*Math.PI))/2;
        if(fx==1||fx==3||fx==4||fx==6||fx==7||fx==11||fx==12||fx==20||fx==21||fx==23||fx==25||fx==26||fx==27||fx==28||fx==29||fx==30||fx==31||fx==32||fx==33||fx==34||fx==35||fx==36||fx==37||fx==39)
            return multiply(base,0.25+0.75*wave);
        if(fx==8||fx==9||fx==10)return mix(0xff1742c8,0xff19eaa3,wave);
        if(fx==16||fx==17||fx==18||fx==19||fx==22||fx==24||fx==38)return wheel(phase);
        return wheel(phase);
    }
    static int multiply(int c,double k){return 0xff000000|((int)(((c>>16)&255)*k)<<16)|((int)(((c>>8)&255)*k)<<8)|(int)((c&255)*k);}
    static int mix(int a,int b,double t){
        int r=(int)(((a>>16)&255)*(1-t)+((b>>16)&255)*t);
        int g=(int)(((a>>8)&255)*(1-t)+((b>>8)&255)*t);
        int v=(int)((a&255)*(1-t)+(b&255)*t);
        return 0xff000000|(r<<16)|(g<<8)|v;
    }
    static int wheel(double p){
        int[] colors={0xffff0040,0xffffae00,0xff18ed41,0xff00cfff,0xff7233ff,0xffff42aa,0xffff0040};
        double x=p*6; int i=Math.max(0,Math.min(5,(int)x));return mix(colors[i],colors[i+1],x-i);
    }
    private BleEffects(){}
}
