package cn.local.nightbell;

import android.content.SharedPreferences;
import java.util.*;

final class ConfigStore {
    private final SharedPreferences p;
    ConfigStore(SharedPreferences p) {
        this.p=p;
        // The service can receive a notification before the first UI launch after upgrade.
        if(p.contains("name")){
            String legacy=p.getString("name","").trim();
            SharedPreferences.Editor edit=p.edit().remove("name");
            if(!p.contains("names") && Rule.valid(legacy))
                edit.putStringSet("names", Collections.singleton(legacy));
            edit.apply();
        }
    }
    int start(){ return p.getInt("startMinute",Rule.START); }
    int end(){ return p.getInt("endMinute",Rule.END); }
    boolean allDay(){ return p.getBoolean("allDay",false); }
    boolean tapStops(){ return p.getBoolean("tapStops",false); }
    void setTapStops(boolean value){p.edit().putBoolean("tapStops",value).apply();}
    boolean enabled(){ return p.getBoolean("enabled",false); }
    boolean inside(int now){ return Rule.inRange(now,start(),end(),allDay()); }
    boolean setTimes(int start,int end) {
        if(start==end || start<0 || start>=1440 || end<0 || end>=1440) return false;
        p.edit().putInt("startMinute",start).putInt("endMinute",end).apply();
        return true;
    }
    void setAllDay(boolean on){p.edit().putBoolean("allDay",on).apply();}
    void setEnabled(boolean on){p.edit().putBoolean("enabled",on && !names().isEmpty()).apply();}
    Set<String> names(){ return new TreeSet<>(p.getStringSet("names",Collections.emptySet())); }
    boolean change(String old,String replacement){
        Set<String> list=names();
        if(old!=null && !list.remove(old)) return false;
        if(replacement!=null) {
            String s=replacement.trim();
            if(!Rule.valid(s) || !list.add(s)) return false;
        }
        SharedPreferences.Editor edit=p.edit().putStringSet("names",list);
        if(list.isEmpty()) edit.putBoolean("enabled",false);
        edit.apply();
        return true;
    }
}
