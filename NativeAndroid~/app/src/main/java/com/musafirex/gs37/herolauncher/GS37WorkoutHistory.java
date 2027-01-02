package com.musafirex.gs37.herolauncher;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;

/** Private bounded summaries. No coordinate history, cloud transfer or hero save changes. */
final class GS37WorkoutHistory {
    private static final int MAX_RECORDS=100;
    private final SharedPreferences prefs;
    private String status="Local history";
    GS37WorkoutHistory(Context context){prefs=context.getSharedPreferences("gs37_workout_history",Context.MODE_PRIVATE);}
    JSONArray read(){
        try{return new JSONArray(prefs.getString("records","[]"));}
        catch(Exception e){status="History unreadable";return new JSONArray();}
    }
    String status(){return status;}
    void add(GS37ActivityEngine.Mode mode,long started,long seconds,int count,double distance,boolean interrupted){
        try{
            // Refuse to overwrite corrupt storage.
            JSONArray previous=new JSONArray(prefs.getString("records","[]"));
            JSONObject row=new JSONObject();
            row.put("mode",mode.name());row.put("started",started);row.put("seconds",seconds);
            row.put("count",count);row.put("interrupted",interrupted);
            if(Double.isFinite(distance))row.put("distance_m",distance);
            JSONArray all=new JSONArray();all.put(row);
            for(int i=0;i<Math.min(MAX_RECORDS-1,previous.length());i++)all.put(previous.get(i));
            status=prefs.edit().putString("records",all.toString()).commit()?"Local history":"History save failed";
        }catch(Exception e){status="History save failed: "+e.getClass().getSimpleName();}
    }
}
