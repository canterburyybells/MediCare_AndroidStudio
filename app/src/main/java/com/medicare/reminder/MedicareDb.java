package com.medicare.reminder;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MedicareDb extends SQLiteOpenHelper {
    public static final class Medicine {
        public long id;
        public String name = "", dosage = "", time = "", instructions = "", photo = "";
        public int stock;
    }
    public static final class Appointment {
        public long id;
        public String title = "", doctor = "", date = "", time = "", location = "", phone = "", notes = "";
        public double lat = 0.0, lng = 0.0;
    }
    public static final class DoseLog {
        public long id, medicineId;
        public String name, status, date, timestamp;
    }
    public MedicareDb(Context context) { super(context, "medicare_v2.db", null, 2); }
    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE medicines (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, dosage TEXT NOT NULL, time TEXT NOT NULL, instructions TEXT, stock INTEGER NOT NULL DEFAULT 0, photo TEXT)");
        db.execSQL("CREATE TABLE appointments (id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT NOT NULL, doctor TEXT, date TEXT NOT NULL, time TEXT NOT NULL, location TEXT, lat REAL DEFAULT 0, lng REAL DEFAULT 0, phone TEXT, notes TEXT)");
        db.execSQL("CREATE TABLE dose_logs (id INTEGER PRIMARY KEY AUTOINCREMENT, medication_id INTEGER, med_name TEXT, status TEXT, date TEXT, timestamp TEXT, UNIQUE(medication_id, date))");
    }
    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            try { db.execSQL("ALTER TABLE appointments ADD COLUMN lat REAL DEFAULT 0"); } catch (Exception ignored) {}
            try { db.execSQL("ALTER TABLE appointments ADD COLUMN lng REAL DEFAULT 0"); } catch (Exception ignored) {}
        }
    }

    public long saveMedicine(Medicine m) {
        ContentValues v = new ContentValues();
        v.put("name", m.name); v.put("dosage", m.dosage); v.put("time", m.time);
        v.put("instructions", m.instructions); v.put("stock", m.stock); v.put("photo", m.photo);
        SQLiteDatabase db = getWritableDatabase();
        if (m.id > 0) { db.update("medicines", v, "id=?", new String[]{String.valueOf(m.id)}); return m.id; }
        return db.insert("medicines", null, v);
    }

    // Quick refill: add stock directly without re-entering medicine details
    public int refillStock(long medicineId, int addAmount) {
        Medicine med = medicine(medicineId);
        if (med == null || addAmount <= 0) return 0;
        int updated = med.stock + addAmount;
        ContentValues v = new ContentValues();
        v.put("stock", updated);
        getWritableDatabase().update("medicines", v, "id=?", new String[]{String.valueOf(medicineId)});
        return updated;
    }

    // Parse pill quantity from dosage (e.g., "2 tabs" -> 2, defaults to 1)
    public static int parseDoseCount(String dosage) {
        if (dosage == null) return 1;
        Matcher m = Pattern.compile("(\\d+)").matcher(dosage);
        if (m.find()) {
            try {
                int val = Integer.parseInt(m.group(1));
                if (val >= 1 && val <= 10) return val;
            } catch (Exception ignored) {}
        }
        return 1;
    }

    private Medicine medicineFrom(Cursor c) {
        Medicine m = new Medicine();
        m.id = c.getLong(c.getColumnIndexOrThrow("id"));
        m.name = c.getString(c.getColumnIndexOrThrow("name"));
        m.dosage = c.getString(c.getColumnIndexOrThrow("dosage"));
        m.time = c.getString(c.getColumnIndexOrThrow("time"));
        m.instructions = c.getString(c.getColumnIndexOrThrow("instructions"));
        m.stock = c.getInt(c.getColumnIndexOrThrow("stock"));
        m.photo = c.getString(c.getColumnIndexOrThrow("photo"));
        return m;
    }
    public List<Medicine> medicines() {
        List<Medicine> list = new ArrayList<>();
        try(Cursor c = getReadableDatabase().rawQuery("SELECT * FROM medicines ORDER BY time ASC, name COLLATE NOCASE", null)) {
            while(c.moveToNext()) list.add(medicineFrom(c));
        }
        return list;
    }
    public Medicine medicine(long id) {
        try(Cursor c = getReadableDatabase().rawQuery("SELECT * FROM medicines WHERE id=?",new String[]{String.valueOf(id)})) {
            if(c.moveToFirst()) return medicineFrom(c);
        }
        return null;
    }
    public void deleteMedicine(long id) {
        getWritableDatabase().delete("medicines", "id=?", new String[]{String.valueOf(id)});
    }
    public String today() { return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date()); }
    public boolean hasLoggedToday(long medicineId) {
        try(Cursor c = getReadableDatabase().rawQuery("SELECT id FROM dose_logs WHERE medication_id=? AND date=? LIMIT 1",new String[]{String.valueOf(medicineId),today()})) {
            return c.moveToFirst();
        }
    }
    public boolean logDose(long medicineId, String status) {
        Medicine med = medicine(medicineId);
        if(med == null || hasLoggedToday(medicineId)) return false;
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues v = new ContentValues();
            v.put("medication_id", medicineId); v.put("med_name", med.name);
            v.put("status", status); v.put("date", today());
            v.put("timestamp", new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date()));
            long result = db.insertWithOnConflict("dose_logs", null, v, SQLiteDatabase.CONFLICT_IGNORE);
            if(result < 0) return false;
            if("Taken".equals(status) && med.stock > 0) {
                int used = parseDoseCount(med.dosage);
                int remaining = Math.max(0, med.stock - used);
                ContentValues stockValue = new ContentValues();
                stockValue.put("stock", remaining);
                db.update("medicines", stockValue, "id=?", new String[]{String.valueOf(medicineId)});
            }
            db.setTransactionSuccessful();
            return true;
        } finally { db.endTransaction(); }
    }
    public List<DoseLog> logs() {
        List<DoseLog> list = new ArrayList<>();
        try(Cursor c = getReadableDatabase().rawQuery("SELECT * FROM dose_logs ORDER BY timestamp DESC LIMIT 200",null)) {
            while(c.moveToNext()) {
                DoseLog log = new DoseLog();
                log.id = c.getLong(c.getColumnIndexOrThrow("id"));
                log.medicineId = c.getLong(c.getColumnIndexOrThrow("medication_id"));
                log.name = c.getString(c.getColumnIndexOrThrow("med_name"));
                log.status = c.getString(c.getColumnIndexOrThrow("status"));
                log.date = c.getString(c.getColumnIndexOrThrow("date"));
                log.timestamp = c.getString(c.getColumnIndexOrThrow("timestamp"));
                list.add(log);
            }
        }
        return list;
    }
    public long saveAppointment(Appointment a) {
        ContentValues v = new ContentValues();
        v.put("title", a.title); v.put("doctor", a.doctor); v.put("date", a.date); v.put("time", a.time);
        v.put("location", a.location); v.put("lat", a.lat); v.put("lng", a.lng);
        v.put("phone", a.phone); v.put("notes", a.notes);
        SQLiteDatabase db = getWritableDatabase();
        if(a.id > 0) { db.update("appointments",v,"id=?",new String[]{String.valueOf(a.id)}); return a.id; }
        return db.insert("appointments",null,v);
    }
    private Appointment appointmentFrom(Cursor c) {
        Appointment a = new Appointment();
        a.id = c.getLong(c.getColumnIndexOrThrow("id"));
        a.title = c.getString(c.getColumnIndexOrThrow("title"));
        a.doctor = c.getString(c.getColumnIndexOrThrow("doctor"));
        a.date = c.getString(c.getColumnIndexOrThrow("date"));
        a.time = c.getString(c.getColumnIndexOrThrow("time"));
        a.location = c.getString(c.getColumnIndexOrThrow("location"));
        int latIdx = c.getColumnIndex("lat");
        int lngIdx = c.getColumnIndex("lng");
        a.lat = latIdx >= 0 ? c.getDouble(latIdx) : 0.0;
        a.lng = lngIdx >= 0 ? c.getDouble(lngIdx) : 0.0;
        a.phone = c.getString(c.getColumnIndexOrThrow("phone"));
        a.notes = c.getString(c.getColumnIndexOrThrow("notes"));
        return a;
    }
    public List<Appointment> appointments() {
        List<Appointment> list=new ArrayList<>();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT * FROM appointments ORDER BY date ASC,time ASC",null)) {
            while(c.moveToNext()) list.add(appointmentFrom(c));
        }
        return list;
    }
    public Appointment appointment(long id) {
        try(Cursor c=getReadableDatabase().rawQuery("SELECT * FROM appointments WHERE id=?",new String[]{String.valueOf(id)})) {
            if(c.moveToFirst()) return appointmentFrom(c);
        }
        return null;
    }
    public void deleteAppointment(long id) { getWritableDatabase().delete("appointments","id=?",new String[]{String.valueOf(id)}); }
}
