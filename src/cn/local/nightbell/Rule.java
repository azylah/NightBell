package cn.local.nightbell;

import java.util.Set;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.time.LocalTime;

final class Rule {
    static final String WECHAT = "com.tencent.mm";
    static final int START = 21*60, END = 7*60;
    static int now() { return LocalTime.now().toSecondOfDay()/60; }
    static String clock(int time) { return String.format(Locale.ROOT,"%02d:%02d",time/60,time%60); }
    static boolean inRange(int minute, int start, int end, boolean allDay) {
        if (minute<0 || minute>=1440) return false;
        if (allDay) return true;
        if (start<0 || start>=1440 || end<0 || end>=1440 || start==end) return false;
        return start<end ? minute>=start && minute<end : minute>=start || minute<end;
    }
    static boolean valid(String name) {
        return name != null && !name.trim().isEmpty() && !"微信".equalsIgnoreCase(name.trim())
                && !"WeChat".equalsIgnoreCase(name.trim()) && !"Weixin".equalsIgnoreCase(name.trim())
                && !name.contains("\n") && !name.contains("\r");
    }
    static boolean eligible(boolean enabled, boolean inRange, String app, boolean excluded) {
        return enabled && inRange && WECHAT.equals(app) && !excluded;
    }
    static boolean matches(Set<String> names, CharSequence title) {
        return title!=null && names.contains(title.toString());
    }
    // A burst from several contacts can include repeated notification callbacks.
    private final LinkedHashMap<String,Long> recent=new LinkedHashMap<>(64,0.75f,true);
    boolean fresh(String key,long post) {
        Long old=recent.get(key);
        if (old!=null && old>=post) return false;
        recent.put(key,post);
        if(recent.size()>64) recent.remove(recent.keySet().iterator().next());
        return true;
    }
}
