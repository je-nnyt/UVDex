package com.example.uvdex;

import android.graphics.Color;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebView;

import androidx.fragment.app.Fragment;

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
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Objects;

public class statisticsFragment extends Fragment {
    private WebView webView;

    public statisticsFragment() {
        // Required empty public constructor
    }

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

        String uid = user.getUid();
        DatabaseReference ref = FirebaseDatabase.getInstance()
                .getReference("sunscreen_stats")
                .child(uid); // each user has their node

        // ---- Sunscreen Application Tracker (from Firebase Realtime DB) ----
        String[] days = {"Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"};
        int[] counts = new int[7];

// Current week [Mon 00:00, next Mon 00:00)
        ZonedDateTime now = ZonedDateTime.now(ZoneId.systemDefault());
        ZonedDateTime weekStart = now.with(java.time.temporal.TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                .toLocalDate().atStartOfDay(ZoneId.systemDefault());
        ZonedDateTime weekEnd = weekStart.plusDays(7);


        ref.get().addOnSuccessListener(snapshot -> {
            Arrays.fill(counts, 0);

            for (DataSnapshot dateNode : snapshot.getChildren()) {
                // Try to read count
                Long countL = dateNode.child("applicationCount").getValue(Long.class);
                if (countL == null) continue;
                int c = Math.max(0, countL.intValue());

                // Figure out the timestamp of this record
                Long ts = dateNode.child("lastApplicationTime").getValue(Long.class);

                ZonedDateTime when;
                if (ts != null) {
                    when = Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault());
                } else {
                    // Fallback: parse the key as yyyy-MM-dd if that’s your structure
                    // e.g., sunscreen_stats/<uid>/2025-11-06
                    when = parseDateKeyAsZdt(dateNode.getKey(), ZoneId.systemDefault());
                    if (when == null) continue;
                }

                // Only count entries in the current week
                if (!when.isBefore(weekStart) && when.isBefore(weekEnd)) {
                    int idx = dayIndexMon0(when.getDayOfWeek()); // 0..6 (Mon..Sun)
                    counts[idx] += c;
                }
            }

            // Build chart entries AFTER data is ready
            ArrayList<BarEntry> entries = new ArrayList<>();
            for (int i = 0; i < 7; i++) {
                entries.add(new BarEntry(i, counts[i]));
            }

            BarDataSet dataSet = new BarDataSet(entries, "Application Tracker");
            dataSet.setColors(ColorTemplate.MATERIAL_COLORS);
            dataSet.setValueTextColor(Color.BLACK);
            dataSet.setValueTextSize(12f);

            BarData barData = new BarData(dataSet);
            barData.setBarWidth(0.7f);
            barChart.setData(barData);
            styleAxis(barChart, days);
            barChart.setFitBars(true);
            barChart.invalidate();
        }).addOnFailureListener(e -> {
            // Optional: show empty chart if read fails
            ArrayList<BarEntry> entries = new ArrayList<>();
            for (int i = 0; i < 7; i++) entries.add(new BarEntry(i, 0));
            BarDataSet dataSet = new BarDataSet(entries, "Application Tracker");
            BarData barData = new BarData(dataSet);
            barChart.setData(barData);
            styleAxis(barChart, days);
            barChart.invalidate();
        });
        // ---- UV Index demo (replace with real data later) ----
        float[] uv = {2f, 3.5f, 6f, 4f, 7f, 8.5f, 5f};
        ArrayList<BarEntry> uvEntries = new ArrayList<>();
        for (int i = 0; i < 7; i++) uvEntries.add(new BarEntry(i, uv[i]));

        BarDataSet uvSet = new BarDataSet(uvEntries, "UV Index");
        uvSet.setColors(ColorTemplate.COLORFUL_COLORS);
        uvSet.setValueTextSize(12f);
        BarData uvData = new BarData(uvSet);
        uvData.setBarWidth(0.7f);
        uvChart.setData(uvData);
        styleAxis(uvChart, days);
        uvChart.invalidate();
        return view;
    }

    // Method to style the charts
    void styleAxis(BarChart chart, String[] days) {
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
    }
    private int dayIndexMon0(DayOfWeek dow) {
        // Mon=1 .. Sun=7  ->  0..6
        return (dow.getValue() + 6) % 7;
    }

    private ZonedDateTime parseDateKeyAsZdt(String key, ZoneId zone) {
        // Accept yyyy-MM-dd (adjust if your key format differs)
        try {
            java.time.LocalDate d = java.time.LocalDate.parse(key, DateTimeFormatter.ISO_LOCAL_DATE);
            return d.atStartOfDay(zone);
        } catch (Exception ignore) {
            return null;
        }
    }
}