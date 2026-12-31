package es.kelele.granled;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;

public final class MainActivity extends Activity {
    private static final int BG=0xff100c25,CARD=0xff241640,SURFACE=0xff382251,INK=0xfff7f8ff,
            MUTED=0xffd2c8f1,MINT=0xff48ffd1,WARM=0xffffd15c,PURPLE=0xffd59aff,
            BLUE=0xff59c9ff,PINK=0xffff64bd,BORDER=0xff553673;
    private static final int REQ_CAPTURE=100,REQ_PICK=101,REQ_BLE=102,REQ_ENABLE_BT=103;
    private Config cfg;
    private LinearLayout root,body,nav;
    private final ScrollView[] pages=new ScrollView[3];
    private final TextView[] tabs=new TextView[3];
    private FrameLayout content;
    private LinearLayout calibrationCard;
    private int page=0;
    private TextView captureState,wledState,lastRead,lastEvent,zoneState,brightnessValue,homeConnection,homeMode,homeCalibration;
    private TextView captureBadge,modeTitle;
    private Button startButton,stopButton;
    private EditText ip;
    private LinearLayout blePanel,wifiPanel,alexaPanel;
    private TextView bleDescription,profileDescription;
    private Button devicesButton,profilesButton,confirmButton,nextProfileButton;
    private BleLed.Choice selectedProfile;
    private boolean initialScanPending=false;
    private Switch auto,dry;
    private boolean updating=false;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final Runnable ticker=new Runnable(){public void run(){refresh();ui.postDelayed(this,450);}};

    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        cfg=new Config(this);
        if(!CaptureService.running&&!cfg.watch())cfg.auto(false);
        if(b!=null)page=b.getInt("page",0);
        build();
    }
    @Override protected void onResume(){super.onResume();ui.removeCallbacks(ticker);ui.post(ticker);Lights.resume(this);}
    @Override protected void onPause(){super.onPause();ui.removeCallbacks(ticker);}
    @Override protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);b.putInt("page",page);}
    private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private GradientDrawable rounded(int c,float r){GradientDrawable d=new GradientDrawable();d.setColor(c);d.setCornerRadius(dp(r));return d;}
    private GradientDrawable outlined(int c,float r,int line){GradientDrawable d=rounded(c,r);d.setStroke(dp(1),line);return d;}
    private GradientDrawable gradient(int start,int end,float radius){GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{start,end});d.setCornerRadius(dp(radius));return d;}
    private RippleDrawable ripple(int color,int ink,float radius){return new RippleDrawable(ColorStateList.valueOf(ink),rounded(color,radius),null);}
    private LinearLayout col(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private TextView text(String s,float size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);
        t.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));
        t.setLineSpacing(dp(2),1);return t;
    }
    private void add(LinearLayout p,View v,int gap){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(gap);p.addView(v,lp);}
    private void weighted(LinearLayout p,View v,float weight,int gap){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,weight);
        if(p.getChildCount()>0)lp.leftMargin=dp(gap);p.addView(v,lp);
    }
    private void pad(View v,int horizontal,int vertical){v.setPadding(dp(horizontal),dp(vertical),dp(horizontal),dp(vertical));}
    private Button button(String label,int color,int foreground,Runnable action){
        Button b=new Button(this);b.setText(label);b.setAllCaps(false);b.setTextSize(14);
        b.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));b.setTextColor(foreground);
        b.setBackground(ripple(color,0x33ffffff,14));b.setMinHeight(dp(50));b.setMinimumHeight(dp(50));
        b.setPadding(dp(12),dp(11),dp(12),dp(11));b.setOnClickListener(v->action.run());return b;
    }
    private Button btn(String label,boolean primary,Runnable action){return button(label,primary?MINT:SURFACE,primary?BG:INK,action);}
    private LinearLayout card(String title,int accent){
        LinearLayout c=col();pad(c,16,16);c.setBackground(outlined(CARD,22,BORDER));
        if(title!=null){TextView t=text(title,18,accent,true);add(c,t,0);}
        add(body,c,14);return c;
    }
    private TextView pill(String title,int foreground,int background){TextView t=text(title,12,foreground,true);pad(t,10,6);t.setBackground(rounded(background,30));return t;}
    private void sectionTitle(String title,String description){
        add(body,text(title,26,INK,true),0);
        if(description!=null)add(body,text(description,14,MUTED,false),5);
    }
    private void divider(LinearLayout parent){View line=new View(this);line.setBackgroundColor(BORDER);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(1));p.topMargin=dp(12);p.bottomMargin=dp(12);parent.addView(line,p);}
    private void label(LinearLayout parent,String text){add(parent,text(text,13,MUTED,true),10);}
    private EditText field(String hint,int type){
        EditText e=new EditText(this);e.setSingleLine(true);e.setTextColor(INK);e.setHintTextColor(MUTED);
        e.setTextSize(16);e.setInputType(type);e.setHint(hint);e.setBackground(outlined(BG,13,BORDER));
        e.setMinHeight(dp(52));pad(e,14,10);return e;
    }
    private void watch(EditText e,java.util.function.Consumer<String> fn){
        e.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int count,int after){}
            public void onTextChanged(CharSequence s,int st,int before,int count){fn.accept(s.toString());}
            public void afterTextChanged(Editable e){}});
    }
    private Switch toggle(boolean checked,String description){
        Switch sw=new Switch(this);sw.setChecked(checked);sw.setContentDescription(description);
        sw.setThumbTintList(new ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{MINT,MUTED}));
        sw.setTrackTintList(new ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{0xff087e72,0xff634578}));
        sw.setMinHeight(dp(48));return sw;
    }
    private LinearLayout toggleRow(String title,String subtitle,Switch sw){
        LinearLayout a=row();LinearLayout names=col();add(names,text(title,16,INK,true),0);
        if(subtitle!=null)add(names,text(subtitle,12,MUTED,false),3);
        weighted(a,names,1,0);a.addView(sw);a.setMinimumHeight(dp(54));
        a.setOnClickListener(v->sw.setChecked(!sw.isChecked()));return a;
    }
    private interface Progress{void set(int p);}
    private SeekBar slider(int min,int max,int value,int color,Progress onChange){
        SeekBar s=new SeekBar(this);s.setMax(max);s.setMin(min);s.setProgress(Math.max(min,Math.min(max,value)));
        s.setProgressTintList(ColorStateList.valueOf(color));s.setThumbTintList(ColorStateList.valueOf(color));
        s.setProgressBackgroundTintList(ColorStateList.valueOf(0xff634578));s.setMinimumHeight(dp(44));
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar bar,int progress,boolean user){if(user)onChange.set(progress);}
            public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}});
        return s;
    }

    private void build(){
        root=col();root.setBackgroundColor(BG);setContentView(root);
        root.setOnApplyWindowInsetsListener((v,i)->{android.graphics.Insets in=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(in.left,in.top,in.right,in.bottom);return i;});
        LinearLayout header=row();pad(header,20,12);
        ImageView logo=new ImageView(this);logo.setImageResource(es.kelele.granled.R.drawable.ic_logo);
        header.addView(logo,new LinearLayout.LayoutParams(dp(46),dp(46)));
        LinearLayout name=col();name.setPadding(dp(11),0,0,0);
        add(name,text("GranLED Sync",23,INK,true),0);
        add(name,text("GranBoard · BLE 0.6 beta",12,MUTED,false),2);weighted(header,name,1,0);
        TextView help=pill("  ?  ",PURPLE,SURFACE);help.setContentDescription("Ayuda y privacidad");
        help.setMinHeight(dp(44));help.setGravity(Gravity.CENTER);help.setOnClickListener(v->help());

        header.addView(help);root.addView(header,new LinearLayout.LayoutParams(-1,-2));
        content=new FrameLayout(this);root.addView(content,new LinearLayout.LayoutParams(-1,0,1));
        for(int i=0;i<pages.length;i++){
            ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setClipToPadding(false);
            scroll.setVerticalScrollBarEnabled(false);
            body=col();body.setPadding(dp(18),dp(12),dp(18),dp(22));scroll.addView(body,new ScrollView.LayoutParams(-1,-2));
            pages[i]=scroll;content.addView(scroll,new FrameLayout.LayoutParams(-1,-1));
            if(i==0)home();else if(i==1)lights();else effects();
        }
        nav=row();nav.setBackground(outlined(0xff1d1136,0,BORDER));pad(nav,12,8);
        String[] names={"Inicio","Luces","Efectos"};String[] icons={"⌂","☀","✦"};
        for(int i=0;i<3;i++){final int target=i;TextView t=text(icons[i]+"\n"+names[i],14,MUTED,true);
            t.setGravity(Gravity.CENTER);t.setMinHeight(dp(62));pad(t,6,6);t.setContentDescription(names[i]);t.setOnClickListener(v->showPage(target));
            tabs[i]=t;weighted(nav,t,1,5);}
        root.addView(nav,new LinearLayout.LayoutParams(-1,-2));showPage(page);refresh();
    }
    private void showPage(int n){
        page=Math.max(0,Math.min(2,n));for(int i=0;i<pages.length;i++){
            boolean active=page==i;pages[i].setVisibility(active?View.VISIBLE:View.GONE);
            tabs[i].setTextColor(active?MINT:MUTED);tabs[i].setBackground(rounded(active?0xff513079:0xff1d1136,16));tabs[i].setSelected(active);
        }
        root.clearFocus();
        if(root.getWindowToken()!=null)((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(root.getWindowToken(),0);
    }
    private void home(){
        sectionTitle("Tu partida","Controla la sincronización desde aquí.");
        LinearLayout hero=col();pad(hero,18,18);hero.setBackground(gradient(0xff282d82,0xffa11d81,24));add(body,hero,16);
        LinearLayout first=row();
        captureBadge=pill("●  Detenida",WARM,0xff42266c);first.addView(captureBadge);
        TextView mark=text("◎",26,MINT,true);LinearLayout.LayoutParams ml=new LinearLayout.LayoutParams(0,-2,1);mark.setGravity(Gravity.RIGHT);first.addView(mark,ml);
        add(hero,first,0);modeTitle=text("Sincronización",27,INK,true);add(hero,modeTitle,11);
        captureState=text(CaptureService.status,14,MUTED,false);add(hero,captureState,4);
        LinearLayout controls=row();startButton=btn("⚡  Activar automático",true,this::prepareAuto);
        stopButton=button("■  Pausar",0xff8a255b,0xffffbfce,this::stopCapture);
        weighted(controls,startButton,1.35f,0);weighted(controls,stopButton,1,8);add(hero,controls,16);
        add(hero,text("Reconoce GranDarts al abrirlo tras tu permiso. El Bluetooth se usa solo para las luces.",12,0xffd0d5ed,false),10);
        add(hero,btn("Captura manual (alternativa)",false,this::startCapture),8);

        LinearLayout summary=row();
        LinearLayout connection=col();pad(connection,12,13);connection.setBackground(rounded(0xff203b75,17));
        add(connection,text("Luces",13,BLUE,true),0);homeConnection=text("Sin comprobar",15,INK,true);add(connection,homeConnection,5);
        connection.setOnClickListener(v->showPage(1));
        LinearLayout calibration=col();pad(calibration,12,13);calibration.setBackground(rounded(0xff78366e,17));
        add(calibration,text("Calibración",13,PURPLE,true),0);homeCalibration=text("Pendiente",15,INK,true);add(calibration,homeCalibration,5);
        calibration.setOnClickListener(v->{if(calibrationCard!=null)pages[0].smoothScrollTo(0,calibrationCard.getTop());});
        weighted(summary,connection,1,0);weighted(summary,calibration,1,8);add(body,summary,12);

        LinearLayout c=card("Modo de juego",MINT);
        auto=toggle(cfg.auto(),"Activar reacción automática");
        add(c,toggleRow("Reacción automática","Detecta cada jugada y aplica sus efectos",auto),8);
        auto.setOnCheckedChangeListener((v,checked)->{
            if(updating)return;
            if(checked&&(!(CaptureService.running||(cfg.watch()&&AutoBoardService.connected))||!cfg.ready()||(!cfg.dryRun()&&!validController()))){
                toast("Activa el modo automático o manual y calibra las zonas; para luces reales, conecta tu controlador");
                updating=true;auto.setChecked(false);updating=false;cfg.auto(false);
            }else cfg.auto(checked);
        });
        divider(c);
        dry=toggle(cfg.dryRun(),"Solo lectura, sin controlador LED");
        add(c,toggleRow("Solo lectura","Prueba la detección sin encender las luces",dry),0);
        dry.setOnCheckedChangeListener((v,checked)->{if(updating)return;if(!checked&&!validController()){v.setChecked(true);return;}cfg.p.edit().putBoolean("dryRun",checked).apply();});
        homeMode=text("",12,PURPLE,true);add(c,homeMode,8);

        c=card("Calibrar marcador",PURPLE);calibrationCard=c;
        zoneState=text("Falta calibrar",14,WARM,true);add(c,zoneState,8);
        add(c,text("En una partida X01, muestra los tres lanzamientos y toma una referencia.",13,MUTED,false),5);
        add(c,button("📸  Preparar referencia (solo calibración)",0xff7339a4,INK,this::takeReference),12);
        LinearLayout refs=row();weighted(refs,btn("Calibrar zonas",false,()->{Bitmap b=CaptureService.snapshot;if(b==null){toast("No hay referencia. Haz una captura o importa una imagen.");return;}calibrate(b);}),1,0);
        weighted(refs,btn("Importar imagen",false,this::importReference),1,8);add(c,refs,8);

        c=card("Actividad en directo",BLUE);
        label(c,"Lectura de pantalla");lastRead=text("—",14,INK,false);add(c,lastRead,5);
        divider(c);lastEvent=text("Último evento: —",14,MINT,true);add(c,lastEvent,0);
    }
    private void stopCapture(){cfg.watch(false);cfg.auto(false);AutoBoardService.referenceUntil=0;stopService(new Intent(this,CaptureService.class));refresh();}
    private void takeReference(){
        if(cfg.watch()&&AutoBoardService.connected){AutoBoardService.requestReference();toast("Abre GranDarts en los próximos 60 segundos y muestra el marcador. Regresa después para calibrar.");return;}
        if(!CaptureService.running){toast("Activa el modo automático o inicia captura manual primero");return;}
        CaptureService.snapshot=null;CaptureService.snapshotAt=0;
        startService(new Intent(this,CaptureService.class).setAction(CaptureService.SNAP).putExtra("delay",7000L));
        toast("Vuelve a GranDarts ahora. Espera 7 segundos y vuelve aquí.");
    }
    private void importReference(){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("image/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,REQ_PICK);}

    private void lights(){
        sectionTitle("Tus luces","Conecta el controlador de tu mueble.");
        LinearLayout c=card("Tipo de controlador",BLUE);
        RadioGroup mode=new RadioGroup(this);mode.setOrientation(RadioGroup.HORIZONTAL);
        RadioButton bluetooth=new RadioButton(this);bluetooth.setId(View.generateViewId());bluetooth.setText("Bluetooth");bluetooth.setTextColor(INK);
        RadioButton wifi=new RadioButton(this);wifi.setId(View.generateViewId());wifi.setText("WLED · Wi-Fi");wifi.setTextColor(INK);
        mode.addView(bluetooth,new RadioGroup.LayoutParams(0,-2,1));mode.addView(wifi,new RadioGroup.LayoutParams(0,-2,1));mode.check(cfg.ble()?bluetooth.getId():wifi.getId());add(c,mode,8);
        wledState=text("Sin comprobar",13,MUTED,true);add(c,wledState,9);
        bleDescription=text("",13,MUTED,false);
        blePanel=card("Conecta las luces Bluetooth",MINT);
        add(blePanel,bleDescription,6);
        add(blePanel,text("Enciende la tira y cierra su app original. Compara los dispositivos al apagar y encender la tira. No selecciones tu diana ni otros accesorios.",13,MUTED,false),6);
        add(blePanel,btn("1 · Buscar dispositivos",true,this::startBleScan),10);
        devicesButton=btn("2 · Elegir mis luces",false,this::showDevices);add(blePanel,devicesButton,6);
        profilesButton=btn("3 · Seleccionar protocolo",false,this::showProfiles);add(blePanel,profilesButton,6);
        nextProfileButton=btn("Elegir siguiente candidato",false,this::nextProfile);add(blePanel,nextProfileButton,6);
        profileDescription=text("Ningún perfil seleccionado",13,WARM,true);add(blePanel,profileDescription,6);
        LinearLayout testRow=row();weighted(testRow,button("Rojo",0xffd63359,INK,()->testBle(0xffff0000)),1,0);
        weighted(testRow,button("Verde",0xff007e5a,INK,()->testBle(0xff00ff00)),1,6);
        weighted(testRow,button("Azul",0xff305ccd,INK,()->testBle(0xff0000ff)),1,6);add(blePanel,testRow,10);
        add(blePanel,text("Prueba rojo, verde y azul. Si no responde o los colores no coinciden, elige el siguiente candidato.",12,MUTED,false),5);
        confirmButton=btn("4 · Sí, funcionan mis luces",true,()->{
            if(selectedProfile!=null&&BleLed.testsComplete(selectedProfile)==3&&BleLed.confirm(this)){selectedProfile=null;toast("Controlador guardado. Se reconectará automáticamente.");refresh();}
            else toast("Comprueba que los tres colores físicos coinciden con el perfil seleccionado.");
        });add(blePanel,confirmButton,8);
        LinearLayout reconnect=row();weighted(reconnect,btn("Reconectar",false,()->{selectedProfile=null;BleLed.reconnect(this);}),1,0);
        weighted(reconnect,btn("Olvidar",false,()->{new AlertDialog.Builder(this).setTitle("Olvidar este controlador").setMessage("Tendrás que volver a buscar y probar tus luces.").setNegativeButton("Cancelar",null).setPositiveButton("Olvidar",(d,w)->{
            cfg.auto(false);cfg.p.edit().putBoolean("dryRun",true).apply();selectedProfile=null;BleLed.forget(this);refresh();
        }).show();}),1,7);add(blePanel,reconnect,8);
        add(blePanel,btn("Copiar diagnóstico Bluetooth",false,()->{
            ((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("GranLED diagnóstico",BleLed.diagnostic));toast("Diagnóstico copiado. Pégalo en el chat si tus luces no funcionan.");
        }),6);
        add(blePanel,text("Se muestran solo perfiles de prueba conocidos que coinciden con los servicios encontrados. No todos los LED Bluetooth son compatibles.",12,MUTED,false),7);

        wifiPanel=card("Controlador WLED",BLUE);
        label(wifiPanel,"Dirección IP local");ip=field("192.168.1.50",android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);
        ip.setText(cfg.ip());watch(ip,address->{cfg.p.edit().putString("ip",address.trim()).apply();Wled.status="Sin comprobar";});add(wifiPanel,ip,6);
        add(wifiPanel,btn("Conectar / comprobar",true,()->{if(validController()){Wled.status="Comprobando…";Wled.check(this);refresh();}}),10);
        add(wifiPanel,text("Móvil y controlador deben estar en la misma red Wi-Fi.",12,MUTED,false),8);
        mode.setOnCheckedChangeListener((group,id)->{
            boolean ble=id==bluetooth.getId();
            if(ble==cfg.ble())return;
            cfg.auto(false);cfg.p.edit().putBoolean("useBle",ble).putBoolean("dryRun",true).apply();
            selectedProfile=null;
            if(ble){Wled.cancel();BleLed.reconnect(this);}else{BleLed.disconnect();Wled.status="Sin comprobar";}
            updateTransport();refresh();
        });

        c=card("Ambiente",PURPLE);
        View preview=new View(this);
        preview.setContentDescription("Vista previa del color de ambiente");
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(90));p.topMargin=dp(13);
        c.addView(preview,p);
        updatePreview(preview,cfg.ambient(),cfg.brightness());
        label(c,"Color de ambiente");
        palette(c,cfg.ambient(),color->{cfg.p.edit().putInt("ambient",color).apply();updatePreview(preview,color,cfg.brightness());});
        LinearLayout br=row();weighted(br,text("Brillo general",15,INK,true),1,0);
        brightnessValue=text(cfg.brightness()+"%",17,MINT,true);br.addView(brightnessValue);add(c,br,15);
        SeekBar brightness=slider(5,100,cfg.brightness(),MINT,value->{
            cfg.p.edit().putInt("brightness",value).apply();brightnessValue.setText(value+"%");updatePreview(preview,cfg.ambient(),value);
        });brightness.setContentDescription("Brillo general");add(c,brightness,1);
        LinearLayout a=row();weighted(a,button("Encender ambiente",MINT,BG,()->{if(validController())Lights.ambient(this);}),1.2f,0);
        weighted(a,button("Apagar luces",SURFACE,INK,()->{if(validController())Lights.off(this);}),1,8);add(c,a,10);
        add(c,text("Aplica los cambios con Encender ambiente. Los efectos también usan este brillo.",12,MUTED,false),10);
        c=card("Alexa · control por voz (solo WLED)",PINK);alexaPanel=c;
        add(c,text("1. Abre WLED y entra en Config → Sync Interfaces.\n2. Habilita Emulate Alexa device y nómbralo Diana; guarda y reinicia.\n3. En Alexa, busca dispositivos. Puedes exponer hasta 9 presets de WLED si tu versión lo permite.",13,MUTED,false),8);
        add(c,text("Prueba: Alexa, enciende Diana. Alexa controla WLED, no la captura de partidas.",13,INK,true),10);
        add(c,text("No requiere conectar tu cuenta de Amazon a GranLED.",12,MUTED,false),8);
        updateTransport();
    }
    private void updateTransport(){
        if(blePanel==null||wifiPanel==null)return;
        blePanel.setVisibility(cfg.ble()?View.VISIBLE:View.GONE);
        wifiPanel.setVisibility(cfg.ble()?View.GONE:View.VISIBLE);
        if(alexaPanel!=null)alexaPanel.setVisibility(cfg.ble()?View.GONE:View.VISIBLE);
    }
    private void startBleScan(){
        if(!cfg.ble())return;
        if(!BleLed.permitted(this)){initialScanPending=true;requestPermissions(BleLed.permissions(),REQ_BLE);return;}
        if(!BleLed.enabled(this)){
            try{startActivityForResult(new Intent(android.bluetooth.BluetoothAdapter.ACTION_REQUEST_ENABLE),REQ_ENABLE_BT);}
            catch(Exception e){toast("Activa Bluetooth en Ajustes.");}return;
        }
        cfg.auto(false);cfg.p.edit().putBoolean("dryRun",true).apply();selectedProfile=null;
        BleLed.scan(this);refresh();toast("Espera unos 10 segundos; después elige tus luces.");
    }
    private void showDevices(){
        List<BleLed.Device> found=BleLed.devices();
        if(found.isEmpty()){toast(BleLed.scanning()?"Todavía buscando…":"No se encontraron dispositivos. Enciende tus luces y vuelve a buscar.");return;}
        found.sort((a,b)->Integer.compare(b.signal,a.signal));
        String[] names=new String[found.size()];for(int i=0;i<names.length;i++)names[i]=found.get(i).label();
        new AlertDialog.Builder(this).setTitle("Selecciona únicamente tu tira LED").setItems(names,(d,n)->{
            BleLed.Device device=found.get(n);
            new AlertDialog.Builder(this).setTitle("¿Es este tu controlador LED?")
                .setMessage(device.label()+"\n\nNo selecciones la GranBoard ni otros dispositivos.").setNegativeButton("Cancelar",null)
                .setPositiveButton("Conectar",(confirm,which)->{selectedProfile=null;BleLed.select(this,device);refresh();}).show();
        }).setNegativeButton("Cerrar",null).show();
    }
    private void showProfiles(){
        if(BleLed.testing()){toast("Espera a que termine el envío.");return;}
        List<BleLed.Choice> list=BleLed.choices();
        if(list.isEmpty()){toast("Aún no hay perfiles compatibles. Si el dispositivo está conectado, copia el diagnóstico.");return;}
        String[] names=new String[list.size()];for(int i=0;i<names.length;i++)names[i]=list.get(i).label();
        new AlertDialog.Builder(this).setTitle("Prueba un protocolo candidato").setItems(names,(d,n)->{selectedProfile=list.get(n);profileDescription.setText(selectedProfile.label());}).setNegativeButton("Cancelar",null).show();
    }
    private void nextProfile(){
        if(BleLed.testing()){toast("Espera a que termine el envío.");return;}
        List<BleLed.Choice> list=BleLed.choices();
        if(list.isEmpty()){toast("No hay candidatos. Conecta tus luces o copia el diagnóstico.");return;}
        int index=selectedProfile==null?-1:list.indexOf(selectedProfile);
        if(index+1>=list.size()){toast("Has llegado al último candidato. Si ninguno responde, copia el diagnóstico.");return;}
        selectedProfile=list.get(index+1);
        refresh();
    }
    private void testBle(int color){
        if(selectedProfile==null){toast("Elige primero un protocolo candidato.");return;}
        BleLed.test(this,selectedProfile,color);refresh();
    }
    private void updatePreview(View v,int color,int brightness){
        float f=Math.max(.12f,brightness/100f);int bright=blend(BG,color,.35f+.65f*f);
        v.setBackground(gradient(blend(BG,color,.13f+.3f*f),bright,18));
    }
    private int blend(int first,int second,float amount){
        amount=Math.max(0,Math.min(1,amount));return Color.rgb(Math.round(Color.red(first)*(1-amount)+Color.red(second)*amount),Math.round(Color.green(first)*(1-amount)+Color.green(second)*amount),Math.round(Color.blue(first)*(1-amount)+Color.blue(second)*amount));
    }
    private interface ColorChoice{void set(int color);}
    private void palette(LinearLayout parent,int selected,ColorChoice choice){
        LinearLayout a=row();final TextView[] dots=new TextView[Config.COLORS.length];
        final int[] choiceIndex={colorIndex(selected)};
        for(int i=0;i<Config.COLORS.length;i++){
            final int idx=i;TextView dot=text("",17,BG,true);dot.setGravity(Gravity.CENTER);
            dot.setMinHeight(dp(43));dot.setContentDescription(Config.COLOR_NAMES[i]);
            dots[i]=dot;weighted(a,dot,1,5);
            dot.setOnClickListener(v->{choiceIndex[0]=idx;choice.set(Config.COLORS[idx]);renderPalette(dots,idx);});
        }
        renderPalette(dots,choiceIndex[0]);add(parent,a,8);
    }
    private void renderPalette(TextView[] dots,int selected){
        for(int i=0;i<dots.length;i++){
            boolean active=i==selected;dots[i].setBackground(outlined(Config.COLORS[i],12,active?INK:Config.COLORS[i]));
            dots[i].setText(active?"✓":"");dots[i].setSelected(active);
        }
    }

    private void effects(){
        sectionTitle("Tus efectos","40 animaciones · personaliza cada jugada.");
        LinearLayout catalog=card("Laboratorio de efectos",PURPLE);
        final int[] selected={2},speed={80};
        add(catalog,text("Prueba la animación durante 4 segundos.",13,MUTED,false),5);
        add(catalog,spinner(Config.EFFECT_LABELS,2,v->selected[0]=v),10);
        label(catalog,"Velocidad");
        add(catalog,slider(0,255,80,BLUE,v->speed[0]=v),0);
        add(catalog,btn("▷  Probar en mis luces",true,()->{if(validController())Lights.preview(this,selected[0],speed[0]);}),8);
        add(catalog,text("Bluetooth RGB aplica color global y versiones simplificadas; los efectos por píxel necesitan WLED y una tira compatible.",12,MUTED,false),8);
        for(int i=0;i<Config.KEYS.length;i++)eventRow(body,i);
        add(body,text("Probar envía el efecto real si tienes tu controlador conectado. Los cambios se guardan automáticamente.",12,MUTED,false),16);
    }
    private String effectSummary(int n){
        return Config.COLOR_NAMES[colorIndex(cfg.color(n))]+" · "+Config.EFFECT_LABELS[Math.max(0,Math.min(Config.EFFECT_LABELS.length-1,cfg.effect(n)))]+
            " · "+String.format(Locale.US,"%.1f s",cfg.duration(n)/1000f)+(cfg.preset(n)>0?" · Preset "+cfg.preset(n):"");
    }
    private void eventRow(LinearLayout parent,int n){
        String[] marks={"20","◎","180","↻","★","!","D","T"};
        LinearLayout c=col();pad(c,14,14);c.setBackground(outlined(CARD,21,BORDER));add(parent,c,12);
        LinearLayout top=row();
        TextView badge=text(marks[n],n==2?16:21,BG,true);badge.setGravity(Gravity.CENTER);
        badge.setBackground(rounded(cfg.color(n),14));top.addView(badge,new LinearLayout.LayoutParams(dp(48),dp(48)));
        LinearLayout names=col();add(names,text(Config.TITLES[n],16,INK,true),0);
        TextView sub=text(effectSummary(n),12,MUTED,false);add(names,sub,3);weighted(top,names,1,10);
        Switch enabled=toggle(cfg.enabled(n),"Activar "+Config.TITLES[n]);enabled.setOnCheckedChangeListener((v,b)->cfg.p.edit().putBoolean("enabled"+n,b).apply());
        top.addView(enabled);add(c,top,0);
        LinearLayout detail=col();detail.setVisibility(View.GONE);
        Button expand=btn("Personalizar  ▾",false,()->{});
        expand.setOnClickListener(v->{boolean open=detail.getVisibility()!=View.VISIBLE;detail.setVisibility(open?View.VISIBLE:View.GONE);expand.setText(open?"Ocultar ajustes  ▴":"Personalizar  ▾");});
        top.setOnClickListener(v->expand.performClick());
        LinearLayout actions=row();weighted(actions,expand,1.5f,0);
        weighted(actions,button("▷  Probar",blend(SURFACE,cfg.color(n),.23f),INK,()->{if(validController())Lights.trigger(this,Config.KEYS[n],true);}),1,8);add(c,actions,12);
        add(c,detail,0);divider(detail);
        label(detail,"Color");
        palette(detail,cfg.color(n),color->{cfg.p.edit().putInt("color"+n,color).apply();badge.setBackground(rounded(color,14));sub.setText(effectSummary(n));});
        label(detail,"Animación");
        Spinner animation=spinner(Config.EFFECT_LABELS,cfg.effect(n),v->{cfg.p.edit().putInt("fx"+n,v).apply();sub.setText(effectSummary(n));});add(detail,animation,6);
        LinearLayout duration=row();weighted(duration,text("Duración",14,INK,true),1,0);
        TextView ms=text(String.format(Locale.US,"%.1f s",cfg.duration(n)/1000f),14,MINT,true);duration.addView(ms);add(detail,duration,12);
        SeekBar durationBar=slider(5,60,cfg.duration(n)/100,MINT,p->{cfg.p.edit().putInt("ms"+n,p*100).apply();ms.setText(String.format(Locale.US,"%.1f s",p/10f));sub.setText(effectSummary(n));});
        durationBar.setContentDescription("Duración de "+Config.TITLES[n]);add(detail,durationBar,0);
        LinearLayout speedRow=row();weighted(speedRow,text("Velocidad",14,INK,true),1,0);
        TextView speedValue=text(cfg.speed(n)+" / 255",14,BLUE,true);speedRow.addView(speedValue);add(detail,speedRow,5);
        SeekBar speed=slider(0,255,cfg.speed(n),BLUE,p->{cfg.p.edit().putInt("speed"+n,p).apply();speedValue.setText(p+" / 255");});
        speed.setContentDescription("Velocidad de "+Config.TITLES[n]);add(detail,speed,0);
        label(detail,"Preset de WLED (opcional)");
        EditText preset=field("0 o vacío = sin preset",android.text.InputType.TYPE_CLASS_NUMBER);
        preset.setFilters(new InputFilter[]{new InputFilter.LengthFilter(3)});preset.setText(cfg.preset(n)==0?"":Integer.toString(cfg.preset(n)));
        watch(preset,s->{int v=0;try{v=Integer.parseInt(s);}catch(Exception ignored){}cfg.p.edit().putInt("preset"+n,Math.min(250,v)).apply();sub.setText(effectSummary(n));});
        add(detail,preset,6);add(detail,text("Solo WLED: del 1 al 250. En Bluetooth este ajuste se ignora.",12,MUTED,false),7);
    }

    private interface Choice{void set(int n);}
    private Spinner spinner(String[] labels,int selected,Choice callback){
        Spinner s=new Spinner(this,Spinner.MODE_DROPDOWN);
        ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,labels);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(a);
        s.setMinimumHeight(dp(50));s.setBackgroundTintList(ColorStateList.valueOf(PURPLE));
        s.setSelection(Math.max(0,Math.min(labels.length-1,selected)));
        s.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> p,View v,int n,long id){callback.set(n);}public void onNothingSelected(AdapterView<?> p){}});
        return s;
    }
    private int colorIndex(int color){for(int i=0;i<Config.COLORS.length;i++)if(Config.COLORS[i]==color)return i;return 5;}
    private void help(){
        new AlertDialog.Builder(this).setTitle("Ayuda y privacidad")
            .setMessage("1. Activa Automático y autoriza GranLED en Android Accesibilidad. Al abrir GranDarts solo se lee la ventana del juego. La captura manual queda como alternativa.\n\n2. Toma o importa una referencia de una partida X01. Calibra los tres números grandes de los dardos, no los consejos de cierre. Los avisos son opcionales. No cambies la orientación del marcador.\n\n3. Activa Solo lectura y Reacción automática para probar. En Luces, busca y verifica el controlador Bluetooth o conecta WLED por Wi-Fi. Desactiva Solo lectura para los efectos reales.\n\n4. El modo automático se suspende al salir de GranDarts; puedes pausarlo o quitar el permiso desde Ajustes.\n\nPrivacidad: el OCR se hace en tu teléfono. GranLED no graba, sube ni guarda capturas en disco. La referencia vive en memoria hasta detener la captura. Envía comandos al controlador Bluetooth confirmado o a la IP privada de WLED. ML Kit puede enviar datos de diagnóstico según su política.\n\nBeta no oficial de GRAN DARTS. El modo marcador detecta diferencias y no garantiza 180 ni cambio de turno. La detección real aún requiere pruebas en una partida local. No valida Cricket.")
            .setPositiveButton("Entendido",null).show();
    }
    private boolean validController(){
        if(cfg.ble()){
            if(BleLed.ready())return true;
            Lights.resume(this);toast("Conecta y confirma tus luces Bluetooth en la pestaña Luces.");return false;
        }
        if(Config.localIP(cfg.ip()))return true;
        toast("Introduce la IP privada de tu WLED, como 192.168.1.50");return false;
    }
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    private void prepareAuto(){
        if(!AutoBoardService.supported()){toast("El modo automático requiere Android 14 o posterior. Usa captura manual.");return;}
        if(CaptureService.running)stopService(new Intent(this,CaptureService.class));
        if(AutoBoardService.connected){cfg.watch(true);cfg.auto(cfg.ready());refresh();toast("Abre GranDarts; la detección se iniciará automáticamente");return;}
        new AlertDialog.Builder(this).setTitle("Autorizar detección automática")
            .setMessage("Android te pedirá habilitar GranLED en Accesibilidad. Con tu permiso, esta función identifica la aplicación GranDarts/GranBoard en primer plano y analiza solo su ventana, sin guardar imágenes ni enviarlas fuera del teléfono. Se pausa al salir del juego. Puedes detenerla en GranLED y revocar el permiso en Ajustes.")
            .setNegativeButton("Cancelar",null).setPositiveButton("Abrir Ajustes",(d,w)->{
                cfg.watch(true);cfg.auto(cfg.ready());startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS));
            }).show();
    }
    private void startCapture(){cfg.watch(false);AutoBoardService.referenceUntil=0;if(CaptureService.running){toast("Captura ya activa");return;}if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},44);else consent();}
    @Override public void onRequestPermissionsResult(int rc,String[] p,int[] g){super.onRequestPermissionsResult(rc,p,g);if(rc==44)consent();
        if(rc==REQ_BLE&&initialScanPending){initialScanPending=false;if(BleLed.permitted(this))startBleScan();else toast("Necesitamos permiso de dispositivos cercanos para encontrar tus luces.");}
    }
    private void consent(){MediaProjectionManager m=getSystemService(MediaProjectionManager.class);startActivityForResult(m.createScreenCaptureIntent(),REQ_CAPTURE);}
    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){super.onActivityResult(requestCode,resultCode,data);
        if(requestCode==REQ_ENABLE_BT){if(resultCode==RESULT_OK)startBleScan();else toast("Activa Bluetooth para continuar.");return;}
        if(resultCode!=RESULT_OK||data==null)return;
        if(requestCode==REQ_CAPTURE){cfg.auto(false);Intent i=new Intent(this,CaptureService.class);i.putExtra("data",data);i.putExtra("result",resultCode);startForegroundService(i);toast("Selecciona la partida de GranDarts y vuelve para calibrar");}
        if(requestCode==REQ_PICK){Uri u=data.getData();if(u==null)return;try{BitmapFactory.Options op=new BitmapFactory.Options();op.inJustDecodeBounds=true;try(InputStream in=getContentResolver().openInputStream(u)){BitmapFactory.decodeStream(in,null,op);}op.inSampleSize=Math.max(1,(int)Math.ceil(Math.max(op.outWidth,op.outHeight)/1600f));op.inJustDecodeBounds=false;Bitmap b;try(InputStream in=getContentResolver().openInputStream(u)){b=BitmapFactory.decodeStream(in,null,op);}if(b==null){toast("Imagen no válida");return;}CaptureService.snapshot=b;CaptureService.snapshotAt=System.currentTimeMillis();calibrate(b);}catch(Exception e){toast("No se pudo leer la imagen");}}
    }
    private void refresh(){
        if(wledState==null||auto==null)return;
        String status=Lights.status(this);boolean connected=cfg.ble()?BleLed.ready():status.startsWith("Conectado");
        if(cfg.ble()){
            Lights.resume(this);
            if(bleDescription!=null)bleDescription.setText(cfg.bleAddress().isEmpty()?"Sin controlador confirmado":"Guardado: "+(cfg.bleName().isEmpty()?cfg.bleAddress():cfg.bleName())+" · "+cfg.bleProfile());
            if(devicesButton!=null)devicesButton.setText("2 · Elegir mis luces ("+BleLed.devices().size()+")");
            if(profilesButton!=null)profilesButton.setText("3 · Seleccionar protocolo ("+BleLed.choices().size()+")");
            if(confirmButton!=null){confirmButton.setEnabled(selectedProfile!=null&&BleLed.testsComplete(selectedProfile)==3&&BleLed.canConfirm());confirmButton.setAlpha(confirmButton.isEnabled()?1f:.55f);}
            if(selectedProfile!=null&&!BleLed.choices().contains(selectedProfile))selectedProfile=null;
            if(profileDescription!=null)profileDescription.setText(selectedProfile==null?"Ningún perfil seleccionado":selectedProfile.label()+" · "+(BleLed.choices().indexOf(selectedProfile)+1)+"/"+BleLed.candidateCount()+" · "+BleLed.testsComplete(selectedProfile)+"/3 colores enviados");
        }
        wledState.setText(status);wledState.setTextColor(connected?MINT:status.startsWith("Error")||status.startsWith("No conecta")?PINK:MUTED);
        homeConnection.setText(connected?"Conectadas":status.startsWith("Comprobando")?"Comprobando…":status.equals("Sin comprobar")?"Sin comprobar":"Sin conexión");
        homeConnection.setTextColor(connected?MINT:INK);
        boolean manual=CaptureService.running, watch=cfg.watch(), permission=AutoBoardService.connected;
        boolean running=manual||(watch&&permission);
        captureState.setText(manual?CaptureService.status:watch?(permission?AutoBoardService.status:"Habilita GranLED en Accesibilidad"):"Detección en pausa");
        captureBadge.setText(manual?"●  Captura manual":watch?(permission?"●  Automático activo":"●  Permiso pendiente"):"●  En pausa");
        captureBadge.setTextColor(running?MINT:WARM);
        modeTitle.setText(watch&&permission?"GranDarts automático":manual?"Captura manual":"Sincronización");
        startButton.setText(watch&&!permission?"Abrir ajustes":"⚡  Activar automático");
        startButton.setEnabled(!(watch&&permission)||!cfg.auto());startButton.setAlpha(startButton.isEnabled()?1f:.55f);
        stopButton.setEnabled(manual||watch);stopButton.setAlpha(stopButton.isEnabled()?1f:.55f);
        lastRead.setText(CaptureService.reading);
        lastEvent.setText("Último evento: "+(CaptureService.lastEvent.equals("—")?Lights.last:CaptureService.lastEvent));
        int count=0;for(int i=0;i<5;i++)if(cfg.zone(i)!=null)count++;
        homeCalibration.setText(cfg.ready()?"Lista":"Pendiente");
        homeCalibration.setTextColor(cfg.ready()?MINT:INK);
        zoneState.setText((cfg.ready()?"Calibración lista":"Falta calibrar")+" · "+count+" de 5 zonas"+(CaptureService.snapshot!=null?" · referencia disponible":""));
        zoneState.setTextColor(cfg.ready()?MINT:WARM);
        homeMode.setText(cfg.dryRun()?"Modo prueba · sin envío automático":"Modo luces reales");
        updating=true;auto.setChecked(cfg.auto());dry.setChecked(cfg.dryRun());updating=false;
    }
    private void calibrate(Bitmap bitmap){cfg.auto(false);Dialog dialog=new Dialog(this,android.R.style.Theme_Material_NoActionBar);LinearLayout layout=col();layout.setPadding(dp(12),dp(10),dp(12),dp(12));layout.setBackgroundColor(BG);layout.setOnApplyWindowInsetsListener((v,i)->{android.graphics.Insets in=i.getInsets(WindowInsets.Type.systemBars());v.setPadding(dp(12)+in.left,dp(10)+in.top,dp(12)+in.right,dp(12)+in.bottom);return i;});
        add(layout,text("Calibrar marcador",22,INK,true),0);add(layout,text("Elige la zona y arrastra un rectángulo ajustado alrededor del número grande de cada lanzamiento. No marques consejos de cierre; los avisos son opcionales.",13,MUTED,false),8);
        ZoneView view=new ZoneView(bitmap);Spinner sp=spinner(Config.ZONES,0,i->{view.selected=i;view.invalidate();});add(layout,sp,6);layout.addView(view,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout controls=row();weighted(controls,btn("Borrar zona",false,()->{cfg.zone(view.selected,null);view.invalidate();}),1,0);weighted(controls,btn("Borrar todas",false,()->{for(int i=0;i<5;i++)cfg.zone(i,null);view.invalidate();}),1,8);add(layout,controls,6);
        add(layout,btn("Terminar calibración",true,()->{cfg.shape(bitmap.getWidth(),bitmap.getHeight());if(cfg.watch()&&AutoBoardService.connected&&cfg.ready())cfg.auto(true);dialog.dismiss();refresh();}),8);dialog.setContentView(layout);dialog.show();dialog.getWindow().setLayout(-1,-1);
    }
    final class ZoneView extends View {
        final Bitmap image;final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);final RectF dst=new RectF();int selected=0;float ax,ay,bx,by;boolean drawing=false;
        ZoneView(Bitmap b){super(MainActivity.this);image=b;setBackgroundColor(0xff080c13);}
        @Override protected void onDraw(Canvas c){super.onDraw(c);float scale=Math.min((float)getWidth()/image.getWidth(),(float)getHeight()/image.getHeight());float w=image.getWidth()*scale,h=image.getHeight()*scale;dst.set((getWidth()-w)/2,(getHeight()-h)/2,(getWidth()+w)/2,(getHeight()+h)/2);p.setColor(INK);p.setStyle(Paint.Style.FILL);c.drawBitmap(image,null,dst,p);for(int i=0;i<5;i++){RectF z=cfg.zone(i);if(z!=null)drawZone(c,z,i,i==selected);}if(drawing){RectF z=normalized(ax,ay,bx,by);drawZone(c,z,selected,true);}}
        private void drawZone(Canvas c,RectF z,int i,boolean active){RectF r=new RectF(dst.left+z.left*dst.width(),dst.top+z.top*dst.height(),dst.left+z.right*dst.width(),dst.top+z.bottom*dst.height());p.setColor(active?MINT:WARM);p.setStrokeWidth(dp(active?3:2));p.setStyle(Paint.Style.STROKE);c.drawRect(r,p);p.setStyle(Paint.Style.FILL);p.setTextSize(dp(13));p.setTypeface(Typeface.DEFAULT_BOLD);c.drawText(Integer.toString(i+1),r.left+dp(3),Math.max(dst.top+dp(14),r.top-dp(3)),p);}
        private RectF normalized(float x,float y,float a,float b){return new RectF(norm(Math.min(x,a),dst.left,dst.width()),norm(Math.min(y,b),dst.top,dst.height()),norm(Math.max(x,a),dst.left,dst.width()),norm(Math.max(y,b),dst.top,dst.height()));}
        private float norm(float x,float d,float size){return Math.max(0,Math.min(1,(x-d)/Math.max(1,size)));}
        @Override public boolean onTouchEvent(android.view.MotionEvent e){switch(e.getActionMasked()){case MotionEvent.ACTION_DOWN:if(!dst.contains(e.getX(),e.getY()))return false;ax=bx=e.getX();ay=by=e.getY();drawing=true;invalidate();return true;case MotionEvent.ACTION_MOVE:bx=e.getX();by=e.getY();invalidate();return true;case MotionEvent.ACTION_UP:bx=e.getX();by=e.getY();RectF z=normalized(ax,ay,bx,by);if(z.width()>0.012&&z.height()>0.012){cfg.zone(selected,z);cfg.shape(image.getWidth(),image.getHeight());}else toast("Arrastra para crear un rectángulo");drawing=false;invalidate();return true;case MotionEvent.ACTION_CANCEL:drawing=false;invalidate();return true;default:return true;}}
    }
}
