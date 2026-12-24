package cn.local.nightbell;

import android.app.Notification;
import android.content.*;
import android.os.Bundle;
import android.service.notification.*;

public final class Listener extends NotificationListenerService {
    static boolean connected;
    static final Rule rule = new Rule();
    static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences("night", Context.MODE_PRIVATE);
    }
    @Override public void onListenerConnected() { connected = true; }
    @Override public void onListenerDisconnected() {
        connected = false;
        try { requestRebind(new ComponentName(this, Listener.class)); } catch (RuntimeException ignored) {}
    }
    @Override public void onDestroy() { connected = false; super.onDestroy(); }

    @Override public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null || !Rule.WECHAT.equals(sbn.getPackageName())) return;
        ConfigStore cfg = new ConfigStore(prefs(this));
        Notification n = sbn.getNotification();
        boolean exclude = (n.flags & (Notification.FLAG_GROUP_SUMMARY |
                Notification.FLAG_ONGOING_EVENT | Notification.FLAG_FOREGROUND_SERVICE)) != 0
                || Notification.CATEGORY_CALL.equals(n.category);
        if (!Rule.eligible(cfg.enabled(), cfg.inside(Rule.now()),
                sbn.getPackageName(), exclude)) return;
        try {
            Bundle extras = n.extras;
            if (extras == null || extras.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, false)) return;
            if (!Rule.matches(cfg.names(), extras.getCharSequence(Notification.EXTRA_TITLE))) return;
        } catch (RuntimeException unreadable) { return; }
        if (rule.fresh(sbn.getKey(), sbn.getPostTime()) && !Ring.active)
            Ring.startForMessage(this, sbn.getKey(), sbn.getPostTime());
    }

    @Override public void onNotificationRemoved(StatusBarNotification sbn, RankingMap map, int reason) {
        if (reason != REASON_CLICK || sbn == null || !Ring.active || Ring.test
                || !Rule.WECHAT.equals(sbn.getPackageName())) return;
        if (Ring.matchesSource(sbn.getKey(), sbn.getPostTime()) && new ConfigStore(prefs(this)).tapStops())
            Ring.stop(this);
    }
}
