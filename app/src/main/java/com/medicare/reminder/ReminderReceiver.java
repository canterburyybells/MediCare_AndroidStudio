package com.medicare.reminder;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

public class ReminderReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        long id=intent.getLongExtra("item_id", -1);
        if(id == -1) id = intent.getIntExtra("item_id", -1);
        if(id < 0) return;
        String action=intent.getAction();
        if(Reminders.ACTION_TAKEN.equals(action) || Reminders.ACTION_SKIP.equals(action)) {
            MedicareDb db=new MedicareDb(context);
            boolean taken=Reminders.ACTION_TAKEN.equals(action);
            db.logDose(id,taken?"Taken":"Skipped");
            NotificationManager nm=(NotificationManager)context.getSystemService(Context.NOTIFICATION_SERVICE);
            if(nm!=null) {
                nm.cancel((int)id);
                MedicareDb.Medicine updated = db.medicine(id);
                if (taken && updated != null && updated.stock <= 5) {
                    Reminders.createChannel(context);
                    Intent open = new Intent(context, MainActivity.class);
                    open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                    PendingIntent pi = PendingIntent.getActivity(context, 700000 + (int)id, open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
                    String alertMsg = updated.stock == 0 ? updated.name + " is empty (0 left). Tap + Refill." : updated.name + " low stock (" + updated.stock + " left).";
                    Notification lowNote = new Notification.Builder(context, Reminders.CHANNEL_ID)
                            .setSmallIcon(R.drawable.ic_medicare)
                            .setContentTitle("Low Pill Alert")
                            .setContentText(alertMsg)
                            .setAutoCancel(true).setContentIntent(pi).build();
                    nm.notify(700000 + (int)id, lowNote);
                }
            }
            return;
        }
        if(Reminders.ACTION_SNOOZE.equals(action)) {
            Reminders.snooze(context,id);
            NotificationManager nm=(NotificationManager)context.getSystemService(Context.NOTIFICATION_SERVICE);
            if(nm!=null) nm.cancel((int)id);
            return;
        }
        String kind=intent.getStringExtra("kind");
        boolean appointment="appointment".equals(kind);
        if(!appointment && !"snooze".equals(kind)) Reminders.scheduleMedicine(context,id);
        if(!context.getSharedPreferences("MainActivity",Context.MODE_PRIVATE).getBoolean("notifications",true)) return;
        if(Build.VERSION.SDK_INT>=33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED) return;
        MedicareDb db=new MedicareDb(context);
        String title, content;
        if(appointment) {
            MedicareDb.Appointment a=db.appointment(id);
            if(a==null) return;
            String loc = (a.location == null || a.location.trim().isEmpty()) ? "Hospital not specified" : a.location.trim();
            title="Visit: " + a.title;
            content=loc + " · " + a.date + " " + a.time;
        } else {
            MedicareDb.Medicine m=db.medicine(id);
            if(m==null || db.hasLoggedToday(id)) return;
            String stockNote = m.stock == 0 ? " · Empty (0 left)" : (m.stock <= 5 ? " · Low (" + m.stock + " left)" : " · " + m.stock + " left");
            title="Take " + m.name;
            content=m.dosage + " · " + m.time + stockNote;
        }
        Reminders.createChannel(context);
        Intent open=new Intent(context,AlarmAlertActivity.class);
        if(!appointment) {
            open.putExtra("open_alarm",true);
            open.putExtra("medicine_id",id);
        } else {
            open.putExtra("open_appt_alarm",true);
            open.putExtra("appointment_id",id);
        }
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int imm=PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;
        PendingIntent click=PendingIntent.getActivity(context,appointment?500000+(int)id:(int)id,open,imm);
        Notification.Builder b=new Notification.Builder(context,Reminders.CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_medicare).setContentTitle(title).setContentText(content)
                .setStyle(new Notification.BigTextStyle().bigText(content))
                .setAutoCancel(true).setContentIntent(click).setFullScreenIntent(click,true)
                .setPriority(Notification.PRIORITY_HIGH);
        if(!appointment) {
            b.addAction(0,"Taken", action(context,id,Reminders.ACTION_TAKEN,1000000));
            b.addAction(0,"Snooze",action(context,id,Reminders.ACTION_SNOOZE,1200000));
        }
        NotificationManager nm=(NotificationManager)context.getSystemService(Context.NOTIFICATION_SERVICE);
        if(nm!=null) nm.notify(appointment?500000+(int)id:(int)id,b.build());
    }
    private PendingIntent action(Context c,long id,String action,int offset) {
        Intent i=new Intent(c,ReminderReceiver.class);
        i.setAction(action); i.putExtra("item_id",id);
        return PendingIntent.getBroadcast(c,offset+(int)id,i,PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }
}
