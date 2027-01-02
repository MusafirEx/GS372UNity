package com.musafirex.gs37.herolauncher;
public final class GS37GpsMetricsTest {
    private static int checks;
    private static void check(boolean test,String label){checks++;if(!test)throw new AssertionError(label);}
    private static void near(double a,double b,double tol,String label){check(Math.abs(a-b)<=tol,label+" "+a+" != "+b);}
    private static double lon(double meters){return Math.toDegrees(meters/6371000);}
    public static void main(String[] args){
        GS37GpsMetrics m=new GS37GpsMetrics();
        check(!m.hasFix()&&Double.isNaN(m.distanceMeters()),"No fix");
        check(!m.accept(1,0,0,30,2),"Reject poor accuracy");
        check(!m.accept(1,0,0,Double.NaN,2),"Reject unknown accuracy");
        check(m.accept(1,0,0,3,3),"First fix");
        near(m.distanceMeters(),0,.001,"First fix does not add distance");
        check(m.accept(2,0,lon(3.1),3,3),"Second fix");
        near(m.distanceMeters(),3.1,.001,"Actual GPS distance");
        check(m.accept(3,0,lon(6.2),3,3),"Third fix");
        near(m.distanceMeters(),6.2,.001,"Path accumulation");
        near(m.currentSpeed(3),3,.001,"Current speed");
        near(GS37GpsMetrics.paceFromSpeed(3),333.333,.001,"Current pace");
        near(GS37GpsMetrics.paceSecondsPerKm(2400,900),375,.001,"6:15 average");
        check(Double.isNaN(GS37GpsMetrics.paceFromSpeed(0)),"Stationary pace unavailable");
        check(Double.isNaN(GS37GpsMetrics.paceSecondsPerKm(0,60)),"Zero distance pace unavailable");
        check(!m.accept(3,0,lon(6),3,3),"Repeated timestamp");
        check(!m.accept(4,0,lon(900),3,3),"Reject jump");
        near(m.distanceMeters(),6.2,.001,"Jump does not add distance");
        check(Double.isNaN(m.currentSpeed(14)),"Stale speed unavailable");
        check(m.accept(30,0,lon(100),3,3),"Fresh fix after gap");
        near(m.distanceMeters(),6.2,.001,"Do not bridge unknown gap");
        check(m.accept(31,0,lon(103.1),3,3),"Movement after gap");
        near(m.distanceMeters(),9.3,.001,"Resume accumulation");
        m.reset();
        check(m.accept(1,0,0,4,0),"Stationary first fix");
        for(int i=2;i<10;i++)check(m.accept(i,0,lon(i%2==0?5:0),4,0),"Stationary drift");
        near(m.distanceMeters(),0,.001,"Stationary drift suppressed");
        m.reset();
        check(m.accept(1,0,0,4,Double.NaN),"Missing receiver speed");
        check(m.accept(2,0,lon(2),4,Double.NaN),"Small displacement");
        check(m.accept(3,0,lon(5),4,Double.NaN),"Sufficient displacement");
        near(m.distanceMeters(),5,.001,"GPS-coordinate fallback only");
        near(m.currentSpeed(3),2.5,.001,"Derived GPS speed");
        near(GS37GpsMetrics.distance(0,179.999,0,-179.999),222.39,.2,"Dateline distance");
        check(!m.accept(4,91,0,3,1),"Reject invalid coordinate");
        check(!m.accept(4,0,181,3,1),"Reject invalid longitude");
        System.out.println("GS37GpsMetricsTest passed: "+checks+" checks");
    }
}
