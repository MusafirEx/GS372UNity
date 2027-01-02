package com.musafirex.gs37.herolauncher;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.GnssStatus;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.util.Locale;

/** An explicit GPS_PROVIDER subscription. Diagnostic and workout instances are independent. */
final class GS37GpsReader {
    private final Context context;
    private final LocationManager manager;
    final GS37GpsMetrics metrics = new GS37GpsMetrics();
    private LocationListener listener;
    private GnssStatus.Callback satellitesCallback;
    private String status="Not started";
    private double lastAccuracy=Double.NaN, rawSpeed=Double.NaN;
    private int satellites=-1, used=-1, fixes, accepted;
    private double lastRawTime=Double.NaN, startTime, observedInterval=Double.NaN;
    GS37GpsReader(Context c) { context=c.getApplicationContext(); manager=(LocationManager)context.getSystemService(Context.LOCATION_SERVICE); }
    static double now() { return SystemClock.elapsedRealtimeNanos()/1e9; }
    boolean running() { return listener!=null; }
    String availability() {
        try {
            if(manager==null || !manager.getAllProviders().contains(LocationManager.GPS_PROVIDER)) return "GPS provider unavailable";
            if(!manager.isProviderEnabled(LocationManager.GPS_PROVIDER)) return "GPS disabled in Android settings";
            if(context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED) return "Precise location permission needed";
            return null;
        } catch(RuntimeException e) { return "GPS unavailable: "+e.getClass().getSimpleName(); }
    }
    void reset() {
        stop(); metrics.reset(); status="Not started"; satellites=used=-1; fixes=accepted=0;
        lastAccuracy=rawSpeed=lastRawTime=observedInterval=Double.NaN;
    }
    void fail(String why) { reset(); status=why; }
    boolean start() {
        reset();
        String why=availability(); if(why!=null){status=why; return false;}
        startTime=now(); status="Waiting for GPS fix";
        LocationListener candidate=new LocationListener(){
            @Override public void onLocationChanged(Location l) {
                if(listener!=this || l==null || !LocationManager.GPS_PROVIDER.equals(l.getProvider())) return;
                double t=l.getElapsedRealtimeNanos()/1e9;
                if(t<startTime || now()-t>10 || t>now()+1 || (!Double.isNaN(lastRawTime)&&t<=lastRawTime)) return;
                if(Double.isFinite(lastRawTime)){
                    double delta=t-lastRawTime;
                    observedInterval=Double.isFinite(observedInterval)?observedInterval*.8+delta*.2:delta;
                }
                fixes++;lastRawTime=t;lastAccuracy=l.hasAccuracy()?l.getAccuracy():Double.NaN;
                rawSpeed=l.hasSpeed()?l.getSpeed():Double.NaN;
                double speed=l.hasSpeed() && (!l.hasSpeedAccuracy() || l.getSpeedAccuracyMetersPerSecond()<=2.5) ? l.getSpeed():Double.NaN;
                if(metrics.accept(t,l.getLatitude(),l.getLongitude(),lastAccuracy,speed)) {accepted++;status="GPS fix";} else status="Poor GPS fix / sample rejected";
            }
            @Override public void onStatusChanged(String provider,int state,Bundle extras){}
            @Override public void onProviderEnabled(String provider){if(listener==this)status="Waiting for GPS fix";}
            @Override public void onProviderDisabled(String provider){if(listener==this)status="GPS disabled";}
        };
        listener=candidate;
        try {
            manager.requestLocationUpdates(LocationManager.GPS_PROVIDER,1000L,0f,candidate,Looper.getMainLooper());
        } catch(RuntimeException e){stop();status="GPS request failed: "+e.getClass().getSimpleName();return false;}
        try {
            satellitesCallback=new GnssStatus.Callback(){
                @Override public void onSatelliteStatusChanged(GnssStatus gnss){
                    if(satellitesCallback!=this || !running())return;
                    satellites=gnss.getSatelliteCount();used=0;
                    for(int i=0;i<satellites;i++)if(gnss.usedInFix(i))used++;
                }
            };
            if(!manager.registerGnssStatusCallback(satellitesCallback,new Handler(Looper.getMainLooper())))satellitesCallback=null;
        }catch(RuntimeException e){satellitesCallback=null;}
        return true;
    }
    void stop() {
        LocationListener old=listener;listener=null;
        GnssStatus.Callback callback=satellitesCallback;satellitesCallback=null;
        if(manager!=null){
            if(old!=null)try{manager.removeUpdates(old);}catch(RuntimeException ignored){}
            if(callback!=null)try{manager.unregisterGnssStatusCallback(callback);}catch(RuntimeException ignored){}
        }
        if(old!=null)status=metrics.hasFix()?"GPS stopped":"Stopped without GPS fix";
    }
    String status() {
        if(running()){
            String why=availability();if(why!=null)return why;
            if(metrics.hasFix()&&now()-metrics.lastFixTime()>10)return "GPS signal lost";
        }
        return status;
    }
    double speed() { return running()?metrics.currentSpeed(now()):Double.NaN; }
    String diagnostic() {
        String available=availability();
        return "GPS provider: "+(available==null?"Available":available)
                +"\nStatus: "+status()+"\nAccuracy: "+number(lastAccuracy," m")
                +"\nSatellites: "+(satellites<0?"N/A":used+" used / "+satellites+" visible")
                +"\nFixes: "+fixes+" / "+accepted+" accepted"
                +"\nRequested interval: 1 s"
                +"\nObserved interval: "+number(observedInterval," s")
                +"\nLast fix age: "+number(Double.isNaN(lastRawTime)?Double.NaN:Math.max(0,now()-lastRawTime)," s")
                +"\nRaw speed: "+number(rawSpeed*3.6," km/h")
                +"\nFiltered speed: "+number(speed()*3.6," km/h")
                +"\nGPS distance: "+number(metrics.distanceMeters()/1000," km");
    }
    private static String number(double v,String unit){return Double.isFinite(v)?String.format(Locale.ROOT,"%.2f%s",v,unit):"N/A";}
}
