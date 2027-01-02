package com.musafirex.gs37.herolauncher;

import android.Manifest;
import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothServerSocket;
import android.bluetooth.BluetoothSocket;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;

/** Offline QR invitation, secure classic RFCOMM, hero handshake and Ready exchange.
 * This is a connectivity prototype; no combat outcome or evolution reward is simulated. */
@SuppressWarnings("deprecation")
public final class GS37BattleActivity extends Activity {
    private static final int PERMISSION=381,ENABLE=382,DISCOVERABLE=383;
    private static final int BG=0xff000000,INK=0xffe8f5f4,ACCENT=0xff55c9cf,PANEL=0xff173448;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Set<String> candidates=new HashSet<>();
    private BluetoothAdapter adapter;
    private LinearLayout root,body;
    private TextView status;
    private Button readyButton;
    private GS37QrPreview preview;
    private GS37BattleProtocol.Session invitation;
    private GS37BattleProtocol.Peer peer;
    private volatile BluetoothSocket socket;
    private volatile BluetoothServerSocket server;
    private volatile DataOutputStream stream;
    private volatile int generation;
    private boolean discovering,receiverRegistered,localReady,remoteReady,diagnostic;
    private enum Screen { MENU,HOST,SCAN,DISCOVERY,LINK,DIAGNOSTIC }
    private Screen screen=Screen.MENU;
    private final BroadcastReceiver receiver=new BroadcastReceiver(){
        @Override public void onReceive(Context context,Intent intent){
            if(screen!=Screen.DISCOVERY)return;
            if(BluetoothDevice.ACTION_FOUND.equals(intent.getAction())){
                BluetoothDevice d=intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);if(d!=null)addCandidate(d);
            }else if(BluetoothAdapter.ACTION_DISCOVERY_FINISHED.equals(intent.getAction())){
                discovering=false;if(status!=null)status.setText(candidates.isEmpty()?"Host not found. Check Show QR is still open.":"Select the matching Host.");
            }
        }
    };
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        BluetoothManager manager=(BluetoothManager)getSystemService(BLUETOOTH_SERVICE);
        adapter=manager==null?null:manager.getAdapter();
        diagnostic=getIntent().getBooleanExtra("diagnostic",false);
        if(diagnostic)showDiagnostic();else showMenu();
    }
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView label(String value,int size,int color){TextView v=new TextView(this);v.setText(value);v.setTextColor(color);v.setTextSize(size);v.setGravity(Gravity.CENTER);return v;}
    private void layout(Screen next,String title,boolean scroll){
        stopPreview();screen=next;
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(7),dp(5),dp(7),dp(5));root.setBackgroundColor(BG);
        root.addView(label(title,18,ACCENT),new LinearLayout.LayoutParams(-1,dp(30)));
        body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);
        if(scroll){ScrollView v=new ScrollView(this);v.addView(body);root.addView(v,new LinearLayout.LayoutParams(-1,0,1));}
        else root.addView(body,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(root);status=null;readyButton=null;
    }
    private Button button(String caption,Runnable action){
        Button b=new Button(this);b.setAllCaps(false);b.setText(caption);b.setTextColor(INK);b.setBackgroundColor(PANEL);b.setTextSize(14);
        b.setOnClickListener(v->action.run());LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(45));lp.bottomMargin=dp(4);body.addView(b,lp);return b;
    }
    private void status(String value){status=label(value,13,INK);body.addView(status);}
    private void setStatus(String value){if(status!=null)status.setText(value);}
    private GS37BattleProtocol.Peer localHero(){
        GS37HeroProgress h=GS37StepCounter.shared(this).getHero();
        return h==null?null:new GS37BattleProtocol.Peer(BuildConfig.PACK_ID,h.phase());
    }
    private void showMenu(){
        cancel();layout(Screen.MENU,"BATTLE",false);
        button("SHOW QR",()->{if(check(true,false))requestHost();});
        button("READ QR",()->{if(check(false,true))scanQr();});
        status("Local Bluetooth • no Internet\nConnect and exchange Ready");
    }
    private boolean granted(String p){return checkSelfPermission(p)==PackageManager.PERMISSION_GRANTED;}
    private boolean check(boolean host,boolean camera){
        if(adapter==null){setStatus("Bluetooth not exposed");return false;}
        if(localHero()==null&&!diagnostic){setStatus("Hero save unavailable");return false;}
        ArrayList<String> needed=new ArrayList<>();
        if(Build.VERSION.SDK_INT>=31){
            if(!granted(Manifest.permission.BLUETOOTH_CONNECT))needed.add(Manifest.permission.BLUETOOTH_CONNECT);
            if(!granted(Manifest.permission.BLUETOOTH_SCAN))needed.add(Manifest.permission.BLUETOOTH_SCAN);
            if(host&&!granted(Manifest.permission.BLUETOOTH_ADVERTISE))needed.add(Manifest.permission.BLUETOOTH_ADVERTISE);
        }else if(!host&&!granted(Manifest.permission.ACCESS_FINE_LOCATION))needed.add(Manifest.permission.ACCESS_FINE_LOCATION);
        if(camera&&!granted(Manifest.permission.CAMERA))needed.add(Manifest.permission.CAMERA);
        if(!needed.isEmpty()){requestPermissions(needed.toArray(new String[0]),PERMISSION);return false;}
        try{if(!adapter.isEnabled()){startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE),ENABLE);return false;}}
        catch(RuntimeException ex){setStatus("Bluetooth enable unavailable");return false;}
        return true;
    }
    private void requestHost(){
        try{startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION,120),DISCOVERABLE);}
        catch(RuntimeException ex){setStatus("Discoverability unavailable");}
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results){
        super.onRequestPermissionsResult(request,permissions,results);
        if(request==PERMISSION){if(diagnostic)showDiagnostic();Toast.makeText(this,"Permissions updated. Tap again.",Toast.LENGTH_SHORT).show();}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==DISCOVERABLE){if(result>0)startHost(result);else setStatus("Discoverability denied");}
        else if(request==ENABLE){if(diagnostic)showDiagnostic();else setStatus("Bluetooth updated. Tap again.");}
    }
    private Bitmap qr(String value)throws Exception{
        BitMatrix m=new QRCodeWriter().encode(value,BarcodeFormat.QR_CODE,240,240);
        int[] pixels=new int[m.getWidth()*m.getHeight()];
        for(int y=0;y<m.getHeight();y++)for(int x=0;x<m.getWidth();x++)pixels[y*m.getWidth()+x]=m.get(x,y)?Color.BLACK:Color.WHITE;
        Bitmap bitmap=Bitmap.createBitmap(m.getWidth(),m.getHeight(),Bitmap.Config.RGB_565);bitmap.setPixels(pixels,0,m.getWidth(),0,0,m.getWidth(),m.getHeight());return bitmap;
    }
    private void startHost(int duration){
        cancel();
        final GS37BattleProtocol.Session session;
        final GS37BattleProtocol.Peer local=localHero();
        try{session=GS37BattleProtocol.create(adapter.getName());}
        catch(RuntimeException ex){setStatus("Bluetooth name unavailable");return;}
        if(local==null){setStatus("Hero save unavailable");return;}
        invitation=session;layout(Screen.HOST,"SHOW QR",false);
        try{
            ImageView image=new ImageView(this);image.setImageBitmap(qr(session.qr()));image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            body.addView(image,new LinearLayout.LayoutParams(-1,0,1));
        }catch(Exception ex){status("QR creation failed");return;}
        status("Starting host…");
        int gen=++generation;
        new Thread(()->{
            BluetoothServerSocket listener=null;
            try{
                listener=adapter.listenUsingRfcommWithServiceRecord("GS37 Battle",session.service);
                if(!publishServer(gen,listener)){listener.close();return;}ui(gen,()->setStatus("Scan this QR on the other watch"));
                BluetoothSocket connected=listener.accept(Math.min(120,Math.max(1,duration))*1000);
                listener.close();synchronized(this){if(server==listener)server=null;}
                if(!publishSocket(gen,connected)){connected.close();return;}
                exchange(gen,session,local,true,connected);
            }catch(Exception ex){failure(gen,"Host connection ended");}
            finally{if(listener!=null)try{listener.close();}catch(IOException ignored){}}
        },"GS37-host").start();
    }
    private void scanQr(){
        layout(Screen.SCAN,"READ QR",false);status("Point camera at Host QR");
        preview=new GS37QrPreview(this,new GS37QrPreview.Callback(){
            @Override public void result(String text){
                if(screen!=Screen.SCAN)return;
                try{invitation=GS37BattleProtocol.parse(text);discover();}
                catch(RuntimeException e){setStatus("Not a compatible Battle QR");}
            }
            @Override public void error(String message){setStatus(message);}
        });
        body.addView(preview,new LinearLayout.LayoutParams(-1,0,1));
    }
    private void discover(){
        GS37BattleProtocol.Session session=invitation;
        if(session==null)return;
        layout(Screen.DISCOVERY,"FIND HOST",true);status("Searching for "+session.host);
        candidates.clear();
        try{
            for(BluetoothDevice d:adapter.getBondedDevices())addCandidate(d);
            IntentFilter f=new IntentFilter(BluetoothDevice.ACTION_FOUND);f.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED);
            if(Build.VERSION.SDK_INT>=33)registerReceiver(receiver,f,Context.RECEIVER_EXPORTED);else registerReceiver(receiver,f);
            receiverRegistered=true;discovering=adapter.startDiscovery();
            if(!discovering)setStatus(candidates.isEmpty()?"Discovery unavailable. Enable Bluetooth and Location.":"Select matching Host.");
        }catch(RuntimeException e){setStatus("Discovery unavailable");}
    }
    private void addCandidate(BluetoothDevice device){
        try{
            if(invitation==null||!invitation.host.equals(device.getName())||!candidates.add(device.getAddress()))return;
            String addr=device.getAddress();button("Connect "+invitation.host+" • "+addr.substring(Math.max(0,addr.length()-5)),()->connect(device));
            setStatus("Select matching Host; Android may ask to pair.");
        }catch(RuntimeException ignored){}
    }
    private void stopDiscovery(){
        if(discovering&&adapter!=null)try{adapter.cancelDiscovery();}catch(RuntimeException ignored){}discovering=false;
        if(receiverRegistered){try{unregisterReceiver(receiver);}catch(RuntimeException ignored){}receiverRegistered=false;}
    }
    private void connect(BluetoothDevice device){
        GS37BattleProtocol.Session session=invitation;GS37BattleProtocol.Peer local=localHero();if(session==null||local==null)return;
        stopDiscovery();layout(Screen.LINK,"CONNECTING",false);status("Connecting to Host…");
        int gen=++generation;
        new Thread(()->{
            try{
                BluetoothSocket connected=device.createRfcommSocketToServiceRecord(session.service);
                if(!publishSocket(gen,connected)){connected.close();return;}
                connected.connect();
                if(gen!=generation){connected.close();return;}
                exchange(gen,session,local,false,connected);
            }catch(Exception ex){failure(gen,"Connection failed. Try Show QR again.");}
        },"GS37-client").start();
        handler.postDelayed(()->{if(gen==generation&&stream==null)failure(gen,"Connection timed out");},30000);
    }
    private void exchange(int gen,GS37BattleProtocol.Session session,GS37BattleProtocol.Peer local,boolean host,BluetoothSocket connected)throws Exception{
        ui(gen,()->setStatus("Verifying session…"));
        handler.postDelayed(()->{if(gen==generation&&stream==null)failure(gen,"Handshake timed out");},20000);
        DataInputStream input=new DataInputStream(connected.getInputStream());
        DataOutputStream output=new DataOutputStream(connected.getOutputStream());
        GS37BattleProtocol.Peer other;
        if(host){other=GS37BattleProtocol.parseHello(session,input.readUTF());output.writeUTF(GS37BattleProtocol.hello(session,local));output.flush();}
        else {output.writeUTF(GS37BattleProtocol.hello(session,local));output.flush();other=GS37BattleProtocol.parseHello(session,input.readUTF());}
        synchronized(this){if(gen!=generation){connected.close();return;}stream=output;}
        ui(gen,()->showLink(other));
        while(gen==generation){
            String message=input.readUTF();
            if(!"READY".equals(message))throw new IOException("Invalid battle command");
            ui(gen,()->{remoteReady=true;updateReady();});
        }
    }
    private void showLink(GS37BattleProtocol.Peer other){
        peer=other;localReady=remoteReady=false;layout(Screen.LINK,"BATTLE LINK",false);
        status("Connected\nOpponent: "+other.label());readyButton=button("READY",()->{
            if(localReady||stream==null)return;localReady=true;updateReady();int gen=generation;DataOutputStream out=stream;
            new Thread(()->{try{synchronized(out){out.writeUTF("READY");out.flush();}}catch(IOException ex){failure(gen,"Connection lost");}},"GS37-ready").start();
        });
    }
    private void updateReady(){
        if(peer==null)return;
        setStatus("Connected • "+peer.label()+"\nYou: "+(localReady?"Ready":"Waiting")+" | Opponent: "+(remoteReady?"Ready":"Waiting")+
                (localReady&&remoteReady?"\nLink verified. Combat rules pending.":""));
        if(readyButton!=null)readyButton.setEnabled(!localReady);
    }
    private void ui(int gen,Runnable action){handler.post(()->{if(gen==generation&&!isFinishing())action.run();});}
    private void failure(int gen,String message){ui(gen,()->{cancel();layout(Screen.LINK,"BATTLE LINK",false);status(message);button("Retry",this::showMenu);});}
    private void stopPreview(){if(preview!=null){preview.close();preview=null;}}
    private synchronized boolean publishServer(int gen,BluetoothServerSocket value){if(gen!=generation)return false;server=value;return true;}
    private synchronized boolean publishSocket(int gen,BluetoothSocket value){if(gen!=generation)return false;socket=value;return true;}
    private synchronized void cancel(){
        generation++;stopDiscovery();stopPreview();stream=null;peer=null;invitation=null;localReady=remoteReady=false;
        BluetoothSocket s=socket;socket=null;if(s!=null)try{s.close();}catch(IOException ignored){}
        BluetoothServerSocket b=server;server=null;if(b!=null)try{b.close();}catch(IOException ignored){}
    }
    private void showDiagnostic(){
        cancel();layout(Screen.DIAGNOSTIC,"BLUETOOTH TEST",true);
        String info="Adapter: "+(adapter==null?"Unavailable":"Available");
        try{if(adapter!=null&&(Build.VERSION.SDK_INT<31||granted(Manifest.permission.BLUETOOTH_CONNECT)))
            info+="\nEnabled: "+adapter.isEnabled()+"\nName: "+adapter.getName()+"\nBonded: "+adapter.getBondedDevices().size();
        }catch(RuntimeException ignored){}
        info+="\nClassic feature: "+getPackageManager().hasSystemFeature(PackageManager.FEATURE_BLUETOOTH)
                +"\nBLE feature: "+getPackageManager().hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)
                +"\nCamera: "+getPackageManager().hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY);
        status(info);button("Test RFCOMM listener",()->{
            if(!check(true,false))return;
            int gen=generation;new Thread(()->{
                try(BluetoothServerSocket test=adapter.listenUsingRfcommWithServiceRecord("GS37 test",java.util.UUID.randomUUID())){
                    ui(gen,()->setStatus("RFCOMM listener available.\nUse Battle Show QR / Read QR to test two watches."));
                }catch(Exception ex){ui(gen,()->setStatus("RFCOMM unavailable: "+ex.getClass().getSimpleName()));}
            },"GS37-bt-test").start();
        });
    }
    @Override protected void onResume(){super.onResume();if(preview!=null)preview.resume();}
    @Override protected void onPause(){if(preview!=null)preview.pause();super.onPause();}
    @Override protected void onDestroy(){cancel();handler.removeCallbacksAndMessages(null);super.onDestroy();}
    @Override public void onBackPressed(){if(screen==Screen.MENU||screen==Screen.DIAGNOSTIC){finish();}else showMenu();}
}
