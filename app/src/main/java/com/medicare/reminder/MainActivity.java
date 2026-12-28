package com.medicare.reminder;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.location.Address;
import android.location.Geocoder;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.CalendarContract;
import android.provider.CallLog;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class MainActivity extends Activity {
    private static final int PICK_PHOTO = 101;
    private static final int TAKE_PHOTO = 102;
    private static final int ASK_NOTIFICATIONS = 103;
    private static final int ASK_DEVICE_HISTORY = 104;
    private MedicareDb db;
    private String screen = "welcome", alarmKind = "medicine";
    private long medId = -1, appointmentId = -1;
    private String draftPhoto = "";
    private double draftLat = 3.0738, draftLng = 101.5183;
    private boolean showDeviceLogMode = false;
    private Calendar calendarCursor = Calendar.getInstance();

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        db = new MedicareDb(this);
        Reminders.createChannel(this);
        if (getIntent().getBooleanExtra("open_alarm", false)) {
            Intent alarmIntent = new Intent(this, AlarmAlertActivity.class);
            alarmIntent.putExtra("open_alarm", true);
            alarmIntent.putExtra("medicine_id", getIntent().getLongExtra("medicine_id", -1));
            startActivity(alarmIntent);
            show("dashboard");
        } else if (getIntent().getBooleanExtra("open_appt_alarm", false)) {
            Intent alarmIntent = new Intent(this, AlarmAlertActivity.class);
            alarmIntent.putExtra("open_appt_alarm", true);
            alarmIntent.putExtra("appointment_id", getIntent().getLongExtra("appointment_id", -1));
            startActivity(alarmIntent);
            show("dashboard");
        } else if (getIntent().getBooleanExtra("open_appointments", false)) {
            show("appointments");
        } else {
            show("welcome");
        }
    }

    private void show(String target) {
        screen = target;
        if ("welcome".equals(target)) {
            setContentView(R.layout.activity_main);
            findViewById(R.id.btnGetStarted).setOnClickListener(v -> {
                show("dashboard");
                askNotificationPermission();
            });
            return;
        }
        if ("alarm".equals(target)) {
            Intent alarmIntent = new Intent(this, AlarmAlertActivity.class);
            if ("appointment".equals(alarmKind)) {
                alarmIntent.putExtra("open_appt_alarm", true);
                alarmIntent.putExtra("appointment_id", appointmentId);
            } else {
                alarmIntent.putExtra("open_alarm", true);
                alarmIntent.putExtra("medicine_id", medId);
            }
            startActivity(alarmIntent);
            return;
        }

        setContentView(R.layout.activity_shell);
        int layout;
        switch (target) {
            case "vault": layout = R.layout.screen_vault; break;
            case "med_form": layout = R.layout.screen_med_form; break;
            case "med_detail": layout = R.layout.screen_med_detail; break;
            case "search": layout = R.layout.screen_search; break;
            case "appointments": layout = R.layout.screen_appointments; break;
            case "appt_form": layout = R.layout.screen_appt_form; break;
            case "appt_detail": layout = R.layout.screen_appt_detail; break;
            case "history": layout = R.layout.screen_history; break;
            case "profile": layout = R.layout.screen_profile; break;
            default: layout = R.layout.screen_dashboard; screen = "dashboard"; break;
        }
        FrameLayout container = findViewById(R.id.contentContainer);
        getLayoutInflater().inflate(layout, container, true);
        bindNavigation();

        switch (screen) {
            case "dashboard": drawDashboard(); break;
            case "vault": drawVault(); break;
            case "med_form": drawMedForm(); break;
            case "med_detail": drawMedDetail(); break;
            case "search": drawSearch(); break;
            case "appointments": drawAppointments(); break;
            case "appt_form": drawAppointmentForm(); break;
            case "appt_detail": drawAppointmentDetail(); break;
            case "history": drawHistory(); break;
            case "profile": drawProfile(); break;
        }
    }

    private void bindNavigation() {
        int[] ids = {R.id.navHome, R.id.navMeds, R.id.navAppts, R.id.navHistory, R.id.navProfile};
        String[] routes = {"dashboard", "vault", "appointments", "history", "profile"};
        for (int i = 0; i < ids.length; i++) {
            final String route = routes[i];
            TextView tab = findViewById(ids[i]);
            if (tab == null) continue;
            tab.setOnClickListener(v -> show(route));
            boolean selected = screen.equals(route) ||
                    (screen.startsWith("med_") || screen.equals("search") ? route.equals("vault") :
                            (screen.startsWith("appt_") ? route.equals("appointments") : false));
            tab.setTextColor(getColor(selected ? R.color.teal : R.color.gray));
            tab.setTypeface(null, selected ? 1 : 0);
        }

        View bottomBar = findViewById(R.id.bottomNavContainer);
        boolean hideNav = "appt_form".equals(screen) || "med_form".equals(screen) || "search".equals(screen);
        bottomBar.setVisibility(hideNav ? View.GONE : View.VISIBLE);
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private void onClick(int id, View.OnClickListener listener) {
        View v = findViewById(id);
        if (v != null) v.setOnClickListener(listener);
    }
    private void text(int id, String value) {
        TextView tv = findViewById(id);
        if (tv != null) tv.setText(value);
    }
    private String value(int id) { return ((EditText) findViewById(id)).getText().toString().trim(); }
    private void toast(String message) { Toast.makeText(this, message, Toast.LENGTH_SHORT).show(); }
    private boolean missing(String... values) {
        for (String value : values) if (value.trim().isEmpty()) return true;
        return false;
    }
    private String safe(String s) { return s == null || s.trim().isEmpty() ? "-" : s; }

    private void empty(LinearLayout parent, String message) {
        TextView t = new TextView(this);
        t.setText(message); t.setTextSize(13); t.setTextColor(getColor(R.color.gray));
        t.setPadding(dp(12), dp(12), dp(12), dp(12)); t.setBackgroundResource(R.drawable.bg_card_16);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.topMargin = dp(6);
        parent.addView(t, lp);
    }

    private LinearLayout compactRow(LinearLayout parent, String title, String subtitle,
                                    String actionLabel, boolean warnColor,
                                    View.OnClickListener rowClick, View.OnClickListener btnClick) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(10), dp(12), dp(10));
        row.setBackgroundResource(R.drawable.bg_card_16);
        row.setElevation(dp(1));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(8);
        parent.addView(row, lp);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));

        TextView t1 = new TextView(this);
        t1.setText(title);
        t1.setTextSize(15);
        t1.setTextColor(getColor(R.color.navy));
        t1.setTypeface(null, 1);
        t1.setSingleLine(true);
        col.addView(t1);

        TextView t2 = new TextView(this);
        t2.setText(subtitle);
        t2.setTextSize(12);
        t2.setTextColor(getColor(warnColor ? R.color.red : R.color.gray));
        t2.setSingleLine(true);
        col.addView(t2);

        row.addView(col);

        if (actionLabel != null && btnClick != null) {
            Button b = new Button(this);
            b.setText(actionLabel);
            b.setAllCaps(false);
            b.setTextSize(12);
            b.setTextColor(Color.WHITE);
            b.setBackgroundResource(warnColor ? R.drawable.bg_orange : R.drawable.bg_pill_add);
            if (warnColor) b.setTextColor(getColor(R.color.deep_navy));
            b.setPadding(dp(12), 0, dp(12), 0);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-2, dp(36));
            blp.leftMargin = dp(8);
            row.addView(b, blp);
            b.setOnClickListener(btnClick);
        }

        if (rowClick != null) {
            row.setClickable(true);
            row.setOnClickListener(rowClick);
        }
        return row;
    }

    private void showQuickRefillDialog(MedicareDb.Medicine m, String returnScreen) {
        String[] options = {"+10 Pills", "+20 Pills", "+30 Pills"};
        int[] amounts = {10, 20, 30};
        new AlertDialog.Builder(this)
                .setTitle("Refill " + m.name)
                .setItems(options, (d, which) -> {
                    int newTotal = db.refillStock(m.id, amounts[which]);
                    toast(m.name + " refilled (" + newTotal + " pills left)");
                    show(returnScreen);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void drawDashboard() {
        String name = getPreferences(MODE_PRIVATE).getString("name", "Sarah");
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        String salutation = hour < 12 ? "Good Morning" : (hour < 18 ? "Good Afternoon" : "Good Evening");
        text(R.id.txtGreeting, salutation + ", " + name + "!");
        onClick(R.id.btnDashboardProfile, v -> show("profile"));

        List<MedicareDb.Medicine> meds = db.medicines();
        List<MedicareDb.Appointment> appts = db.appointments();

        int totalToday = meds.size();
        int takenToday = 0;
        for (MedicareDb.Medicine m : meds) {
            if (db.hasLoggedToday(m.id)) takenToday++;
        }
        text(R.id.txtProgressSummary, takenToday + " of " + totalToday + " Taken");
        ProgressBar pb = findViewById(R.id.progressToday);
        if (pb != null) {
            pb.setProgress(totalToday == 0 ? 0 : Math.round((takenToday * 100f) / totalToday));
        }

        String today = db.today();
        MedicareDb.Appointment nextAppt = null;
        for (MedicareDb.Appointment a : appts) {
            if (a.date.compareTo(today) >= 0) {
                nextAppt = a;
                break;
            }
        }
        if (nextAppt != null) {
            final long apptTargetId = nextAppt.id;
            text(R.id.txtBannerTitle, nextAppt.title + (nextAppt.doctor.isEmpty() ? "" : " · " + nextAppt.doctor));
            text(R.id.txtBannerSubtitle, nextAppt.date + " at " + nextAppt.time + " • " + safe(nextAppt.location));
            onClick(R.id.cardUpcomingBanner, v -> openAppointment(apptTargetId));
        } else {
            text(R.id.txtBannerTitle, "No upcoming doctor visits");
            text(R.id.txtBannerSubtitle, "Tap here to book your next checkup");
            onClick(R.id.cardUpcomingBanner, v -> newAppointment());
        }

        LinearLayout medList = findViewById(R.id.listToday);
        medList.removeAllViews();
        if (meds.isEmpty()) {
            empty(medList, "No medicines scheduled today. Tap + Add.");
        } else {
            for (int i = 0; i < meds.size(); i++) {
                MedicareDb.Medicine m = meds.get(i);
                boolean taken = db.hasLoggedToday(m.id);
                boolean useOrangeTint = (i % 2 == 1);

                LinearLayout card = new LinearLayout(this);
                card.setOrientation(LinearLayout.HORIZONTAL);
                card.setGravity(Gravity.CENTER_VERTICAL);
                card.setPadding(dp(14), dp(12), dp(14), dp(12));
                card.setBackgroundResource(R.drawable.bg_card_16);
                card.setElevation(dp(2));
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
                clp.topMargin = dp(8);
                medList.addView(card, clp);

                TextView iconBox = new TextView(this);
                iconBox.setText("💊");
                iconBox.setTextSize(20);
                iconBox.setGravity(Gravity.CENTER);
                GradientDrawable iconBg = new GradientDrawable();
                iconBg.setColor(Color.parseColor(useOrangeTint ? "#FFF1E6" : "#E6F7F5"));
                iconBg.setCornerRadius(dp(12));
                iconBox.setBackground(iconBg);
                card.addView(iconBox, new LinearLayout.LayoutParams(dp(48), dp(48)));

                LinearLayout infoCol = new LinearLayout(this);
                infoCol.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(0, -2, 1f);
                ilp.leftMargin = dp(12);
                card.addView(infoCol, ilp);

                TextView tvName = new TextView(this);
                tvName.setText(m.name);
                tvName.setTextSize(16);
                tvName.setTextColor(getColor(R.color.navy));
                tvName.setTypeface(null, 1);
                infoCol.addView(tvName);

                TextView tvSub = new TextView(this);
                tvSub.setText(m.dosage + " • " + m.time + " (" + m.stock + " left)");
                tvSub.setTextSize(13);
                tvSub.setTextColor(getColor(R.color.gray));
                infoCol.addView(tvSub);

                TextView toggleBtn = new TextView(this);
                toggleBtn.setGravity(Gravity.CENTER);
                toggleBtn.setTextSize(16);
                GradientDrawable circleBg = new GradientDrawable();
                circleBg.setShape(GradientDrawable.OVAL);
                if (taken) {
                    toggleBtn.setText("✓");
                    toggleBtn.setTextColor(Color.WHITE);
                    circleBg.setColor(Color.parseColor("#148F8B"));
                } else {
                    toggleBtn.setText("🔔");
                    toggleBtn.setTextColor(Color.parseColor("#657487"));
                    circleBg.setColor(Color.parseColor("#E2E8F0"));
                }
                toggleBtn.setBackground(circleBg);
                card.addView(toggleBtn, new LinearLayout.LayoutParams(dp(38), dp(38)));

                toggleBtn.setOnClickListener(v -> {
                    if (!taken) logMedicine(m.id, "Taken", "dashboard");
                    else toast(m.name + " already taken today");
                });
                card.setOnClickListener(v -> openMedicine(m.id));
            }
        }
        onClick(R.id.btnDashboardAddMed, v -> newMedicine(""));
    }

    private void drawVault() {
        List<MedicareDb.Medicine> meds = db.medicines();
        text(R.id.txtVaultCount, meds.size() + " saved");
        LinearLayout list = findViewById(R.id.listMeds);
        if (meds.isEmpty()) {
            empty(list, "No medicines saved. Tap + Add.");
        } else {
            for (MedicareDb.Medicine m : meds) {
                boolean isLow = m.stock <= 5;
                String stockText = m.stock == 0 ? "0 left · Empty!" : (isLow ? m.stock + " left · Low!" : m.stock + " left");
                compactRow(list, m.name, m.dosage + " · " + m.time + " · " + stockText,
                        "+ Refill", isLow,
                        v -> openMedicine(m.id),
                        v -> showQuickRefillDialog(m, "vault"));
            }
        }
        onClick(R.id.btnVaultBack, v -> show("dashboard"));
        onClick(R.id.btnVaultAdd, v -> newMedicine(""));
        onClick(R.id.btnVaultSearch, v -> show("search"));
    }

    private void newMedicine(String prefill) {
        medId = -1;
        show("med_form");
        ((EditText) findViewById(R.id.editMedName)).setText(prefill);
    }

    private void openMedicine(long id) { medId = id; show("med_detail"); }

    private void drawMedForm() {
        MedicareDb.Medicine existing = medId > 0 ? db.medicine(medId) : null;
        draftPhoto = existing != null ? existing.photo : "";
        text(R.id.txtMedFormTitle, existing == null ? "Add Medicine" : "Edit Medicine");
        if (existing != null) {
            ((EditText) findViewById(R.id.editMedName)).setText(existing.name);
            ((EditText) findViewById(R.id.editDosage)).setText(existing.dosage);
            ((EditText) findViewById(R.id.editTime)).setText(existing.time);
            ((EditText) findViewById(R.id.editStock)).setText(String.valueOf(existing.stock));
            ((EditText) findViewById(R.id.editInstructions)).setText(existing.instructions);
            showPhoto(R.id.imgMedPreview, draftPhoto);
        }

        onClick(R.id.chipMed1, v -> text(R.id.editMedName, "Paracetamol"));
        onClick(R.id.chipMed2, v -> text(R.id.editMedName, "Vitamin C"));
        onClick(R.id.chipDose1, v -> text(R.id.editDosage, "1 tab"));
        onClick(R.id.chipDose2, v -> text(R.id.editDosage, "2 tabs"));
        onClick(R.id.chipDose3, v -> text(R.id.editDosage, "5 ml"));
        onClick(R.id.chipNote1, v -> text(R.id.editInstructions, "After meal"));
        onClick(R.id.chipNote2, v -> text(R.id.editInstructions, "Before meal"));

        onClick(R.id.btnStockMinus, v -> {
            int cur = 0;
            try { cur = Integer.parseInt(value(R.id.editStock)); } catch (Exception ignored) {}
            text(R.id.editStock, String.valueOf(Math.max(0, cur - 1)));
        });
        onClick(R.id.btnStockPlus, v -> {
            int cur = 0;
            try { cur = Integer.parseInt(value(R.id.editStock)); } catch (Exception ignored) {}
            text(R.id.editStock, String.valueOf(cur + 1));
        });

        onClick(R.id.editTime, v -> timePicker(R.id.editTime));
        onClick(R.id.btnMedGallery, v -> {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.setType("image/*"); intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            startActivityForResult(intent, PICK_PHOTO);
        });
        onClick(R.id.btnMedCamera, v -> {
            Intent camera = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            if (camera.resolveActivity(getPackageManager()) != null) startActivityForResult(camera, TAKE_PHOTO);
            else toast("Camera not available");
        });
        onClick(R.id.btnMedSave, v -> {
            String name = value(R.id.editMedName), dosage = value(R.id.editDosage), time = value(R.id.editTime);
            if (missing(name, dosage, time)) { toast("Fill name, dosage & time"); return; }
            int stock;
            try { stock = Math.max(0, Integer.parseInt(value(R.id.editStock))); }
            catch (NumberFormatException e) { stock = 0; }
            MedicareDb.Medicine m = existing == null ? new MedicareDb.Medicine() : existing;
            m.name = name; m.dosage = dosage; m.time = time; m.stock = stock;
            m.instructions = value(R.id.editInstructions); m.photo = draftPhoto;
            long newId = db.saveMedicine(m);
            if (newId > 0) {
                Reminders.scheduleMedicine(this, newId);
                medId = newId;
                toast("Saved");
                show("vault");
            } else {
                toast("Save failed");
            }
        });
        onClick(R.id.btnMedCancel, v -> show("vault"));
        onClick(R.id.btnMedBackTop, v -> show("vault"));
    }

    private void showPhoto(int id, String photo) {
        if (photo == null || photo.isEmpty()) return;
        try { ((ImageView) findViewById(id)).setImageURI(Uri.parse(photo)); }
        catch (Exception e) { ((ImageView) findViewById(id)).setImageResource(R.drawable.ic_medicare); }
    }

    private void drawMedDetail() {
        MedicareDb.Medicine m = db.medicine(medId);
        if (m == null) { show("vault"); return; }
        text(R.id.txtDetailName, m.name);
        text(R.id.txtDetailInfo, m.dosage + " · Daily at " + m.time + "\nNote: " + safe(m.instructions) +
                (db.hasLoggedToday(m.id) ? "\n✓ Taken/logged today" : ""));
        showPhoto(R.id.imgMedDetail, m.photo);

        EditText editStock = findViewById(R.id.editDetailStock);
        editStock.setText(String.valueOf(m.stock));
        text(R.id.txtStockStatus, m.stock <= 5 ? "⚠ Low stock (" + m.stock + " left)" : "Tap - / + or type count");

        editStock.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                int val = 0;
                try { val = Math.max(0, Integer.parseInt(s.toString().trim())); } catch (Exception ignored) {}
                MedicareDb.Medicine cur = db.medicine(m.id);
                if (cur != null && cur.stock != val) {
                    cur.stock = val;
                    db.saveMedicine(cur);
                    text(R.id.txtStockStatus, val <= 5 ? "⚠ Low stock (" + val + " left)" : "Updated: " + val + " pills");
                }
            }
        });

        onClick(R.id.btnDetailStockMinus, v -> {
            int cur = 0;
            try { cur = Integer.parseInt(editStock.getText().toString().trim()); } catch (Exception ignored) {}
            editStock.setText(String.valueOf(Math.max(0, cur - 1)));
        });

        onClick(R.id.btnDetailStockPlus, v -> {
            int cur = 0;
            try { cur = Integer.parseInt(editStock.getText().toString().trim()); } catch (Exception ignored) {}
            editStock.setText(String.valueOf(cur + 1));
        });

        onClick(R.id.btnDetailTaken, v -> logMedicine(m.id, "Taken", "med_detail"));
        onClick(R.id.btnDetailSkip, v -> logMedicine(m.id, "Skipped", "med_detail"));
        onClick(R.id.btnDetailEdit, v -> show("med_form"));
        onClick(R.id.btnDetailDelete, v -> new AlertDialog.Builder(this)
                .setTitle("Delete " + m.name + "?").setMessage("Remove this medicine and reminder?")
                .setNegativeButton("Cancel", null).setPositiveButton("Delete", (dialog, which) -> {
                    Reminders.cancelMedicine(this, m.id); db.deleteMedicine(m.id); show("vault");
                }).show());
        onClick(R.id.btnDetailBack, v -> show("vault"));
    }

    private void logMedicine(long id, String status, String after) {
        if (id <= 0) { toast("Add a medicine first"); show("profile"); return; }
        boolean saved = db.logDose(id, status);
        if (!saved) {
            toast("Already logged today");
            show(after);
            return;
        }
        MedicareDb.Medicine updated = db.medicine(id);
        if ("Taken".equals(status) && updated != null) {
            if (updated.stock == 0) {
                new AlertDialog.Builder(this)
                        .setTitle("⚠ Pills Finished!")
                        .setMessage(updated.name + " has 0 pills left. Refill stock now?")
                        .setPositiveButton("+10 Pills", (d, w) -> {
                            db.refillStock(id, 10);
                            toast("Refilled +10 pills");
                            show(after);
                        })
                        .setNeutralButton("+30 Pills", (d, w) -> {
                            db.refillStock(id, 30);
                            toast("Refilled +30 pills");
                            show(after);
                        })
                        .setNegativeButton("Later", (d, w) -> show(after))
                        .show();
                return;
            } else if (updated.stock <= 5) {
                toast("⚠ Low stock: " + updated.stock + " " + updated.name + " pill(s) left!");
            } else {
                toast("Taken! " + updated.stock + " pill(s) left");
            }
        } else {
            toast("Marked " + status.toLowerCase(Locale.US));
        }
        show(after);
    }

    private final String[][] examples = {
            {"Vitamin C", "1 tab · Daily supplement"},
            {"Paracetamol", "1 tab · Pain / fever relief"},
            {"Cetirizine", "1 tab · Allergy relief"},
            {"Omeprazole", "1 cap · Stomach / gastric"},
            {"Calcium", "1 tab · Bone supplement"}
    };

    private void drawSearch() {
        EditText search = findViewById(R.id.editSearch);
        fillDirectory("");
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { fillDirectory(s.toString()); }
            @Override public void afterTextChanged(Editable s) {}
        });
        onClick(R.id.btnSearchBack, v -> show("vault"));
    }

    private void fillDirectory(String filter) {
        LinearLayout list = findViewById(R.id.listDirectory);
        list.removeAllViews();
        int matches = 0;
        for (String[] ex : examples) {
            if (!ex[0].toLowerCase(Locale.US).contains(filter.toLowerCase(Locale.US))) continue;
            matches++;
            compactRow(list, ex[0], ex[1], "+ Add", false,
                    v -> newMedicine(ex[0]),
                    v -> newMedicine(ex[0]));
        }
        if (matches == 0) empty(list, "No matches found.");
    }

    private void newAppointment() { appointmentId = -1; show("appt_form"); }
    private void openAppointment(long id) { appointmentId = id; show("appt_detail"); }

    private void drawAppointments() {
        List<MedicareDb.Appointment> data = db.appointments();
        Set<String> apptDates = new HashSet<>();
        for (MedicareDb.Appointment a : data) apptDates.add(a.date);

        text(R.id.txtCalendarMonth, new SimpleDateFormat("MMMM yyyy", Locale.US).format(calendarCursor.getTime()));
        onClick(R.id.btnCalPrev, v -> { calendarCursor.add(Calendar.MONTH, -1); drawAppointments(); });
        onClick(R.id.btnCalNext, v -> { calendarCursor.add(Calendar.MONTH, 1); drawAppointments(); });

        LinearLayout grid = findViewById(R.id.calendarGridContainer);
        grid.removeAllViews();
        Calendar cal = (Calendar) calendarCursor.clone();
        cal.set(Calendar.DAY_OF_MONTH, 1);
        int firstDow = cal.get(Calendar.DAY_OF_WEEK) - 1;
        int daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH);
        String ymPrefix = new SimpleDateFormat("yyyy-MM-", Locale.US).format(cal.getTime());

        int dayNum = 1;
        for (int week = 0; week < 6 && dayNum <= daysInMonth; week++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(0, dp(3), 0, dp(3));
            grid.addView(row);

            for (int dow = 0; dow < 7; dow++) {
                FrameLayout cellWrap = new FrameLayout(this);
                cellWrap.setLayoutParams(new LinearLayout.LayoutParams(0, dp(34), 1f));
                row.addView(cellWrap);

                if ((week == 0 && dow < firstDow) || dayNum > daysInMonth) continue;
                String dateStr = ymPrefix + String.format(Locale.US, "%02d", dayNum);
                boolean hasAppt = apptDates.contains(dateStr);

                TextView dayTv = new TextView(this);
                dayTv.setText(String.valueOf(dayNum));
                dayTv.setGravity(Gravity.CENTER);
                dayTv.setTextSize(13);
                FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(dp(30), dp(30), Gravity.CENTER);

                if (hasAppt) {
                    dayTv.setTextColor(Color.WHITE);
                    dayTv.setTypeface(null, 1);
                    GradientDrawable pill = new GradientDrawable();
                    pill.setColor(Color.parseColor("#F97316"));
                    pill.setCornerRadius(dp(15));
                    dayTv.setBackground(pill);
                } else {
                    dayTv.setTextColor(getColor(R.color.navy));
                }
                cellWrap.addView(dayTv, dlp);
                dayNum++;
            }
        }

        LinearLayout list = findViewById(R.id.listAppointments);
        list.removeAllViews();
        if (data.isEmpty()) {
            empty(list, "No consultations scheduled. Tap + Book.");
        } else {
            for (int i = 0; i < data.size(); i++) {
                MedicareDb.Appointment a = data.get(i);
                boolean isNext = (i == 0);
                int accentColor = Color.parseColor(isNext ? "#F97316" : "#148F8B");
                int badgeBgColor = Color.parseColor(isNext ? "#FFF1E6" : "#E6F7F5");

                LinearLayout card = new LinearLayout(this);
                card.setOrientation(LinearLayout.HORIZONTAL);
                card.setGravity(Gravity.CENTER_VERTICAL);
                card.setBackgroundResource(R.drawable.bg_card_16);
                card.setElevation(dp(2));
                card.setPadding(dp(12), dp(12), dp(14), dp(12));
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
                clp.topMargin = dp(8);
                list.addView(card, clp);

                View accentBar = new View(this);
                GradientDrawable barBg = new GradientDrawable();
                barBg.setColor(accentColor);
                barBg.setCornerRadius(dp(2));
                accentBar.setBackground(barBg);
                card.addView(accentBar, new LinearLayout.LayoutParams(dp(4), dp(42)));

                LinearLayout info = new LinearLayout(this);
                info.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(0, -2, 1f);
                ilp.leftMargin = dp(12);
                card.addView(info, ilp);

                TextView tTitle = new TextView(this);
                tTitle.setText(a.doctor.isEmpty() ? a.title : a.doctor);
                tTitle.setTextSize(15);
                tTitle.setTextColor(getColor(R.color.navy));
                tTitle.setTypeface(null, 1);
                info.addView(tTitle);

                TextView tSub = new TextView(this);
                tSub.setText(a.title + " • " + safe(a.location));
                tSub.setTextSize(12);
                tSub.setTextColor(getColor(R.color.gray));
                info.addView(tSub);

                TextView dateBadge = new TextView(this);
                dateBadge.setText(formatShortDate(a.date));
                dateBadge.setTextSize(12);
                dateBadge.setTextColor(accentColor);
                dateBadge.setTypeface(null, 1);
                dateBadge.setPadding(dp(10), dp(5), dp(10), dp(5));
                GradientDrawable badgeBg = new GradientDrawable();
                badgeBg.setColor(badgeBgColor);
                badgeBg.setCornerRadius(dp(10));
                dateBadge.setBackground(badgeBg);
                card.addView(dateBadge);

                card.setOnClickListener(v -> openAppointment(a.id));
            }
        }
        onClick(R.id.btnApptsBack, v -> show("dashboard"));
        onClick(R.id.btnAddAppointment, v -> newAppointment());
    }

    private String formatShortDate(String yyyyMmDd) {
        try {
            Date d = new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(yyyyMmDd);
            if (d != null) return new SimpleDateFormat("MMM d", Locale.US).format(d);
        } catch (Exception ignored) {}
        return yyyyMmDd;
    }

    private String mapHtml(double lat, double lng, boolean interactive) {
        return "<!DOCTYPE html><html><head>" +
                "<meta name='viewport' content='width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no'/>" +
                "<link rel='stylesheet' href='https://unpkg.com/leaflet@1.9.4/dist/leaflet.css'/>" +
                "<script src='https://unpkg.com/leaflet@1.9.4/dist/leaflet.js'></script>" +
                "<style>html,body,#map{height:100%;margin:0;padding:0;}</style></head><body>" +
                "<div id='map'></div><script>" +
                "var map=L.map('map',{zoomControl:true}).setView([" + lat + "," + lng + "],15);" +
                "L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png',{maxZoom:19,attribution:'© OpenStreetMap'}).addTo(map);" +
                "var marker=L.marker([" + lat + "," + lng + "],{draggable:" + interactive + "}).addTo(map);" +
                (interactive ?
                        "function updatePin(la,ln){marker.setLatLng([la,ln]);if(window.AndroidMap){window.AndroidMap.onPinMoved(la,ln);}}" +
                                "map.on('click',function(e){updatePin(e.latlng.lat,e.latlng.lng);});" +
                                "marker.on('dragend',function(e){var p=marker.getLatLng();updatePin(p.lat,p.lng);});" +
                                "function moveMapTo(la,ln){map.setView([la,ln],16);marker.setLatLng([la,ln]);}" : "") +
                "</script></body></html>";
    }

    @SuppressLint({"SetJavaScriptEnabled", "ClickableViewAccessibility"})
    private void setupMapWebView(WebView webView, double lat, double lng, boolean interactive) {
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        webView.setWebViewClient(new WebViewClient());
        webView.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_DOWN || event.getAction() == MotionEvent.ACTION_MOVE) {
                v.getParent().requestDisallowInterceptTouchEvent(true);
            }
            return false;
        });
        if (interactive) {
            webView.addJavascriptInterface(new Object() {
                @JavascriptInterface
                public void onPinMoved(double newLat, double newLng) {
                    draftLat = newLat;
                    draftLng = newLng;
                    runOnUiThread(() -> {
                        text(R.id.txtMapCoords, String.format(Locale.US, "📍 %.5f, %.5f", newLat, newLng));
                        reverseGeocode(newLat, newLng);
                    });
                }
            }, "AndroidMap");
        }
        webView.loadDataWithBaseURL("https://unpkg.com", mapHtml(lat, lng, interactive), "text/html", "UTF-8", null);
    }

    private void reverseGeocode(double lat, double lng) {
        new Thread(() -> {
            try {
                Geocoder geocoder = new Geocoder(this, Locale.getDefault());
                List<Address> results = geocoder.getFromLocation(lat, lng, 1);
                if (results != null && !results.isEmpty()) {
                    Address addr = results.get(0);
                    String feature = addr.getFeatureName();
                    String line = addr.getAddressLine(0);
                    String label = (line != null && !line.isEmpty()) ? line : feature;
                    if (label != null && !label.isEmpty()) {
                        runOnUiThread(() -> {
                            EditText locEdit = findViewById(R.id.editLocation);
                            if (locEdit != null) locEdit.setText(label);
                        });
                    }
                }
            } catch (Exception ignored) { }
        }).start();
    }

    private void searchHospitalOnMap(WebView webView, String query) {
        if (query.trim().isEmpty()) {
            toast("Enter clinic/hospital name");
            return;
        }
        toast("Searching...");
        new Thread(() -> {
            try {
                Geocoder geocoder = new Geocoder(this, Locale.getDefault());
                List<Address> results = geocoder.getFromLocationName(query, 1);
                if (results != null && !results.isEmpty()) {
                    Address addr = results.get(0);
                    draftLat = addr.getLatitude();
                    draftLng = addr.getLongitude();
                    String fullAddr = addr.getAddressLine(0) != null ? addr.getAddressLine(0) : query;
                    runOnUiThread(() -> {
                        ((EditText) findViewById(R.id.editLocation)).setText(fullAddr);
                        text(R.id.txtMapCoords, String.format(Locale.US, "📍 %.5f, %.5f", draftLat, draftLng));
                        webView.evaluateJavascript("if(typeof moveMapTo==='function'){moveMapTo(" + draftLat + "," + draftLng + ");}", null);
                    });
                } else {
                    runOnUiThread(() -> toast("Not found — tap pin on map"));
                }
            } catch (Exception e) {
                runOnUiThread(() -> toast("Tap pin directly on map"));
            }
        }).start();
    }

    private void openInGoogleMaps(String locationName, double lat, double lng, boolean navigate) {
        Uri uri;
        String encoded = Uri.encode(locationName == null ? "" : locationName.trim());
        if (navigate) {
            uri = (lat != 0.0 || lng != 0.0) ? Uri.parse("google.navigation:q=" + lat + "," + lng) : Uri.parse("google.navigation:q=" + encoded);
        } else {
            uri = (lat != 0.0 || lng != 0.0) ? Uri.parse("geo:" + lat + "," + lng + "?q=" + lat + "," + lng + "(" + encoded + ")") : Uri.parse("geo:0,0?q=" + encoded);
        }
        Intent mapIntent = new Intent(Intent.ACTION_VIEW, uri);
        mapIntent.setPackage("com.google.android.apps.maps");
        if (mapIntent.resolveActivity(getPackageManager()) != null) {
            startActivity(mapIntent);
        } else {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/search/?api=1&query=" + encoded)));
        }
    }

    private void drawAppointmentForm() {
        MedicareDb.Appointment existing = appointmentId > 0 ? db.appointment(appointmentId) : null;
        text(R.id.txtApptFormTitle, existing == null ? "New Visit" : "Edit Visit");
        draftLat = (existing != null && existing.lat != 0.0) ? existing.lat : 3.0738;
        draftLng = (existing != null && existing.lng != 0.0) ? existing.lng : 101.5183;

        WebView webMap = findViewById(R.id.webMapPicker);
        setupMapWebView(webMap, draftLat, draftLng, true);

        onClick(R.id.chipAppt1, v -> text(R.id.editApptTitle, "Checkup"));
        onClick(R.id.chipAppt2, v -> text(R.id.editApptTitle, "Lab Test"));

        if (existing != null) {
            ((EditText) findViewById(R.id.editApptTitle)).setText(existing.title);
            ((EditText) findViewById(R.id.editDoctor)).setText(existing.doctor);
            ((EditText) findViewById(R.id.editApptDate)).setText(existing.date);
            ((EditText) findViewById(R.id.editApptTime)).setText(existing.time);
            ((EditText) findViewById(R.id.editLocation)).setText(existing.location);
            ((EditText) findViewById(R.id.editPhone)).setText(existing.phone);
            ((EditText) findViewById(R.id.editApptNotes)).setText(existing.notes);
            if (existing.lat != 0.0 || existing.lng != 0.0) {
                text(R.id.txtMapCoords, String.format(Locale.US, "📍 %.5f, %.5f", existing.lat, existing.lng));
            }
        }
        onClick(R.id.btnSearchMap, v -> searchHospitalOnMap(webMap, value(R.id.editLocation)));
        onClick(R.id.btnPickInGoogleMaps, v -> openInGoogleMaps(value(R.id.editLocation), draftLat, draftLng, false));
        onClick(R.id.editApptDate, v -> datePicker(R.id.editApptDate));
        onClick(R.id.editApptTime, v -> timePicker(R.id.editApptTime));
        onClick(R.id.btnSaveAppt, v -> {
            String title = value(R.id.editApptTitle), location = value(R.id.editLocation), date = value(R.id.editApptDate), time = value(R.id.editApptTime);
            if (missing(title, location, date, time)) { toast("Fill title, location, date & time"); return; }
            MedicareDb.Appointment a = existing == null ? new MedicareDb.Appointment() : existing;
            a.title = title; a.location = location; a.lat = draftLat; a.lng = draftLng;
            a.date = date; a.time = time; a.doctor = value(R.id.editDoctor);
            a.phone = value(R.id.editPhone); a.notes = value(R.id.editApptNotes);
            long id = db.saveAppointment(a);
            if (id > 0) { Reminders.scheduleAppointment(this, id); toast("Visit saved"); show("appointments"); }
            else toast("Save failed");
        });
        onClick(R.id.btnCancelAppt, v -> show("appointments"));
        onClick(R.id.btnApptBackTop, v -> show("appointments"));
    }

    private void drawAppointmentDetail() {
        MedicareDb.Appointment a = db.appointment(appointmentId);
        if (a == null) { show("appointments"); return; }
        text(R.id.txtApptDetailTitle, a.title);
        text(R.id.txtApptDetailBody, "📍 " + safe(a.location) + "\n📅 " + a.date + " · " + a.time +
                "\n🩺 Dr: " + safe(a.doctor) + " · Tel: " + safe(a.phone) + "\n📝 " + safe(a.notes));
        View mapBox = findViewById(R.id.boxDetailMap);
        WebView detailMap = findViewById(R.id.webDetailMap);
        if (a.lat != 0.0 || a.lng != 0.0) {
            mapBox.setVisibility(View.VISIBLE);
            setupMapWebView(detailMap, a.lat, a.lng, false);
        } else {
            mapBox.setVisibility(View.GONE);
        }
        onClick(R.id.btnOpenMap, v -> openInGoogleMaps(a.location, a.lat, a.lng, true));
        onClick(R.id.btnEditAppt, v -> show("appt_form"));
        onClick(R.id.btnDeleteAppt, v -> new AlertDialog.Builder(this).setTitle("Delete visit?")
                .setMessage("Remove this visit and reminder?")
                .setNegativeButton("Cancel", null).setPositiveButton("Delete", (dialog, which) -> {
                    Reminders.cancelAppointment(this, a.id); db.deleteAppointment(a.id); show("appointments");
                }).show());
        onClick(R.id.btnBackAppts, v -> show("appointments"));
    }

    private void drawHistory() {
        List<MedicareDb.DoseLog> allLogs = db.logs();
        Map<String, String> dateStatus = new HashMap<>();
        int takenCount = 0;
        for (MedicareDb.DoseLog log : allLogs) {
            if ("Taken".equals(log.status)) takenCount++;
            if (!dateStatus.containsKey(log.date) || "Taken".equals(log.status)) {
                dateStatus.put(log.date, log.status);
            }
        }
        int rate = allLogs.isEmpty() ? 0 : Math.round((takenCount * 100f) / allLogs.size());
        text(R.id.txtWeeklyRate, rate + "%");

        LinearLayout weekRow = findViewById(R.id.weeklyComplianceRow);
        weekRow.removeAllViews();
        String[] dayLabels = {"M", "T", "W", "T", "F", "S", "S"};
        Calendar weekCal = Calendar.getInstance();
        weekCal.setFirstDayOfWeek(Calendar.MONDAY);
        weekCal.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY);
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);

        for (int i = 0; i < 7; i++) {
            String dKey = sdf.format(weekCal.getTime());
            String status = dateStatus.get(dKey);

            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER_HORIZONTAL);
            col.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
            weekRow.addView(col);

            TextView badge = new TextView(this);
            badge.setGravity(Gravity.CENTER);
            badge.setTextSize(14);
            badge.setTypeface(null, 1);
            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);

            if ("Taken".equals(status)) {
                badge.setText("✓");
                badge.setTextColor(Color.WHITE);
                circle.setColor(Color.parseColor("#148F8B"));
            } else if ("Skipped".equals(status)) {
                badge.setText("!");
                badge.setTextColor(Color.WHITE);
                circle.setColor(Color.parseColor("#F97316"));
            } else {
                badge.setText("-");
                badge.setTextColor(getColor(R.color.gray));
                circle.setColor(Color.parseColor("#E2E8F0"));
            }
            badge.setBackground(circle);
            col.addView(badge, new LinearLayout.LayoutParams(dp(32), dp(32)));

            TextView lbl = new TextView(this);
            lbl.setText(dayLabels[i]);
            lbl.setTextSize(12);
            lbl.setTextColor(getColor(R.color.gray));
            lbl.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(-2, -2);
            llp.topMargin = dp(6);
            col.addView(lbl, llp);

            weekCal.add(Calendar.DAY_OF_YEAR, 1);
        }

        onClick(R.id.btnHistoryBack, v -> show("dashboard"));
        Button btnDevice = findViewById(R.id.btnCaptureDeviceHistory);
        btnDevice.setText(showDeviceLogMode ? "💊 App Logs" : "📲 Device");
        btnDevice.setOnClickListener(v -> {
            if (!showDeviceLogMode) {
                captureDeviceHistory();
            } else {
                showDeviceLogMode = false;
                drawHistory();
            }
        });

        LinearLayout list = findViewById(R.id.listHistory);
        list.removeAllViews();

        if (showDeviceLogMode) {
            text(R.id.txtHistorySubtitle, "Captured Device History");
            List<String[]> deviceEntries = readDeviceHistoryEntries();
            if (deviceEntries.isEmpty()) {
                empty(list, "No recent device calendar or call history found.");
            } else {
                for (String[] entry : deviceEntries) {
                    compactRow(list, entry[0], entry[1], null, false, null, null);
                }
            }
            return;
        }

        text(R.id.txtHistorySubtitle, "Dose Log History");
        if (allLogs.isEmpty()) {
            empty(list, "No dose logs yet.");
        } else {
            for (MedicareDb.DoseLog log : allLogs) {
                boolean isTaken = "Taken".equals(log.status);
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setBackgroundResource(R.drawable.bg_card_16);
                row.setElevation(dp(1));
                row.setPadding(dp(14), dp(12), dp(14), dp(12));
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
                rlp.topMargin = dp(8);
                list.addView(row, rlp);

                LinearLayout left = new LinearLayout(this);
                left.setOrientation(LinearLayout.VERTICAL);
                left.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
                row.addView(left);

                TextView tName = new TextView(this);
                tName.setText(log.name);
                tName.setTextSize(15);
                tName.setTextColor(getColor(R.color.navy));
                tName.setTypeface(null, 1);
                left.addView(tName);

                TextView tTime = new TextView(this);
                tTime.setText(log.timestamp);
                tTime.setTextSize(12);
                tTime.setTextColor(getColor(R.color.gray));
                left.addView(tTime);

                TextView pill = new TextView(this);
                pill.setText(log.status);
                pill.setTextSize(12);
                pill.setTypeface(null, 1);
                pill.setPadding(dp(12), dp(5), dp(12), dp(5));
                GradientDrawable pillBg = new GradientDrawable();
                pillBg.setCornerRadius(dp(12));
                if (isTaken) {
                    pill.setTextColor(Color.parseColor("#0F766E"));
                    pillBg.setColor(Color.parseColor("#E6F7F5"));
                } else {
                    pill.setTextColor(Color.parseColor("#C2410C"));
                    pillBg.setColor(Color.parseColor("#FFEDD5"));
                }
                pill.setBackground(pillBg);
                row.addView(pill);
            }
        }
    }

    private void captureDeviceHistory() {
        boolean hasCal = checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED;
        boolean hasCall = checkSelfPermission(Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED;
        if (!hasCal || !hasCall) {
            requestPermissions(new String[]{Manifest.permission.READ_CALENDAR, Manifest.permission.READ_CALL_LOG}, ASK_DEVICE_HISTORY);
            return;
        }
        showDeviceLogMode = true;
        toast("Device history captured");
        drawHistory();
    }

    private List<String[]> readDeviceHistoryEntries() {
        List<String[]> items = new ArrayList<>();
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);
        if (checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED) {
            try (Cursor c = getContentResolver().query(
                    CalendarContract.Events.CONTENT_URI,
                    new String[]{CalendarContract.Events.TITLE, CalendarContract.Events.DTSTART},
                    null, null, CalendarContract.Events.DTSTART + " DESC")) {
                int count = 0;
                while (c != null && c.moveToNext() && count < 3) {
                    String title = c.getString(0);
                    long ts = c.getLong(1);
                    if (title != null && !title.trim().isEmpty()) {
                        items.add(new String[]{"📅 Calendar: " + title, fmt.format(new Date(ts))});
                        count++;
                    }
                }
            } catch (Exception ignored) {}
        }
        if (checkSelfPermission(Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED) {
            try (Cursor c = getContentResolver().query(
                    CallLog.Calls.CONTENT_URI,
                    new String[]{CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME, CallLog.Calls.DATE, CallLog.Calls.DURATION},
                    null, null, CallLog.Calls.DATE + " DESC")) {
                int count = 0;
                while (c != null && c.moveToNext() && count < 3) {
                    String num = c.getString(0);
                    String cname = c.getString(1);
                    long ts = c.getLong(2);
                    String dur = c.getString(3);
                    String label = (cname != null && !cname.isEmpty()) ? cname + " (" + num + ")" : num;
                    items.add(new String[]{"📞 Call: " + safe(label), fmt.format(new Date(ts)) + " · " + dur + "s"});
                    count++;
                }
            } catch (Exception ignored) {}
        }
        if (items.isEmpty()) {
            items.add(new String[]{"📱 Device Active · Android " + Build.VERSION.RELEASE, "Captured " + fmt.format(new Date())});
            items.add(new String[]{"💊 Saved Medicines: " + db.medicines().size() + " · Visits: " + db.appointments().size(), "Synced locally"});
        }
        return items;
    }

    private void drawProfile() {
        android.content.SharedPreferences preferences = getPreferences(MODE_PRIVATE);
        ((EditText) findViewById(R.id.editDisplayName)).setText(preferences.getString("name", "Sarah"));
        Switch notifications = findViewById(R.id.switchNotifications);
        notifications.setChecked(preferences.getBoolean("notifications", true));
        notifications.setOnCheckedChangeListener((buttonView, checked) -> {
            preferences.edit().putBoolean("notifications", checked).apply();
            if (checked) { askNotificationPermission(); Reminders.scheduleAll(this); }
            else Reminders.cancelAll(this);
            toast(checked ? "Alerts ON" : "Alerts OFF");
        });
        onClick(R.id.btnProfileBack, v -> show("dashboard"));
        onClick(R.id.btnSaveProfile, v -> {
            String name = value(R.id.editDisplayName);
            preferences.edit().putString("name", name.isEmpty() ? "Sarah" : name).apply();
            toast("Saved");
        });
        onClick(R.id.btnTryAlarm, v -> {
            alarmKind = "medicine";
            List<MedicareDb.Medicine> meds = db.medicines();
            medId = meds.isEmpty() ? -1 : meds.get(0).id;
            show("alarm");
        });
        onClick(R.id.btnBackWelcome, v -> show("welcome"));
    }

    private void datePicker(int editId) {
        Calendar c = Calendar.getInstance();
        new DatePickerDialog(this, (view, y, m, d) -> text(editId, String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d)),
                c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void timePicker(int editId) {
        Calendar c = Calendar.getInstance();
        new TimePickerDialog(this, (view, h, m) -> text(editId, String.format(Locale.US, "%02d:%02d", h, m)),
                c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), true).show();
    }

    private void askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, ASK_NOTIFICATIONS);
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == ASK_NOTIFICATIONS && grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            Reminders.scheduleAll(this);
        } else if (requestCode == ASK_DEVICE_HISTORY) {
            showDeviceLogMode = true;
            toast("Device history captured");
            if ("history".equals(screen)) drawHistory();
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || !"med_form".equals(screen)) return;
        if (requestCode == PICK_PHOTO && data.getData() != null) {
            Uri uri = data.getData();
            try { getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION); }
            catch (SecurityException ignored) { }
            draftPhoto = uri.toString(); showPhoto(R.id.imgMedPreview, draftPhoto);
        } else if (requestCode == TAKE_PHOTO) {
            Object image = data.getExtras() == null ? null : data.getExtras().get("data");
            if (image instanceof Bitmap) {
                File file = new File(getFilesDir(), "medicine_" + System.currentTimeMillis() + ".jpg");
                try (FileOutputStream stream = new FileOutputStream(file)) {
                    ((Bitmap) image).compress(Bitmap.CompressFormat.JPEG, 88, stream);
                    draftPhoto = Uri.fromFile(file).toString(); showPhoto(R.id.imgMedPreview, draftPhoto);
                } catch (Exception e) { toast("Photo save failed"); }
            }
        }
    }

    @Override public void onBackPressed() {
        switch (screen) {
            case "welcome": super.onBackPressed(); break;
            case "med_form": case "med_detail": case "search": show("vault"); break;
            case "appt_form": case "appt_detail": show("appointments"); break;
            case "dashboard": show("welcome"); break;
            default: show("dashboard"); break;
        }
    }
}
