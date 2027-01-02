package com.musafirex.gs37.herolauncher;

import java.util.ArrayDeque;

/** GPS-only path/speed estimator; elapsed timestamps in seconds, no step-length fallback. */
final class GS37GpsMetrics {
    static final double MAX_ACCURACY = 15.0, MAX_SPEED = 12.0, MAX_GAP = 20.0, SPEED_WINDOW = 10.0;
    private final ArrayDeque<double[]> speeds = new ArrayDeque<>();
    private double lat, lon, anchorTime, anchorAccuracy, lastFix = Double.NaN, meters;
    private boolean hasFix;
    void reset() { speeds.clear(); lastFix=Double.NaN; meters=0; hasFix=false; }
    boolean hasFix() { return hasFix; }
    double distanceMeters() { return hasFix ? meters : Double.NaN; }
    double lastFixTime() { return lastFix; }

    boolean accept(double time, double latitude, double longitude, double accuracy, double speed) {
        if (!Double.isFinite(time) || time <= 0 || !Double.isFinite(latitude) || !Double.isFinite(longitude)
                || Math.abs(latitude)>90 || Math.abs(longitude)>180 || !Double.isFinite(accuracy)
                || accuracy<=0 || accuracy>MAX_ACCURACY || (hasFix && time<=lastFix)) return false;
        boolean speedValid=Double.isFinite(speed) && speed>=0 && speed<=MAX_SPEED;
        if (!hasFix || time-lastFix>MAX_GAP) {
            setAnchor(time,latitude,longitude,accuracy);
            speeds.clear();
            hasFix=true; lastFix=time;
            if (speedValid) addSpeed(time,speed);
            return true;
        }
        double dt=time-anchorTime, d=distance(lat,lon,latitude,longitude);
        // Do not bridge implausible jumps; keep the last confirmed anchor.
        if (d>MAX_SPEED*dt + Math.max(accuracy,anchorAccuracy)) return false;
        double minMove=Math.max(2, .5*(accuracy+anchorAccuracy));
        if (speedValid && speed<.5) {
            // Valid GNSS speed near zero: reset the anchor to prevent stationary drift.
            setAnchor(time,latitude,longitude,accuracy);
        } else if (d>=minMove) {
            meters+=d;
            if (!speedValid && dt>0) addSpeed(time,Math.min(MAX_SPEED,d/dt));
            setAnchor(time,latitude,longitude,accuracy);
        } else if (!speedValid && dt>MAX_GAP) {
            setAnchor(time,latitude,longitude,accuracy);
        }
        lastFix=time;
        if (speedValid) addSpeed(time,speed);
        return true;
    }

    private void setAnchor(double t,double a,double b,double accuracy) {
        anchorTime=t;lat=a;lon=b;anchorAccuracy=accuracy;
    }
    private void addSpeed(double t,double s) {
        speeds.addLast(new double[]{t,s});
        while(!speeds.isEmpty() && (t-speeds.peekFirst()[0]>SPEED_WINDOW || speeds.size()>60)) speeds.removeFirst();
    }
    double currentSpeed(double now) {
        if (!hasFix || now-lastFix>SPEED_WINDOW) return Double.NaN;
        double sum=0; int count=0;
        for(double[] item:speeds) if(now-item[0]<=SPEED_WINDOW && now>=item[0]) {sum+=item[1];count++;}
        return count==0?Double.NaN:sum/count;
    }
    static double paceSecondsPerKm(double distanceMeters, double elapsedSeconds) {
        return distanceMeters>0 && elapsedSeconds>0 && Double.isFinite(distanceMeters) && Double.isFinite(elapsedSeconds)
                ? elapsedSeconds*1000/distanceMeters : Double.NaN;
    }
    static double paceFromSpeed(double mps) {
        return Double.isFinite(mps) && mps>=.5 ? 1000/mps : Double.NaN;
    }
    static double distance(double lat1,double lon1,double lat2,double lon2) {
        double a=Math.toRadians(lat2-lat1), b=Math.toRadians(lon2-lon1);
        double h=Math.sin(a/2)*Math.sin(a/2)+Math.cos(Math.toRadians(lat1))*Math.cos(Math.toRadians(lat2))*Math.sin(b/2)*Math.sin(b/2);
        return 6371000*2*Math.asin(Math.sqrt(Math.max(0,Math.min(1,h))));
    }
}
