package com.nearli.app;

import android.Manifest;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;

public class ReminderReceiver extends BroadcastReceiver {
    private static final long INTERVAL=2*60*60*1000L;
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("nearli",Context.MODE_PRIVATE);}
    static boolean enabled(Context c){return prefs(c).getBoolean("remindersEnabled",false);}
    static void enable(Context c){prefs(c).edit().putBoolean("remindersEnabled",true).apply();schedule(c);}
    static void disable(Context c){cancel(c);prefs(c).edit().putBoolean("remindersEnabled",false).apply();}
    private static PendingIntent alarm(Context c,int flags){
        return PendingIntent.getBroadcast(c,20,new Intent(c,ReminderReceiver.class).setAction("com.nearli.app.REMIND"),flags|PendingIntent.FLAG_IMMUTABLE);
    }
    static void confirmed(Context c,double seconds){
        prefs(c).edit().putLong("lastConfirmed",(long)(seconds*1000)).apply();
        AlarmManager a=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);PendingIntent p=alarm(c,PendingIntent.FLAG_NO_CREATE);
        if(p!=null){a.cancel(p);p.cancel();}schedule(c);
    }
    static void schedule(Context c){
        if(!enabled(c))return;
        AlarmManager a=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);
        if(alarm(c,PendingIntent.FLAG_NO_CREATE)!=null)return;
        long now=System.currentTimeMillis(),last=prefs(c).getLong("lastConfirmed",0);
        if(last==0){last=now;prefs(c).edit().putLong("lastConfirmed",last).apply();}
        long first=Math.max(now+60000,last+INTERVAL);
        a.setInexactRepeating(AlarmManager.RTC_WAKEUP,first,INTERVAL,alarm(c,PendingIntent.FLAG_UPDATE_CURRENT));
    }
    static void cancel(Context c){
        AlarmManager a=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);PendingIntent p=alarm(c,PendingIntent.FLAG_NO_CREATE);
        if(p!=null){a.cancel(p);p.cancel();}prefs(c).edit().remove("lastConfirmed").apply();
    }
    @Override public void onReceive(Context c,Intent intent){
        if(!enabled(c)||(prefs(c).getString("cookie","").isEmpty()&&!prefs(c).getBoolean("localOwner",false)))return;
        if(Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())){schedule(c);return;}
        long last=prefs(c).getLong("lastConfirmed",0);
        if(last==0||System.currentTimeMillis()-last<INTERVAL)return;
        if(Build.VERSION.SDK_INT>=33 && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return;
        NotificationManager manager=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);
        boolean ar=Words.isArabic(c);
        if(Build.VERSION.SDK_INT>=26)manager.createNotificationChannel(new NotificationChannel("shop_status",Words.t("Shop status reminders",ar),NotificationManager.IMPORTANCE_DEFAULT));
        PendingIntent open=PendingIntent.getActivity(c,21,new Intent(c,MainActivity.class).putExtra("owner",true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification n=new Notification.Builder(c,"shop_status").setSmallIcon(R.drawable.nearli_notification)
            .setContentTitle(Words.t("Confirm your shop status",ar)).setContentText(Words.t("Let nearby customers know if your shop is open or closed.",ar))
            .setContentIntent(open).setAutoCancel(true).build();
        manager.notify(20,n);
    }
}
