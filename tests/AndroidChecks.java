package cn.local.nightbell;

import org.junit.*;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import android.app.*;
import android.content.*;
import android.os.*;
import android.service.notification.StatusBarNotification;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.TimeZone;
import java.time.*;
import org.robolectric.shadows.ShadowMediaPlayer;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35, qualifiers="zh-rCN-w384dp-h840dp")
public class AndroidChecks {
    private Home home;
    private Listener listener;
    private NotificationManager manager;
    private TimeZone orig;
    @Before public void start(){
        orig=TimeZone.getDefault();
        // Each scenario starts a virtual timeline with independent notification timestamps.
        java.util.Map<?,?> prior=org.robolectric.util.ReflectionHelpers.getField(Listener.rule,"recent");
        prior.clear();
        int h=LocalTime.now(ZoneOffset.UTC).getHour();
        int diff=23-h;
        if(diff>12)diff-=24;
        TimeZone.setDefault(TimeZone.getTimeZone(ZoneOffset.ofHours(diff)));
        assertTrue(Rule.inRange(Rule.now(),Rule.START,Rule.END,false));
        Listener.prefs(RuntimeEnvironment.getApplication()).edit().clear().putString("name","小鱼").putBoolean("enabled",true).commit();
        home=Robolectric.buildActivity(Home.class).setup().get();
        manager=home.getSystemService(NotificationManager.class);
        listener=Robolectric.buildService(Listener.class).create().get();
        listener.onListenerConnected();

        ShadowMediaPlayer.addMediaInfo(org.robolectric.shadows.util.DataSource.toDataSource(home,
            Settings.System.DEFAULT_ALARM_ALERT_URI),new ShadowMediaPlayer.MediaInfo(3000,5));
    }
    @After public void cleanup(){
        if(home!=null) Ring.stop(home);
        TimeZone.setDefault(orig);
    }
    private StatusBarNotification post(String pkg,String title,boolean group,long when){
        Notification n=new Notification.Builder(home,"mock").setContentTitle(title).setContentText("小鱼")
           .setSmallIcon(R.drawable.bell).setGroupSummary(group).build();
        if(group) n.flags|=Notification.FLAG_GROUP_SUMMARY;
        return new StatusBarNotification(pkg,pkg,6,null,12000,20,0,n,android.os.Process.myUserHandle(),when);
    }
    @Test public void filterAndStop() throws Exception {
        listener.onNotificationPosted(post("org.example","小鱼",false,1));
        listener.onNotificationPosted(post("com.tencent.mm","小鱼同学",false,2));
        listener.onNotificationPosted(post("com.tencent.mm","小鱼",true,3));
        listener.onNotificationPosted(post("com.tencent.mm","微信",false,4));
        assertFalse(Ring.active);
        StatusBarNotification good=post("com.tencent.mm","小鱼",false,5);
        listener.onNotificationPosted(good);
        assertTrue(Ring.issue,Ring.active);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100));
        assertEquals("",Ring.issue);
        assertTrue(((android.media.MediaPlayer)org.robolectric.util.ReflectionHelpers.getStaticField(Ring.class,"player")).isPlaying());
        assertTrue(((android.media.MediaPlayer)org.robolectric.util.ReflectionHelpers.getStaticField(Ring.class,"player")).isLooping());
        assertEquals(1,manager.getActiveNotifications().length);
        Notification n=manager.getActiveNotifications()[0].getNotification();
        assertEquals("停止响铃",n.actions[0].title.toString());
        assertEquals(Stop.class.getName(),Shadows.shadowOf(n.actions[0].actionIntent).getSavedIntent().getComponent().getClassName());
        deliver(n.actions[0].actionIntent);
        assertFalse(Ring.active);
        assertEquals(0,manager.getActiveNotifications().length);
        listener.onNotificationPosted(good);
        assertFalse(Ring.active);
        listener.onNotificationPosted(post("com.tencent.mm","小鱼",false,6));
        assertTrue(Ring.active);
    }
    @Test public void preview() {
        assertNotNull(home.findViewById(121));
        assertTrue(Ring.canPost(home));
        Ring.startPreview(home);
        assertTrue(Ring.active && Ring.test);
        Ring.stop(home);
        assertFalse(Ring.active);
    }
    @Test public void upgradeAndManyNames() {
        SharedPreferences p=Listener.prefs(home);
        assertFalse(p.contains("name"));
        ConfigStore c=new ConfigStore(p);
        assertTrue(c.enabled());
        assertTrue(c.names().contains("小鱼"));
        assertEquals(1260,c.start());assertEquals(420,c.end());assertFalse(c.allDay());
        assertFalse(c.change(null,"小鱼 "));
        assertTrue(c.change(null,"小雨"));
        assertTrue(c.change(null,"有, 逗号"));
        assertFalse(c.change("小雨","小鱼"));
        assertEquals(3,new ConfigStore(p).names().size());
        listener.onNotificationPosted(post(Rule.WECHAT,"小雨",false,21));
        assertTrue(Ring.active);Ring.stop(home);
        assertTrue(c.change("小雨","新名字"));
        listener.onNotificationPosted(post(Rule.WECHAT,"小雨",false,22));
        assertFalse(Ring.active);
        listener.onNotificationPosted(post(Rule.WECHAT,"新名字",false,23));
        assertTrue(Ring.active);Ring.stop(home);
        assertTrue(c.change("新名字",null));
        assertTrue(c.change("小鱼",null));
        assertTrue(c.change("有, 逗号",null));
        assertFalse(c.enabled()); assertTrue(c.names().isEmpty());
        assertTrue(c.change(null,"小鱼"));
        assertFalse(c.enabled());
    }
    @Test public void timesAndFullDay() {
        ConfigStore c=new ConfigStore(Listener.prefs(home));
        assertTrue(c.setTimes(555,1060));
        assertFalse(c.setTimes(400,400));
        assertEquals(555,c.start());
        assertFalse(c.inside(554));assertTrue(c.inside(555));assertTrue(c.inside(1059));assertFalse(c.inside(1060));
        listener.onNotificationPosted(post(Rule.WECHAT,"小鱼",false,31));assertFalse(Ring.active);
        c.setAllDay(true);
        listener.onNotificationPosted(post(Rule.WECHAT,"小鱼",false,32));assertTrue(Ring.active);
        Ring.stop(home);
        c.setAllDay(false);
        assertFalse(c.inside(Rule.now()));
        assertEquals(1060,new ConfigStore(Listener.prefs(home)).end());
    }
    private <T> T field(String s) {
        return org.robolectric.util.ReflectionHelpers.getField(home,s);
    }
    private <T extends View> T locate(View parent,Class<T> type) {
        if(type.isInstance(parent)) return type.cast(parent);
        if(parent instanceof ViewGroup){
            ViewGroup v=(ViewGroup)parent;
            for(int i=0;i<v.getChildCount();i++){
                T item=locate(v.getChildAt(i),type);
                if(item!=null)return item;
            }
        }
        return null;
    }
    private AlertDialog dialog(){
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        return (AlertDialog)org.robolectric.shadows.ShadowDialog.getLatestDialog();
    }
    @Test public void timePickerAndSwitch(){
        ConfigStore c=new ConfigStore(Listener.prefs(home));
        Button from=field("from"), until=field("until");
        Switch control=field("allDay");
        assertEquals("21:00",from.getText().toString());
        from.performClick();
        TimePickerDialog picker=(TimePickerDialog)dialog();
        picker.updateTime(22,37);picker.getButton(-1).performClick();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertEquals(1357,c.start()); assertEquals("22:37",from.getText().toString());
        until.performClick(); picker=(TimePickerDialog)dialog();
        picker.updateTime(6,12);picker.getButton(-1).performClick();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertEquals(372,c.end());
        control.performClick(); assertTrue(c.allDay());assertFalse(from.isEnabled());
        control.performClick(); assertFalse(c.allDay());assertTrue(from.isEnabled());assertEquals(1357,c.start());
    }
    @Test public void contactDialogs(){
        ConfigStore c=new ConfigStore(Listener.prefs(home));
        home.findViewById(121).performClick();
        AlertDialog d=dialog();
        locate(d.getWindow().getDecorView(), EditText.class).setText("新的好友");
        d.getButton(-1).performClick();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertTrue(c.names().contains("新的好友"));
        LinearLayout list=field("people");
        assertEquals(2,list.getChildCount());
        LinearLayout item=(LinearLayout)list.getChildAt(0);
        String first=((TextView)item.getChildAt(0)).getText().toString();
        item.getChildAt(1).performClick();
        d=dialog();
        locate(d.getWindow().getDecorView(), EditText.class).setText("另一个备注");
        d.getButton(-1).performClick();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertTrue(c.names().contains("另一个备注"));assertFalse(c.names().contains(first));
        ((LinearLayout)list.getChildAt(0)).getChildAt(2).performClick();
        dialog().getButton(-1).performClick();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertEquals(1,c.names().size());assertEquals(1,list.getChildCount());
    }
    private Notification notification(){
        assertEquals(1,manager.getActiveNotifications().length);
        return manager.getActiveNotifications()[0].getNotification();
    }
    private void deliver(PendingIntent pending){
        Intent i=Shadows.shadowOf(pending).getSavedIntent();
        assertEquals(Stop.class.getName(),i.getComponent().getClassName());
        new Stop().onReceive(home,i);
    }
    @Test public void tapStopsOnlyCurrentAlarm(){
        Switch option=field("tapStops");
        ConfigStore cfg=new ConfigStore(Listener.prefs(home));
        assertFalse(option.isChecked());assertFalse(cfg.tapStops());
        Ring.startPreview(home);
        assertEquals(Home.class.getName(),Shadows.shadowOf(notification().contentIntent)
                .getSavedIntent().getComponent().getClassName());
        option.performClick();
        assertTrue(new ConfigStore(Listener.prefs(home)).tapStops());
        PendingIntent first=notification().contentIntent;
        deliver(first);
        assertFalse(Ring.active);
        assertEquals(0,manager.getActiveNotifications().length);
        assertTrue(cfg.enabled());
        listener.onNotificationPosted(post(Rule.WECHAT,"小鱼",false,101));
        assertTrue(Ring.active);
        deliver(first);assertTrue(Ring.active);
        PendingIntent current=notification().contentIntent;
        option.performClick();
        deliver(current);assertTrue(Ring.active);
        assertEquals(Home.class.getName(),Shadows.shadowOf(notification().contentIntent)
                .getSavedIntent().getComponent().getClassName());
        deliver(notification().actions[0].actionIntent);
        assertFalse(Ring.active);
    }
    @Test public void sourceTapOnlyForExactNotification(){
        StatusBarNotification first=post(Rule.WECHAT,"小鱼",false,201);
        listener.onNotificationPosted(first);
        listener.onNotificationRemoved(first,null,Listener.REASON_CLICK);
        assertTrue(Ring.active);
        ((Switch)field("tapStops")).performClick();
        listener.onNotificationRemoved(first,null,Listener.REASON_CANCEL);
        listener.onNotificationRemoved(first,null,Listener.REASON_APP_CANCEL);
        listener.onNotificationRemoved(post(Rule.WECHAT,"其他人",false,202),null,Listener.REASON_CLICK);
        listener.onNotificationRemoved(post("org.example","小鱼",false,201),null,Listener.REASON_CLICK);
        assertTrue(Ring.active);
        listener.onNotificationRemoved(first,null,Listener.REASON_CLICK);
        assertFalse(Ring.active);
        assertEquals(0,manager.getActiveNotifications().length);
        listener.onNotificationPosted(post(Rule.WECHAT,"小鱼",false,203));
        assertTrue(Ring.active);
        deliver(notification().contentIntent);
        assertFalse(Ring.active);
        assertTrue(new ConfigStore(Listener.prefs(home)).enabled());
    }
}
