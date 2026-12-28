package com.medicare.reminder;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class AlarmAlertActivity extends Activity {
    private MedicareDb db;
    private long medId = -1;
    private long apptId = -1;
    private boolean isAppointment = false;
    private boolean confirmed = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
            KeyguardManager km = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
            if (km != null) km.requestDismissKeyguard(this, null);
        } else {
            getWindow().addFlags(
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED |
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON |
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            );
        }

        setContentView(R.layout.screen_alarm);
        db = new MedicareDb(this);

        isAppointment = getIntent().getBooleanExtra("open_appt_alarm", false);
        medId = getIntent().getLongExtra("medicine_id", -1);
        apptId = getIntent().getLongExtra("appointment_id", -1);

        TextView header = findViewById(R.id.txtAlarmHeader);
        TextView clock = findViewById(R.id.txtAlarmClock);
        TextView name = findViewById(R.id.txtAlarmName);
        TextView dosage = findViewById(R.id.txtAlarmDosage);
        TextView location = findViewById(R.id.txtAlarmLocation);

        String nowClock = new SimpleDateFormat("h:mm a", Locale.US).format(new Date());
        clock.setText(nowClock);

        if (isAppointment) {
            header.setText("APPOINTMENT ALERT");
            MedicareDb.Appointment a = db.appointment(apptId);
            if (a != null) {
                clock.setText(format12Hour(a.time));
                name.setText(a.title);
                dosage.setText((a.doctor != null && !a.doctor.isEmpty() ? a.doctor + " • " : "") + a.date);
                if (a.location != null && !a.location.isEmpty()) {
                    location.setVisibility(View.VISIBLE);
                    location.setText("📍 " + a.location);
                }
            }
        } else {
            header.setText("MEDICATION ALERT");
            MedicareDb.Medicine m = db.medicine(medId);
            if (m != null) {
                clock.setText(format12Hour(m.time));
                name.setText(m.name);
                String note = (m.instructions == null || m.instructions.trim().isEmpty())
                        ? "Take as directed" : m.instructions.trim();
                dosage.setText(m.dosage + " • " + note);
            } else {
                name.setText("Aspirin 100mg");
                dosage.setText("1 Tablet • Take with water");
            }
        }

        SeekBar swipeSeek = findViewById(R.id.seekConfirmDose);
        swipeSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser && progress >= 85 && !confirmed) {
                    confirmed = true;
                    confirmDose();
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                if (!confirmed && seekBar.getProgress() < 85) {
                    seekBar.setProgress(0);
                }
            }
        });

        findViewById(R.id.btnAlarmSnooze).setOnClickListener(v -> {
            if (!isAppointment && medId > 0) {
                Reminders.snooze(this, medId);
                Toast.makeText(this, "Snoozed for 10 minutes", Toast.LENGTH_SHORT).show();
            }
            finish();
        });

        findViewById(R.id.btnAlarmSkip).setOnClickListener(v -> {
            if (!isAppointment && medId > 0) {
                db.logDose(medId, "Skipped");
                Toast.makeText(this, "Dose skipped", Toast.LENGTH_SHORT).show();
            }
            finish();
        });
    }

    private void confirmDose() {
        if (!isAppointment && medId > 0) {
            db.logDose(medId, "Taken");
            Toast.makeText(this, "Dose confirmed & logged!", Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this, "Confirmed!", Toast.LENGTH_SHORT).show();
        }
        Intent home = new Intent(this, MainActivity.class);
        home.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        startActivity(home);
        finish();
    }

    private String format12Hour(String hhmm) {
        try {
            Date d = new SimpleDateFormat("HH:mm", Locale.US).parse(hhmm);
            if (d != null) return new SimpleDateFormat("h:mm a", Locale.US).format(d);
        } catch (Exception ignored) {}
        return hhmm;
    }
}
