package cn.local.nightbell;

import android.app.*;
import android.content.*;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;

final class Ring {
    private static final String CHANNEL = "ring";
    private static final int ID = 2107;
    static boolean active, test;
    static String issue = "";
    private static String sourceKey;
    private static long sourceTime;
    private static String currentAction;
    private static MediaPlayer player;
    private static Vibrator vibrator;
    private static final AudioAttributes AUDIO = new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();

    static void channel(Context ctx) {
        NotificationChannel c = new NotificationChannel(CHANNEL,"停铃按钮",NotificationManager.IMPORTANCE_HIGH);
        c.setDescription("响铃时显示手动停止按钮");
        c.setSound(null,null);
        c.enableVibration(false);
        ctx.getSystemService(NotificationManager.class).createNotificationChannel(c);
    }
    static boolean canPost(Context ctx) {
        NotificationManager m = ctx.getSystemService(NotificationManager.class);
        NotificationChannel ch = m.getNotificationChannel(CHANNEL);
        return m.areNotificationsEnabled() && ch != null && ch.getImportance() != NotificationManager.IMPORTANCE_NONE;
    }
    static boolean matchesSource(String key, long time){
        return active && !test && sourceKey!=null && sourceKey.equals(key) && sourceTime==time;
    }
    static void stopFromNotification(Context c, Intent i){
        if(currentAction!=null && currentAction.equals(i.getAction())){
            if(!i.getBooleanExtra("body",false) || new ConfigStore(Listener.prefs(c)).tapStops()) stop(c);
        } else if(!active){
            c.getSystemService(NotificationManager.class).cancel(ID);
        }
    }
    static void updateNotification(Context c){
        if(!active) return;
        try {show(c);} catch(RuntimeException e){issue="请用应用内按钮停铃";}
    }
    private static void show(Context c) {
        boolean tap=new ConfigStore(Listener.prefs(c)).tapStops();
        PendingIntent open = PendingIntent.getActivity(c,0,new Intent(c,Home.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE);
        Intent action=new Intent(c,Stop.class).setAction(currentAction);
        PendingIntent stop=PendingIntent.getBroadcast(c,1,action,PendingIntent.FLAG_IMMUTABLE);
        PendingIntent body=tap?PendingIntent.getBroadcast(c,2,new Intent(action).putExtra("body",true),
                PendingIntent.FLAG_IMMUTABLE):open;
        String caption=tap?"点此通知即可停止本次响铃和振动":"点「停止响铃」结束本次提醒";
        Notification n = new Notification.Builder(c,CHANNEL)
                .setSmallIcon(R.drawable.bell).setColor(0xFF168A79)
                .setCategory(Notification.CATEGORY_ALARM).setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentTitle(test ? "正在试响" : "特别关心 · 收到微信通知")
                .setContentText(issue.isEmpty() ? caption : issue)
                .setContentIntent(body).setDeleteIntent(stop).setOngoing(true).setOnlyAlertOnce(true)
                .addAction(new Notification.Action.Builder(null,"停止响铃",stop).build()).build();
        c.getSystemService(NotificationManager.class).notify(ID,n);
    }
    // All entry points run on the application main thread, including the bound listener.
    static void startPreview(Context context) { start(context,true,null,0); }
    static void startForMessage(Context context,String key,long time) { start(context,false,key,time); }
    private static void start(Context context, boolean preview, String key, long time) {
        if (active) return;
        Context c = context.getApplicationContext();
        channel(c);
        if (!canPost(c)) { issue = "请先开启停铃通知"; return; }
        sourceKey=key;
        sourceTime=time;
        // A delayed tap from an older alarm must never silence a newer one.
        currentAction="cn.local.nightbell.STOP."+java.util.UUID.randomUUID().toString();
        active = true;
        test = preview;
        issue = "";
        try { show(c); } catch (RuntimeException e) {
            active = false;
            sourceKey=null; currentAction=null; sourceTime=0;
            issue = "无法显示停铃按钮，请检查通知权限";
            return;
        }
        try {
            vibrator = c.getSystemService(Vibrator.class);
            if (vibrator != null) vibrator.vibrate(VibrationEffect.createWaveform(new long[]{0,500,450,350,1100},0),AUDIO);
        } catch (RuntimeException ignored) {}
        play(c,0);
    }
    private static void play(Context c, int pos) {
        Uri[] tones = { Settings.System.DEFAULT_ALARM_ALERT_URI, Settings.System.DEFAULT_RINGTONE_URI,
                Settings.System.DEFAULT_NOTIFICATION_URI };
        if (pos >= tones.length) {
            issue = "铃声不可用，请重新选择系统默认闹铃";
            try { show(c); } catch (RuntimeException ignored) {}
            return;
        }
        try {
            MediaPlayer mp = new MediaPlayer();
            player = mp;
            mp.setAudioAttributes(AUDIO);
            mp.setWakeMode(c,PowerManager.PARTIAL_WAKE_LOCK);
            mp.setLooping(true);
            mp.setOnErrorListener((m,what,extra) -> { failed(c,m,pos); return true; });
            mp.setOnPreparedListener(m -> {
                if (active && player == m) {
                    try { m.start(); } catch (RuntimeException ex) { failed(c,m,pos); }
                }
            });
            mp.setDataSource(c,tones[pos]);
            mp.prepareAsync();
        } catch (Exception e) { failed(c,player,pos); }
    }
    private static void failed(Context c, MediaPlayer m, int pos) {
        if (!active || m != player) return;
        player = null;
        if (m != null) try { m.release(); } catch (RuntimeException ignored) {}
        play(c,pos+1);
    }
    static void stop(Context c) {
        active = false;
        sourceKey=null; sourceTime=0; currentAction=null;
        MediaPlayer m = player;
        player = null;
        if (m != null) try { m.release(); } catch (RuntimeException ignored) {}
        if (vibrator != null) try { vibrator.cancel(); } catch (RuntimeException ignored) {}
        vibrator = null;
        c.getSystemService(NotificationManager.class).cancel(ID);
    }
}
