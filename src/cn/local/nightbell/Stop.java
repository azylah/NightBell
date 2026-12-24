package cn.local.nightbell;
import android.content.*;
public final class Stop extends BroadcastReceiver {
    @Override public void onReceive(Context ctx, Intent intent) { Ring.stopFromNotification(ctx,intent); }
}
