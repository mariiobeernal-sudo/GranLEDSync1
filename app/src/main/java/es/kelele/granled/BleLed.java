package es.kelele.granled;

import android.Manifest;
import android.bluetooth.*;
import android.bluetooth.le.*;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.*;
import java.util.*;

/** One independent GATT connection to a user-selected LED controller.
 * Confined to the main looper. Events are never replayed after disconnection. */
final class BleLed {
    private static final Handler main=new Handler(Looper.getMainLooper());
    static volatile String status="Sin configurar · Bluetooth";
    static volatile String diagnostic="Sin datos todavía";
    private static Context app;
    private static BluetoothGatt gatt;
    private static BluetoothLeScanner scanner;
    private static ScanCallback scanCallback;
    private static final Map<String,Device> devices=new LinkedHashMap<>();
    private static final List<Choice> choices=new ArrayList<>();
    private static Choice confirmed, tested, trial;
    private static final Set<Integer> testedColors=new HashSet<>();
    private static String address="",name="";
    private static boolean connecting=false,scanning=false,reconfiguring=false;
    private static volatile boolean ready=false;
    private static boolean writing=false;
    private static long lastAttempt=-12000;
    private static Runnable connectTimeout,writeTimeout,scanTimeout,effectTick;
    private static final ArrayDeque<Write> queue=new ArrayDeque<>();
    private static Runnable testDone;
    private static int animation=0;
    private static long startTime,endTime;

    static final class Device {
        final String address,name; final int signal;
        Device(String a,String n,int s){address=a;name=n;signal=s;}
        String label(){return (name.isEmpty()?"Sin nombre":name)+" · "+signal+" dBm\n"+address;}
    }
    static final class Choice {
        final BleProfiles.Profile profile;final BluetoothGattCharacteristic characteristic;
        final UUID service,uuid;
        Choice(BleProfiles.Profile p,BluetoothGattCharacteristic c){profile=p;characteristic=c;service=c.getService().getUuid();uuid=c.getUuid();}
        String label(){return profile.label+" · "+uuid.toString().substring(4,8).toUpperCase(Locale.ROOT);}
    }
    private static final class Write{
        final Choice choice; final byte[] data;
        Write(Choice c,byte[] b){choice=c;data=b;}
    }
    private BleLed(){}
    private static void init(Context c){app=c.getApplicationContext();}
    static String[] permissions(){
        if(Build.VERSION.SDK_INT>=31)return new String[]{Manifest.permission.BLUETOOTH_SCAN,Manifest.permission.BLUETOOTH_CONNECT};
        return new String[]{Manifest.permission.ACCESS_FINE_LOCATION};
    }
    static boolean permitted(Context c){
        for(String p:permissions())if(c.checkSelfPermission(p)!=PackageManager.PERMISSION_GRANTED)return false;
        return true;
    }
    private static BluetoothAdapter adapter(){
        BluetoothManager m=app.getSystemService(BluetoothManager.class);return m==null?null:m.getAdapter();
    }
    static boolean enabled(Context c){
        init(c);
        try{return permitted(c)&&adapter()!=null&&adapter().isEnabled();}catch(SecurityException e){return false;}
    }
    static boolean ready(){return ready;}
    static boolean scanning(){return scanning;}
    static boolean testing(){return testDone!=null||writing||!queue.isEmpty();}
    static boolean canConfirm(){return tested!=null&&testedColors.size()>=3&&!testing();}
    static List<Device> devices(){return new ArrayList<>(devices.values());}
    static List<Choice> choices(){return new ArrayList<>(choices);}
    static int candidateCount(){return choices.size();}
    static int testsComplete(Choice c){return c==trial?testedColors.size():0;}
    static void scan(Context c){
        init(c); if(!enabled(c)){status="Activa Bluetooth y concede Dispositivos cercanos";return;}
        stopScan();closeConnection();reconfiguring=true;devices.clear();diagnostic="Busca tus luces: apágalas y verifica qué dispositivo desaparece.";
        try{
            scanner=adapter().getBluetoothLeScanner();
            if(scanner==null){status="No se puede buscar dispositivos BLE";return;}
            scanning=true;status="Buscando dispositivos BLE durante 10 s…";
            scanCallback=new ScanCallback(){
                @Override public void onScanResult(int type,ScanResult r){main.post(()->{if(this!=scanCallback||!scanning)return;
                    try{
                        BluetoothDevice d=r.getDevice();String n=r.getScanRecord()==null?null:r.getScanRecord().getDeviceName();
                        if(n==null)n=d.getName();devices.put(d.getAddress(),new Device(d.getAddress(),n==null?"":n,r.getRssi()));
                    }catch(SecurityException ignored){}
                });}
                @Override public void onScanFailed(int code){main.post(()->{if(this==scanCallback){stopScan();status="Búsqueda fallida · código "+code;}});}
            };
            scanner.startScan(Collections.emptyList(),new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(),scanCallback);
            scanTimeout=()->{stopScan();status=devices.isEmpty()?"No se encontraron dispositivos BLE":"Encontrados "+devices.size()+" · selecciona solo tus luces";};
            main.postDelayed(scanTimeout,10000);
        }catch(Exception e){stopScan();status="No se pudo buscar: "+e.getClass().getSimpleName();}
    }
    static void stopScan(){
        if(scanTimeout!=null){main.removeCallbacks(scanTimeout);scanTimeout=null;}
        try{if(scanner!=null&&scanCallback!=null)scanner.stopScan(scanCallback);}catch(Exception ignored){}
        scanner=null;scanCallback=null;scanning=false;
    }
    static void select(Context c,Device d){
        init(c);stopScan();reconfiguring=true;connect(d.address,d.name,false);
    }
    static void ensureSaved(Context c){
        main.post(()->{
            init(c);
            Config cfg=new Config(app);
            if(!cfg.ble()||reconfiguring||scanning||connecting||gatt!=null||cfg.bleAddress().isEmpty())return;
            if(!enabled(c)){status="Bluetooth desactivado o permiso pendiente";return;}
            long now=SystemClock.elapsedRealtime();
            if(now-lastAttempt<12000)return;
            connect(cfg.bleAddress(),cfg.bleName(),true);
        });
    }
    static void reconnect(Context c){
        init(c);stopScan();closeConnection();reconfiguring=false;lastAttempt=-12000;status="Reconectando…";if(new Config(c).bleAddress().isEmpty()){status="No hay controlador guardado";return;}ensureSaved(c);
    }
    static void disconnect(){
        main.post(()->{stopScan();closeConnection();reconfiguring=false;status="Bluetooth desconectado";});
    }
    static void forget(Context c){
        init(c);new Config(c).p.edit().remove("bleAddress").remove("bleName").remove("bleProfile").remove("bleService").remove("bleChar").apply();
        stopScan();closeConnection();reconfiguring=false;status="Controlador olvidado";
    }
    private static void connect(String addr,String n,boolean saved){
        closeConnection();
        if(!enabled(app)){status="Activa Bluetooth y los permisos";return;}
        if(!BluetoothAdapter.checkBluetoothAddress(addr)){status="Dirección Bluetooth no válida";return;}
        address=addr;name=n;connecting=true;lastAttempt=SystemClock.elapsedRealtime();status="Conectando · "+displayName();
        diagnostic="Identificando servicios de "+displayName()+"…";
        try{
            gatt=adapter().getRemoteDevice(addr).connectGatt(app,false,new BluetoothGattCallback(){
                @Override public void onConnectionStateChange(BluetoothGatt g,int code,int state){main.post(()->{
                    if(g!=gatt)return;
                    if(code!=BluetoothGatt.GATT_SUCCESS||state==BluetoothProfile.STATE_DISCONNECTED){
                        fail("Sin conexión · "+displayName()+" (código "+code+")");return;
                    }
                    if(state==BluetoothProfile.STATE_CONNECTED){
                        status="Identificando protocolo · "+displayName();
                        try{if(!g.discoverServices())fail("No se pudieron leer servicios");}catch(Exception e){fail("Permiso o servicios no disponibles");}
                    }
                });}
                @Override public void onServicesDiscovered(BluetoothGatt g,int code){main.post(()->{
                    if(g!=gatt)return;
                    if(connectTimeout!=null)main.removeCallbacks(connectTimeout);connectTimeout=null;connecting=false;
                    if(code!=BluetoothGatt.GATT_SUCCESS){fail("No se pudieron identificar servicios");return;}
                    choices.clear();StringBuilder d=new StringBuilder("Controlador: ").append(displayName()).append("\n");
                    for(BluetoothGattService s:g.getServices()){
                        d.append("Servicio ").append(s.getUuid()).append("\n");
                        for(BluetoothGattCharacteristic ch:s.getCharacteristics()){
                            int props=ch.getProperties();
                            boolean write=(props&(BluetoothGattCharacteristic.PROPERTY_WRITE|BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE))!=0;
                            d.append(write?"  Escritura ":"  ").append(ch.getUuid()).append("\n");
                            if(write){String hint=BleProfiles.knownUnimplemented(ch.getUuid());if(!hint.isEmpty())d.append("    Detectado: ").append(hint).append("\n");}
                            if(write)for(BleProfiles.Profile p:BleProfiles.Profile.values())if(p.supports(s.getUuid(),ch.getUuid()))choices.add(new Choice(p,ch));
                        }
                    }
                    choices.sort((a,b)->Integer.compare(b.profile.rank(name),a.profile.rank(name)));
                    d.append("Perfiles candidatos (sin verificar): ").append(choices.size()).append("\n");
                    for(Choice choice:choices)d.append(" - ").append(choice.label()).append("\n");
                    diagnostic=d.toString();
                    if(saved){
                        Config cfg=new Config(app);
                        for(Choice ch:choices)if(ch.profile.name().equals(cfg.bleProfile())&&ch.service.toString().equals(cfg.bleService())&&ch.uuid.toString().equals(cfg.bleChar())){
                            confirmed=ch;ready=true;status="Conectado · "+displayName();return;
                        }
                        fail("El servicio guardado ha cambiado. Busca y prueba de nuevo.");reconfiguring=true;
                    }else status=choices.isEmpty()?"Protocolo desconocido · copia diagnóstico":"Dispositivo conectado · elige y prueba perfil";
                });}
                @Override public void onCharacteristicWrite(BluetoothGatt g,BluetoothGattCharacteristic ch,int code){main.post(()->{
                    if(g!=gatt||!writing)return;
                    if(writeTimeout!=null)main.removeCallbacks(writeTimeout);writeTimeout=null;writing=false;
                    if(code!=BluetoothGatt.GATT_SUCCESS){fail("Escritura Bluetooth fallida · "+code);return;}
                    main.postDelayed(BleLed::pump,80);
                });}
            },BluetoothDevice.TRANSPORT_LE);
            if(gatt==null){fail("No se pudo iniciar conexión");return;}
            connectTimeout=()->{if(connecting)fail("Tiempo de conexión agotado · cierra la app original");};
            main.postDelayed(connectTimeout,12000);
        }catch(Exception e){fail("No se pudo conectar: "+e.getClass().getSimpleName());}
    }
    private static String displayName(){return name.isEmpty()?address:name;}
    static void test(Context c,Choice choice,int color){
        init(c);
        if(gatt==null||connecting||!choices.contains(choice)){status="Conecta primero el controlador";return;}
        if(testing()){status="Espera a que termine el envío anterior";return;}
        cancelAnimation();reconfiguring=true;tested=null;ready=false;confirmed=null;
        if(trial!=choice){trial=choice;testedColors.clear();}
        testDone=()->{tested=choice;testedColors.add(color);status=testedColors.size()>=3?"¿Rojo, verde y azul correctos? Confirma solo si los 3 cambiaron realmente.":"Color enviado · "+testedColors.size()+"/3 colores; prueba otro.";};
        status="Enviando color de prueba…";
        enqueue(choice,choice.profile.power(true));enqueueColor(choice,color,30);pump();
    }
    static boolean confirm(Context c){
        if(!canConfirm()||gatt==null)return false;
        init(c);Choice chosen=tested;confirmed=chosen;tested=null;
        new Config(c).p.edit().putString("bleAddress",address).putString("bleName",name)
            .putString("bleProfile",chosen.profile.name()).putString("bleService",chosen.service.toString())
            .putString("bleChar",chosen.uuid.toString()).putBoolean("useBle",true).apply();
        reconfiguring=false;ready=true;status="Conectado · "+displayName();return true;
    }
    private static void enqueue(Choice c,byte[] data){queue.add(new Write(c,data));}
    private static void enqueueColor(Choice c,int raw,int bright){
        int color=BleProfiles.rgb(raw,bright);
        enqueue(c,c.profile.rgb((color>>16)&255,(color>>8)&255,color&255));
    }
    private static void pump(){
        if(gatt==null||writing)return;
        if(queue.isEmpty()){if(testDone!=null){Runnable done=testDone;testDone=null;done.run();}return;}
        Write w=queue.poll();int props=w.choice.characteristic.getProperties();
        int type=(props&BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE)!=0?BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE:BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT;
        try{
            writing=true;boolean sent;
            if(Build.VERSION.SDK_INT>=33)sent=gatt.writeCharacteristic(w.choice.characteristic,w.data,type)==0;
            else{w.choice.characteristic.setWriteType(type);w.choice.characteristic.setValue(w.data);sent=gatt.writeCharacteristic(w.choice.characteristic);}
            if(!sent){fail("El controlador no aceptó el envío");return;}
            writeTimeout=()->{if(writing)fail("El controlador no respondió a la escritura");};
            main.postDelayed(writeTimeout,1600);
        }catch(Exception e){fail("Error Bluetooth al enviar");}
    }
    static void ambient(Context c){main.post(()->{
        init(c);Config cfg=new Config(c);if(!ready||confirmed==null){ensureSaved(c);return;}
        cancelAnimation();enqueue(confirmed,confirmed.profile.power(true));enqueueColor(confirmed,cfg.ambient(),cfg.brightness());status="Conectado · ambiente";pump();
    });}
    static void off(Context c){main.post(()->{
        init(c);if(!ready||confirmed==null)return;cancelAnimation();enqueue(confirmed,confirmed.profile.power(false));pump();status="Conectado · apagado";
    });}
    static void effect(Context c,int color,int fx,int speed,int duration,String title){
        main.post(()->{
            init(c);Config cfg=new Config(c);
            if(!ready||confirmed==null){ensureSaved(c);return;}
            cancelAnimation();final int generation=animation;
            final Choice ch=confirmed;startTime=SystemClock.elapsedRealtime();endTime=startTime+Math.max(500,duration);
            status="Conectado · "+title;
            enqueue(ch,ch.profile.power(true));enqueueColor(ch,BleEffects.color(color,fx,0,speed),cfg.brightness());pump();
            effectTick=new Runnable(){@Override public void run(){
                if(animation!=generation||!ready||confirmed!=ch)return;
                long now=SystemClock.elapsedRealtime();Config current=new Config(app);
                if(now>=endTime){queue.clear();enqueueColor(ch,current.ambient(),current.brightness());pump();status="Conectado · ambiente";return;}
                if(!writing&&queue.isEmpty()&&fx!=0){enqueueColor(ch,BleEffects.color(color,fx,now-startTime,speed),current.brightness());pump();}
                main.postDelayed(this,250);
            }};
            main.postDelayed(effectTick,250);
        });
    }
    private static void cancelAnimation(){
        animation++;if(effectTick!=null)main.removeCallbacks(effectTick);effectTick=null;queue.clear();
    }
    private static void closeConnection(){
        cancelAnimation();queue.clear();testDone=null;tested=null;trial=null;testedColors.clear();confirmed=null;ready=false;choices.clear();connecting=false;writing=false;
        if(connectTimeout!=null)main.removeCallbacks(connectTimeout);connectTimeout=null;
        if(writeTimeout!=null)main.removeCallbacks(writeTimeout);writeTimeout=null;
        BluetoothGatt old=gatt;gatt=null;
        if(old!=null)try{old.disconnect();old.close();}catch(Exception ignored){try{old.close();}catch(Exception ignored2){}}
    }
    private static void fail(String msg){closeConnection();status=msg;}
}
