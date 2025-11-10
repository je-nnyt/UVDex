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

        // ---- Sunscreen Application Tracker ----
        String uid = user.getUid();
        DatabaseReference ref = FirebaseDatabase.getInstance()
                .getReference("sunscreen_stats")
                .child(uid); // each user has their node

        ZonedDateTime now = ZonedDateTime.now(ZoneId.systemDefault());
        ZonedDateTime weekStart = now.with(java.time.temporal.TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                .toLocalDate().atStartOfDay(ZoneId.systemDefault());
        ZonedDateTime weekEnd = weekStart.plusDays(7);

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
            barChart.setData(barData);
            styleAxis(barChart, days);
            barChart.invalidate();
        });

        // UV chart
        FirebaseUser uvuser = FirebaseAuth.getInstance().getCurrentUser();
        if (uvuser != null) {
            DatabaseReference uvRef = FirebaseDatabase.getInstance()
                    .getReference("uv_stats").child(uvuser.getUid());

            ArrayList<String> weekKeys = new ArrayList<>(7);
            for (int i = 0; i < 7; i++) {
                weekKeys.add(weekStart.plusDays(i).toLocalDate().toString()); // yyyy-MM-dd
            }

            uvRef.get().addOnSuccessListener(snap -> {
                Arrays.fill(uvCounts, 0f);
                for (int i = 0; i < 7; i++) {
                    String key = weekKeys.get(i);
                    Double v = snap.child(key).child("uv_index").getValue(Double.class);
                    uvCounts[i] = (v == null) ? 0f : v.floatValue();
                }

                ArrayList<BarEntry> uvEntries = new ArrayList<>();
                for (int i = 0; i < 7; i++) uvEntries.add(new BarEntry(i, uvCounts[i]));

                BarDataSet uvSet = new BarDataSet(uvEntries, "UV Index");
                uvSet.setColors(ColorTemplate.COLORFUL_COLORS);
                uvSet.setValueTextSize(12f);
                BarData uvData = new BarData(uvSet);
                uvData.setBarWidth(0.7f);
                uvChart.setData(uvData);
                styleAxis(uvChart, days);
                uvChart.invalidate();
            }).addOnFailureListener(e -> {
                ArrayList<BarEntry> uvEntries = new ArrayList<>();
                for (int i = 0; i < 7; i++) uvEntries.add(new BarEntry(i, 0f));
                BarDataSet uvSet = new BarDataSet(uvEntries, "UV indices");
                BarData uvData = new BarData(uvSet);
                uvData.setBarWidth(0.7f);

                uvChart.setData(uvData);
                styleAxis(uvChart, days);
                uvChart.setFitBars(true);
                uvChart.invalidate();
            });
        }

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
}