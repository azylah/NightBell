package cn.local.nightbell;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.text.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import java.util.Set;

public final class Home extends Activity {
    private static final int BG=0xff101727, PANEL=0xff1b273c, MINT=0xff88e6d4, INK=0xff0d2631,
            FOG=0xffb5c6dc, WHITE=0xfff6f9ff, WARM=0xffffd397, SLATE=0xff293b55;
    private LinearLayout root;
    private ConfigStore config;
    private LinearLayout people;
    private TextView count, schedule;
    private Button from, until;
    private Switch allDay, tapStops;
    private Button save, test, grant, post;
    private TextView state, sound, info;
    private SharedPreferences data;
    private NotificationManager manager;
    private AudioManager audio;
    private ComponentName service;
    private boolean wasActive;
    private ScrollView scroll;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable timer = new Runnable() {
        @Override public void run(){ refresh(); handler.postDelayed(this,750); }
    };

    private int dp(int n){ return Math.round(n*getResources().getDisplayMetrics().density); }
    private GradientDrawable bg(int color,int radius){
        GradientDrawable d=new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius)); return d;
    }
    private void put(LinearLayout parent, View child, int top) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1,-2);
        lp.topMargin=dp(top); parent.addView(child,lp);
    }
    private TextView label(LinearLayout parent,String text,int size,int color,int top,boolean bold) {
        TextView v=new TextView(this); v.setText(text); v.setTextSize(size); v.setTextColor(color);
        v.setLineSpacing(dp(1),1.06f); if(bold) v.setTypeface(Typeface.DEFAULT_BOLD);
        put(parent,v,top); return v;
    }
    private Button button(LinearLayout parent,String text,int color,int fg,int top, View.OnClickListener click){
        Button b=new Button(this); b.setBackground(bg(color,14)); b.setText(text);
        b.setTextSize(16); b.setTextColor(fg); b.setMinHeight(dp(48)); b.setPadding(dp(8),dp(9),dp(8),dp(9));
        b.setOnClickListener(click); b.setAllCaps(false); put(parent,b,top); return b;
    }
    private void toast(String msg){Toast.makeText(this,msg,Toast.LENGTH_LONG).show();}
    private boolean allowed(){return manager.isNotificationListenerAccessGranted(service);}
    private void settings(Intent i) {
        try { startActivity(i); } catch (RuntimeException e) { toast("请在系统设置里搜索对应权限"); }
    }
    private void allowPost(){
        if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=0
                && !data.getBoolean("asked",false)){
            data.edit().putBoolean("asked",true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},10);
        } else {
            settings(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));
        }
    }
    private void toggle(){
        if(config.enabled()) {
            config.setEnabled(false);
            Ring.stop(this);
        } else {
            if(config.names().isEmpty()){toast("请先添加一位微信好友"); editPerson(null);return;}
            if(!Ring.canPost(this)){toast("请允许发送停铃通知，返回后点开启提醒");allowPost();return;}
            if(!allowed()){toast("请选择「特别关心」，授权后返回并点开启提醒");settings(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)); return;}
            if(!Listener.connected) try {NotificationListenerService.requestRebind(service);}catch(RuntimeException ignored){}
            config.setEnabled(true);
        }
        refresh();
    }
    private void weighted(View view,int margin){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1f);
        lp.setMarginStart(dp(margin)); view.setLayoutParams(lp);
    }
    private void wrap(View view){
        view.setLayoutParams(new LinearLayout.LayoutParams(-2,-2));
    }
    private LinearLayout row(LinearLayout parent,int space){
        LinearLayout line=new LinearLayout(this); line.setGravity(Gravity.CENTER_VERTICAL);
        put(parent,line,space); return line;
    }
    private void pick(boolean start){
        int initial=start?config.start():config.end();
        TimePickerDialog picker=new TimePickerDialog(this,(v,h,m)->{
            int value=h*60+m;
            if(!config.setTimes(start?value:config.start(),start?config.end():value)){
                toast("开始和结束时间不能相同。如需整天提醒，请打开全天。");
                return;
            }
            updateSchedule(); refresh();
        },initial/60,initial%60,true);
        picker.setTitle(start?"开始提醒":"结束提醒");
        picker.show();
    }
    private void updateSchedule(){
        int a=config.start(), b=config.end();
        boolean full=config.allDay();
        from.setText(Rule.clock(a));
        until.setText(Rule.clock(b));
        from.setContentDescription("开始时间 "+Rule.clock(a));
        until.setContentDescription("结束时间 "+Rule.clock(b));
        for(Button v:new Button[]{from,until}){
            v.setEnabled(!full); v.setAlpha(full?0.42f:1f);
        }
        schedule.setText(full?"全天 24 小时，关闭后恢复原时段":
            "每天 "+Rule.clock(a)+" 至 "+(a>b?"次日 ":"")+Rule.clock(b)+"  ·  点时间修改");
    }
    private void editPerson(String old){
        boolean add=old==null;
        EditText field=new EditText(this); field.setSingleLine(true);
        field.setHint("与微信通知标题完全一致");
        field.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        field.setImeOptions(EditorInfo.IME_ACTION_DONE|EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        if(!add){ field.setText(old); field.setSelection(old.length()); }
        FrameLayout box=new FrameLayout(this); box.setPadding(dp(20),dp(8),dp(20),0);
        box.addView(field,new FrameLayout.LayoutParams(-1,-2));
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(add?"添加微信好友备注":"修改微信好友备注")
            .setView(box).setNegativeButton("取消",null).setPositiveButton(add?"添加":"保存",null).create();
        dialog.setOnShowListener(ignored->{
            Button ok=dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            ok.setOnClickListener(v->{
                String value=field.getText().toString().trim();
                if(!Rule.valid(value)){field.setError("请填写好友的独有备注，不能填“微信”");return;}
                if(!config.change(old,value)){field.setError("名单中已有此备注");return;}
                dialog.dismiss(); renderPeople(); refresh();
                if(!config.enabled()) toast("名单已保存，请点「开启提醒」");
            });
            field.setOnEditorActionListener((v,action,event)->{
                if(action==EditorInfo.IME_ACTION_DONE){ok.performClick();return true;}
                return false;
            });
            field.requestFocus();
        });
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        dialog.show();
    }
    private void removePerson(String person){
        boolean last=config.names().size()==1 && config.enabled();
        new AlertDialog.Builder(this).setTitle("从提醒名单移除？")
            .setMessage("「"+person+"」"+(last?"是最后一位好友，移除后将暂停提醒。":"将不再触发提醒。"))
            .setNegativeButton("取消",null).setPositiveButton("移除",(dialog,which)->{
                config.change(person,null);
                if(!config.enabled() && !Ring.test) Ring.stop(this);
                renderPeople(); refresh();
            }).show();
    }
    private void renderPeople(){
        people.removeAllViews();
        Set<String> contacts=config.names();
        count.setText("提醒名单  ·  "+contacts.size()+" 人");
        if(contacts.isEmpty()) label(people,"还没有添加好友，点右上方「＋ 添加」。",14,FOG,8,false);
        for(String person:contacts){
            LinearLayout item=row(people,8); item.setBackground(bg(PANEL,14));
            item.setPadding(dp(14),dp(4),dp(4),dp(4));
            TextView value=label(item,person,16,WHITE,0,true);
            weighted(value,0); value.setMaxLines(2); value.setEllipsize(TextUtils.TruncateAt.END);
            value.setOnClickListener(v->editPerson(person));
            Button edit=button(item,"修改",PANEL,MINT,0,v->editPerson(person));
            edit.setMinWidth(dp(52));edit.setMinimumWidth(dp(52));wrap(edit);
            edit.setContentDescription("修改 "+person);
            Button remove=button(item,"移除",PANEL,WARM,0,v->removePerson(person));
            remove.setMinWidth(dp(52));remove.setMinimumWidth(dp(52));wrap(remove);
            remove.setContentDescription("移除 "+person);
        }
    }
    @Override protected void onCreate(Bundle bundle){
        super.onCreate(bundle);
        setVolumeControlStream(AudioManager.STREAM_ALARM);
        data=Listener.prefs(this);
        config=new ConfigStore(data);
        manager=getSystemService(NotificationManager.class);
        audio=getSystemService(AudioManager.class);
        service=new ComponentName(this,Listener.class);
        Ring.channel(this);
        FrameLayout frame=new FrameLayout(this);
        frame.setBackgroundColor(BG);
        frame.setFitsSystemWindows(true);
        scroll=new ScrollView(this);
        frame.addView(scroll,new FrameLayout.LayoutParams(-1,-1));
        root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(22),dp(20),dp(22),dp(32));
        root.setFocusableInTouchMode(true);
        scroll.addView(root,new FrameLayout.LayoutParams(-1,-2));
        LinearLayout head=new LinearLayout(this); head.setGravity(Gravity.CENTER_VERTICAL); put(root,head,0);
        ImageView icon=new ImageView(this); icon.setImageResource(R.drawable.moon);
        head.addView(icon,new LinearLayout.LayoutParams(dp(38),dp(38)));
        TextView title=label(head,"  特别关心",24,WHITE,0,true);
        title.setContentDescription("特别关心"); weighted(title,0);
        save=button(head,"开启提醒",MINT,INK,0,v->toggle());
        save.setPadding(dp(16),dp(9),dp(16),dp(9));wrap(save);
        LinearLayout card=new LinearLayout(this); card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16),dp(12),dp(16),dp(16)); card.setBackground(bg(PANEL,22)); put(root,card,18);
        LinearLayout top=row(card,0);
        state=label(top,"",14,MINT,0,true);weighted(state,0);
        allDay=new Switch(this);allDay.setText("全天  ");allDay.setTextColor(WHITE); allDay.setMinHeight(dp(48));
        allDay.setChecked(config.allDay());top.addView(allDay);
        allDay.setOnCheckedChangeListener((v,checked)->{config.setAllDay(checked);updateSchedule();refresh();});
        LinearLayout times=row(card,4);
        for(int i=0;i<2;i++){
            boolean start=i==0;
            LinearLayout half=new LinearLayout(this);half.setOrientation(LinearLayout.VERTICAL);
            times.addView(half);weighted(half,start?0:12);
            TextView caption=label(half,start?"开始":"结束",13,FOG,0,false);
            caption.setGravity(Gravity.CENTER);
            Button b=button(half,"",SLATE,WHITE,5,v->pick(start));
            b.setTextSize(27);b.setTypeface(Typeface.DEFAULT_BOLD); b.setSingleLine(true);
            b.setAutoSizeTextTypeUniformWithConfiguration(16,27,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            b.setMinimumHeight(dp(60));b.setMinHeight(dp(60));
            if(start) from=b; else until=b;
        }
        schedule=label(card,"",13,FOG,10,false);schedule.setGravity(Gravity.CENTER);
        updateSchedule();
        test=button(card,"试响闹铃",SLATE,WHITE,13,v->{
            if(Ring.active) Ring.stop(this);
            else if(!Ring.canPost(this)) {toast("请先允许发送通知，以便随时停铃");allowPost();}
            else Ring.startPreview(this);
            refresh();
        });
        sound=label(root,"",13,FOG,9,false);
        sound.setOnClickListener(v->settings(new Intent(Settings.ACTION_SOUND_SETTINGS)));
        tapStops=new Switch(this);
        tapStops.setText("点击弹窗停铃");
        tapStops.setTextColor(WHITE); tapStops.setTextSize(16);
        tapStops.setBackground(bg(PANEL,14));
        tapStops.setPadding(dp(14),dp(8),dp(14),dp(8)); tapStops.setMinHeight(dp(52));
        tapStops.setChecked(config.tapStops());
        tapStops.setOnCheckedChangeListener((button,checked)->{
            config.setTapStops(checked);
            Ring.updateNotification(this);
        });
        put(root,tapStops,14);
        label(root,"开启后，点「特别关心」通知即可停铃。点触发闹铃的微信通知也可停铃，需系统支持。",13,FOG,7,false);
        LinearLayout section=row(root,16);
        count=label(section,"",18,WHITE,0,true);weighted(count,0);
        Button add=button(section,"＋ 添加",SLATE,MINT,0,v->editPerson(null));wrap(add);
        add.setId(121);
        people=new LinearLayout(this);people.setOrientation(LinearLayout.VERTICAL);put(root,people,0);
        renderPeople();
        label(root,"所有好友共用上方时段，修改自动保存。仅匹配完整通知标题，请避免重名。",13,FOG,10,false);
        label(root,"权限与后台",17,WHITE,21,true);
        post=button(root,"",PANEL,WHITE,10,v->allowPost());
        grant=button(root,"",PANEL,WHITE,8,v->settings(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)));
        info=label(root,"",13,FOG,9,false);
        button(root,"打开应用信息",SLATE,WHITE,12,v->settings(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName()))));
        label(root,"在系统设置中允许微信和本应用自启动、后台运行。若开启勿扰，请允许闹钟。",14,FOG,12,false);
        label(root,"系统授予的通知使用权覆盖其他应用。特别关心只检查符合时段的微信通知标题，不保存消息正文，也不联网。暂停后可点上方权限按钮撤销授权。",13,FOG,16,false);
        setContentView(frame);
    }
    private void refresh(){
        boolean en=data.getBoolean("enabled",false), notify=Ring.canPost(this), access=allowed();
        boolean ready=access && Listener.connected && notify;
        int now=Rule.now();
        boolean inside=config.inside(now);
        int volume=audio.getStreamVolume(AudioManager.STREAM_ALARM);
        int max=audio.getStreamMaxVolume(AudioManager.STREAM_ALARM);
        String status=Ring.active ? (Ring.test?"正在试响":"正在响铃") : !en?"未开启":!ready?"等待权限或系统连接":
            inside?"正在等待微信通知":(now<config.start()?"今天 ":"明天 ")+Rule.clock(config.start())+" 开始";
        state.setText(status); state.setTextColor(Ring.active||en&&!ready?WARM:MINT);
        test.setText(Ring.active?"停止响铃":"试响闹铃");
        if(wasActive!=Ring.active){
            test.setBackground(bg(Ring.active?WARM:SLATE,14));test.setTextColor(Ring.active?INK:WHITE);
            if(Ring.active) scroll.smoothScrollTo(0,0);
            wasActive=Ring.active;
        }
        String hint="闹钟音量 "+volume+" / "+max+"    ·    按音量键调整";
        if(volume==0) hint="闹钟音量为零，请按音量加键";
        if(!Ring.issue.isEmpty() && notify) hint=Ring.issue;
        sound.setText(hint); sound.setTextColor(volume==0||!Ring.issue.isEmpty()?WARM:FOG);
        String action=en?"暂停提醒":"开启提醒";
        if(!action.contentEquals(save.getText())){
            save.setText(action); save.setBackground(bg(en?SLATE:MINT,14));save.setTextColor(en?WHITE:INK);
        }
        post.setText(notify?"发送停铃通知    ·    已允许":"允许发送停铃通知    ›");
        grant.setText(!access?"授予通知使用权    ›":Listener.connected?"通知使用权    ·    已连接":"通知使用权    ·    等待连接");
        info.setText(!access?"请在通知使用权列表中选择「特别关心」。":!Listener.connected?
            "若长时间未连接，请关闭再重新授予通知使用权。":"锁屏时可从停铃通知手动停止。停铃后，下条匹配的通知仍会提醒。");
    }
    @Override protected void onResume(){ super.onResume(); handler.removeCallbacks(timer); timer.run(); }
    @Override protected void onPause(){ handler.removeCallbacks(timer); super.onPause(); }
}
