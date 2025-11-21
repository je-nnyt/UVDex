package com.example.uvdex;

import android.graphics.Color;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebView;

import androidx.fragment.app.Fragment;

import com.github.mikephil.charting.data.Entry;
import com.github.mikephil.charting.highlight.Highlight;
import com.github.mikephil.charting.listener.OnChartValueSelectedListener;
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

        // ---- Sunscreen Application Tracker (unchanged) ----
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

        // Sunscreen chart: same as before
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

            barChart.setOnChartValueSelectedListener(new OnChartValueSelectedListener() {
                @Override
                public void onValueSelected(Entry e, Highlight h) {

                    if (!isAdded()) return;

                    float xf = e.getX();
                    if (Float.isNaN(xf)) return;

                    int idx = Math.round(xf);
                    if (idx < 0 || idx >= dateKeys.length) return;

                    String selDate = dateKeys[idx];

                    HourApplications frag_hrs = HourApplications.newInstance(uid, selDate);

                    requireActivity().getSupportFragmentManager()
                            .beginTransaction()
                            .replace(R.id.stats_fragment_container, frag_hrs)
                            .addToBackStack(null)
                            .commit();
                }
                @Override
                public void onNothingSelected() { }
        });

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
        });

        // -------------------------
        // UV chart: client-side aggregation from /readings/<uid>/samples
        // -------------------------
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
    // ----------------- For Display per hour -----------------------//
    // the way it works, if you click on any day, user gets displayed hour-by-hour
    public void HourDisplay(String dateKey, BarChart hbarChart, String h_uid){
        DatabaseReference dailyRef = FirebaseDatabase.getInstance()
                .getReference("sunscreen_logs")
                .child(h_uid)
                .child(dateKey)
                .child("applications");

        dailyRef.get().addOnSuccessListener(snapshot -> {

            ArrayList<BarEntry> entries = new ArrayList<>();
            ArrayList<String> hourLabels = new ArrayList<>();

            int i = 0;


        });
    }
}