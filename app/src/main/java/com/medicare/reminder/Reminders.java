package com.medicare.reminder;

import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import java.util.Calendar;

public final class Reminders {
    public static final String CHANNEL_ID = "medicare_reminders";
    static final String ACTION_REMIND = "com.medicare.reminder.REMIND";
    static final String ACTION_TAKEN = "com.medicare.reminder.TAKEN";
    static final String ACTION_SKIP = "com.medicare.reminder.SKIP";
    static final String ACTION_SNOOZE = "com.medicare.reminder.SNOOZE";
    private Reminders() { }

    public static void createChannel(Context context) {
        NotificationManager nm = (NotificationManager)context.getSystemService(Context.NOTIFICATION_SERVICE);
        NotificationChannel channel = new NotificationChannel(CHANNEL_ID,"Medication & Appointment Reminders",NotificationManager.IMPORTANCE_HIGH);
        channel.setDescription("Daily medication times and upcoming healthcare appointments");
        channel.enableVibration(true);
        nm.createNotificationChannel(channel);
    }
    private static boolean enabled(Context c) {
        return c.getSharedPreferences("MainActivity",Context.MODE_PRIVATE).getBoolean("notifications",true);
    }
    private static PendingIntent pending(Context c, int id, String kind, boolean create) {
        Intent i = new Intent(c,ReminderReceiver.class);
        i.setAction(ACTION_REMIND);
        i.putExtra("kind",kind); i.putExtra("item_id",(long)id);
        // Unique request code for each item AND each alarm kind.
        int requestCode = "appointment".equals(kind) ? 500000 + id : ("snooze".equals(kind) ? 250000 + id : id);
        return PendingIntent.getBroadcast(c,requestCode,i,
                PendingIntent.FLAG_IMMUTABLE | (create ? PendingIntent.FLAG_UPDATE_CURRENT : PendingIntent.FLAG_NO_CREATE));
    }
    private static void alarm(Context c, long millis, PendingIntent pi) {
        AlarmManager manager = (AlarmManager)c.getSystemService(Context.ALARM_SERVICE);
        if(manager == null || pi == null) return;
        if(Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !manager.canScheduleExactAlarms())
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,millis,pi);
        else manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,millis,pi);
    }
    public static void scheduleMedicine(Context c, long medicineId) {
        if(!enabled(c)) return;
        MedicareDb db = new MedicareDb(c);
        MedicareDb.Medicine m = db.medicine(medicineId);
        if(m == null) return;
        try {
            String[] parts = m.time.split(":");
            Calendar cal = Calendar.getInstance();
            cal.set(Calendar.HOUR_OF_DAY,Integer.parseInt(parts[0]));
            cal.set(Calendar.MINUTE,Integer.parseInt(parts[1]));
            cal.set(Calendar.SECOND,0); cal.set(Calendar.MILLISECOND,0);
            if(cal.getTimeInMillis() <= System.currentTimeMillis()) cal.add(Calendar.DAY_OF_YEAR,1);
            alarm(c,cal.getTimeInMillis(),pending(c,(int)medicineId,"medicine",true));
        } catch(Exception ignored) { }
    }
    public static void scheduleAppointment(Context c, long appointmentId) {
        if(!enabled(c)) return;
        MedicareDb.Appointment appt = new MedicareDb(c).appointment(appointmentId);
        if(appt == null) return;
        try {
            String[] date=appt.date.split("-"), time=appt.time.split(":");
            Calendar cal=Calendar.getInstance();
            cal.set(Calendar.YEAR,Integer.parseInt(date[0]));
            cal.set(Calendar.MONTH,Integer.parseInt(date[1])-1);
            cal.set(Calendar.DAY_OF_MONTH,Integer.parseInt(date[2]));
            cal.set(Calendar.HOUR_OF_DAY,Integer.parseInt(time[0]));
            cal.set(Calendar.MINUTE,Integer.parseInt(time[1]));
            cal.set(Calendar.SECOND,0); cal.set(Calendar.MILLISECOND,0);
            long appointmentTime=cal.getTimeInMillis();
            long alarmTime=appointmentTime - 24L*60L*60L*1000L;
            // If added less than a day before, remind one hour before instead.
            if(alarmTime <= System.currentTimeMillis()) alarmTime=appointmentTime - 60L*60L*1000L;
            if(alarmTime > System.currentTimeMillis()) alarm(c,alarmTime,pending(c,(int)appointmentId,"appointment",true));
        } catch(Exception ignored) { }
    }
    public static void snooze(Context c,long id) {
        if(!enabled(c)) return;
        alarm(c,System.currentTimeMillis()+10*60*1000,pending(c,(int)id,"snooze",true));
    }
    private static void cancel(Context c,int id,String kind) {
        PendingIntent pi=pending(c,id,kind,false);
        if(pi!=null) {
            AlarmManager manager=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);
            if(manager!=null) manager.cancel(pi);
            pi.cancel();
        }
    }
    public static void cancelMedicine(Context c,long id) {
        cancel(c,(int)id,"medicine"); cancel(c,(int)id,"snooze");
    }
    public static void cancelAppointment(Context c,long id) { cancel(c,(int)id,"appointment"); }
    public static void cancelAll(Context c) {
        MedicareDb db=new MedicareDb(c);
        for(MedicareDb.Medicine m: db.medicines()) cancelMedicine(c,m.id);
        for(MedicareDb.Appointment a: db.appointments()) cancelAppointment(c,a.id);
    }
    public static void scheduleAll(Context c) {
        if(!enabled(c)) return;
        MedicareDb db=new MedicareDb(c);
        for(MedicareDb.Medicine m:db.medicines()) scheduleMedicine(c,m.id);
        for(MedicareDb.Appointment a:db.appointments()) scheduleAppointment(c,a.id);
    }
}
