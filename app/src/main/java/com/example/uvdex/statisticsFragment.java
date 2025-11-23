package com.example.uvdex;

import android.annotation.SuppressLint;
import android.app.AlertDialog;
import android.graphics.Color;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebView;
import android.widget.CalendarView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;

import com.github.mikephil.charting.data.Entry;
import com.github.mikephil.charting.highlight.Highlight;
import com.github.mikephil.charting.listener.OnChartValueSelectedListener;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.*;

import com.github.mikephil.charting.charts.BarChart;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.data.BarData;
import com.github.mikephil.charting.data.BarDataSet;
import com.github.mikephil.charting.data.BarEntry;
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter;
import com.github.mikephil.charting.utils.ColorTemplate;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;

public class statisticsFragment extends Fragment {

    private WebView webView;
    public statisticsFragment() {
        // Required empty public constructor
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {

        View view = inflater.inflate(R.layout.fragment_stats, container, false);
        BarChart barChart = view.findViewById(R.id.barChart);
        BarChart uvChart = view.findViewById(R.id.uvIndexValueChart);


        FirebaseAuth auth = FirebaseAuth.getInstance();
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) {
            return view; // user not logged in
        }

        String[] days = {"Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"};
        int[] counts = new int[7];
        float[] uvCounts = new float[7];
        String[] dateKeys = new String[7];

        // ---- Sunscreen Application Tracker ----
        String uid = user.getUid();
        DatabaseReference ref = FirebaseDatabase.getInstance()
                .getReference("sunscreen_stats")
                .child(uid); // each user has their node

        ZonedDateTime now = ZonedDateTime.now(ZoneId.systemDefault());
        ZonedDateTime weekStart = now.with(java.time.temporal.TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                .toLocalDate().atStartOfDay(ZoneId.systemDefault());
        ZonedDateTime weekEnd = weekStart.plusDays(7);

        ZonedDateTime temp = weekStart;
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd");
        for (int i = 0; i < 7; i++){
            dateKeys[i] = temp.format(fmt);
            temp = temp.plusDays(1);
        }

        ref.get().addOnSuccessListener(snapshot -> {
            Arrays.fill(counts, 0);

            for (DataSnapshot dateNode : snapshot.getChildren()) {
                Long countL = dateNode.child("applicationCount").getValue(Long.class);
                if (countL == null) continue;
                int c = Math.max(0, countL.intValue());

                Long ts = dateNode.child("lastApplicationTime").getValue(Long.class);
                ZonedDateTime when;
                if (ts != null) {
                    when = Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault());
                } else {
                    when = parseDateKeyAsZdt(dateNode.getKey(), ZoneId.systemDefault());
                    if (when == null) continue;
                }

                if (!when.isBefore(weekStart) && when.isBefore(weekEnd)) {
                    int idx = dayIndexMon0(when.getDayOfWeek()); // 0..6 (Mon..Sun)
                    counts[idx] += c;
                }
            }

            ArrayList<BarEntry> entries = new ArrayList<>();
            for (int i = 0; i < 7; i++) {
                entries.add(new BarEntry(i, counts[i]));
            }

            BarDataSet dataSet = new BarDataSet(entries, "Sunscreen Application Tracker");
            dataSet.setColors(ColorTemplate.COLORFUL_COLORS);
            dataSet.setValueTextColor(Color.BLACK);
            dataSet.setValueTextSize(12f);

            BarData barData = new BarData(dataSet);
            barData.setBarWidth(0.7f);
            barChart.setData(barData);
            styleAxis(barChart, days);
            barChart.setFitBars(true);
            barChart.invalidate();

        }).addOnFailureListener(e -> {
            ArrayList<BarEntry> entries = new ArrayList<>();
            for (int i = 0; i < 7; i++) entries.add(new BarEntry(i, 0));
            BarDataSet dataSet = new BarDataSet(entries, "Sunscreen Application Tracker");
            BarData barData = new BarData(dataSet);
            styleAxis(barChart, days);
            barChart.setData(barData);
            barChart.invalidate();
            barChart.setScaleEnabled(false);
            barChart.setPinchZoom(false);
            barChart.setDoubleTapToZoomEnabled(false);
            barChart.setTouchEnabled(true);
            barChart.setHighlightPerTapEnabled(true);
            barChart.setClickable(true);
        });


        // ----------------- For Display -----------------------//
        FloatingActionButton fabCalendar = view.findViewById(R.id.floatingActionButton6);

        fabCalendar.setOnClickListener(v -> {
            showCalendarDialog(fmt);
        });


        // ------------------------- UV Chart code ----------------------------------------//
        DatabaseReference samplesRef = FirebaseDatabase.getInstance()
                .getReference("readings").child(uid).child("samples");

        long weekStartMs = weekStart.toInstant().toEpochMilli();
        long weekEndMs = weekEnd.toInstant().toEpochMilli() - 1; // inclusive end

        Query q = samplesRef.orderByChild("ts").startAt(weekStartMs).endAt(weekEndMs);

        // initialize with zeros
        Arrays.fill(uvCounts, 0f);

        // Use addListenerForSingleValueEvent to fetch once for the chart
        q.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(DataSnapshot snapshot) {
                // reset
                Arrays.fill(uvCounts, 0f);

                for (DataSnapshot sampleNode : snapshot.getChildren()) {
                    // Null-safe retrieval
                    Double uviD = sampleNode.child("uvi").getValue(Double.class);
                    Long tsL = sampleNode.child("ts").getValue(Long.class);

                    if (uviD == null || tsL == null) {
                        // try alternate keys (some code wrote "uvi" as Float or Number)
                        Object uviObj = sampleNode.child("uvi").getValue();
                        if (uviObj instanceof Number) {
                            uviD = ((Number) uviObj).doubleValue();
                        } else {
                            continue; // skip if no uvi
                        }
                        Object tsObj = sampleNode.child("ts").getValue();
                        if (tsObj instanceof Number) {
                            tsL = ((Number) tsObj).longValue();
                        } else {
                            continue; // skip if no ts
                        }
                    }

                    // convert timestamp -> local date -> day index
                    ZonedDateTime when = Instant.ofEpochMilli(tsL).atZone(ZoneId.systemDefault());
                    if (!when.isBefore(weekStart) && when.isBefore(weekEnd)) {
                        int idx = dayIndexMon0(when.getDayOfWeek());
                        float uvi = uviD.floatValue();
                        // compute daily MAX (change here to compute average if you want)
                        if (uvi > uvCounts[idx]) uvCounts[idx] = uvi;
                    }
                }

                ArrayList<BarEntry> uvEntries = new ArrayList<>();
                for (int i = 0; i < 7; i++) uvEntries.add(new BarEntry(i, uvCounts[i]));

                BarDataSet uvSet = new BarDataSet(uvEntries, "UV Index (daily max)");
                uvSet.setColors(ColorTemplate.COLORFUL_COLORS);
                uvSet.setValueTextSize(12f);
                BarData uvData = new BarData(uvSet);
                uvData.setBarWidth(0.7f);
                uvChart.setData(uvData);
                styleAxis(uvChart, days);
                uvChart.invalidate();
            }

            @Override
            public void onCancelled(DatabaseError error) {
                // on failure, show zeros
                ArrayList<BarEntry> uvEntries = new ArrayList<>();
                for (int i = 0; i < 7; i++) uvEntries.add(new BarEntry(i, 0f));
                BarDataSet uvSet = new BarDataSet(uvEntries, "UV indices");
                BarData uvData = new BarData(uvSet);
                uvData.setBarWidth(0.7f);

                uvChart.setData(uvData);
                styleAxis(uvChart, days);
                uvChart.invalidate();
            }
        });

        return view;
    }

    private void styleAxis(BarChart chart, String[] days) {
        XAxis x = chart.getXAxis();
        x.setValueFormatter(new IndexAxisValueFormatter(days));
        x.setGranularity(1f);
        x.setPosition(XAxis.XAxisPosition.BOTTOM);
        x.setDrawGridLines(false);

        chart.getAxisLeft().setAxisMinimum(0f);
        chart.getAxisRight().setEnabled(false);
        chart.getDescription().setEnabled(false);
        chart.getLegend().setEnabled(true);
        chart.setFitBars(true);
        chart.animateY(800);
        chart.setScaleEnabled(false);
        chart.setPinchZoom(false);
        chart.setDoubleTapToZoomEnabled(false);
    }
    private int dayIndexMon0(DayOfWeek dow) {
        // Mon=1 .. Sun=7 -> 0..6
        return (dow.getValue() + 6) % 7;
    }

    private ZonedDateTime parseDateKeyAsZdt(String key, ZoneId zone) {
        try {
            java.time.LocalDate d = java.time.LocalDate.parse(key, DateTimeFormatter.ISO_LOCAL_DATE);
            return d.atStartOfDay(zone);
        } catch (Exception ignore) {
            return null;
        }
    }
    private void showCalendarDialog(DateTimeFormatter fmt) {
        if (!isAdded()) return;
        @SuppressLint("InflateParams")
        View cal = LayoutInflater.from(getContext())
                .inflate(R.layout.fragment_stats_calendar, null);

        CalendarView calendarView = cal.findViewById(R.id.calendarView);

        // initialize to today
        calendarView.setDate(System.currentTimeMillis(), false, true);

        AlertDialog dialog = new AlertDialog.Builder(getContext())
                .setView(cal)
                .setNegativeButton("Cancel", null)
                .create();

        calendarView.setOnDateChangeListener((cv, year, month, dayOfMonth) -> {
            LocalDate picked = LocalDate.of(year, month + 1, dayOfMonth);
            String dateKey = picked.format(fmt);
            dailyapp(dateKey);
            dialog.dismiss();
        });
        dialog.show();
    }

    private void dailyapp(String dateKey) {
        if (!isAdded()) return;

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            return;
        }

        String uid = user.getUid();
        DatabaseReference ref = FirebaseDatabase.getInstance()
                .getReference("sunscreen_stats")
                .child(uid)
                .child(dateKey)
                .child("applicationCount");

        ref.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {

                Long countL = snapshot.getValue(Long.class);
                int count = (countL == null) ? 0 : countL.intValue();

                if (isAdded()) {
                    updateDailyApp(count, dateKey);
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
            }
        });
    }
    private void updateDailyApp(int count, String dateKey) {
        if (!isAdded()) return;

        View root = getView();
        if (root == null) return;

        BarChart dailyChart = root.findViewById(R.id.dayChart);
        if (dailyChart == null) {
            return;
        }

        ArrayList<BarEntry> entries = new ArrayList<>();
        entries.add(new BarEntry(0f, count));

        BarDataSet dataSet = new BarDataSet(entries, "Applications on " + dateKey);
        dataSet.setColors(ColorTemplate.COLORFUL_COLORS);
        dataSet.setValueTextSize(12f);
        dataSet.setValueTextColor(Color.BLACK);

        BarData data = new BarData(dataSet);
        data.setBarWidth(0.6f);

        dailyChart.setVisibility(View.VISIBLE);
        dailyChart.clear();
        dailyChart.setData(data);

        XAxis xAxis = dailyChart.getXAxis();
        xAxis.setValueFormatter(new IndexAxisValueFormatter(new String[]{dateKey}));
        xAxis.setGranularity(1f);
        xAxis.setLabelCount(1);
        xAxis.setPosition(XAxis.XAxisPosition.BOTTOM);
        xAxis.setDrawGridLines(false);


        xAxis.setAxisMinimum(-0.5f);
        xAxis.setAxisMaximum(0.5f);
        dailyChart.getAxisRight().setEnabled(false);
        dailyChart.getDescription().setEnabled(false);
        dailyChart.setFitBars(true);
        dailyChart.setNoDataText("-");
        dailyChart.animateY(800);
        dailyChart.setScaleEnabled(false);
        dailyChart.setPinchZoom(false);
        dailyChart.setDoubleTapToZoomEnabled(false);


        dailyChart.notifyDataSetChanged();
        dailyChart.invalidate();

    }

}