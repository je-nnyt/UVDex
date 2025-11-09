package com.example.uvdex;

import android.graphics.Color;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebView;

import androidx.fragment.app.Fragment;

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

        // ---- Sunscreen Application Tracker (from Firebase Realtime DB) ----
        String[] days = {"Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"};
        int[] counts = new int[7];

        DatabaseReference ref = FirebaseDatabase.getInstance()
                .getReference("sunscreen_stats"); // aggregates ALL UIDs

        ref.get().addOnSuccessListener(snapshot -> {
            for (DataSnapshot userNode : snapshot.getChildren()) {
                for (DataSnapshot dateNode : userNode.getChildren()) {
                    Long ts    = dateNode.child("lastApplicationTime").getValue(Long.class);
                    Long count = dateNode.child("applicationCount").getValue(Long.class);
                    if (ts == null || count == null) continue;

                    // During development, we found out that
//                    ZonedDateTime zdt = Instant.ofEpochMilli(ts)
//                            .atZone(ZoneId.systemDefault());
//                    int dayIndex = zdt.getDayOfWeek().getValue() - 1; // Mon=0..Sun=6

   //                 counts[dayIndex] += count.intValue();
                }
            }

            // Data stored in Firebase, what we doing is pulling from Firebase to display on charts
            ArrayList<BarEntry> entries = new ArrayList<>();
            for (int i = 0; i < 7; i++) {
                System.out.println(days[i] + ": " + counts[i]);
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
            barChart.invalidate();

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
        }).addOnFailureListener(Throwable::printStackTrace);

        return view;
    }

    // Method to style the charts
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
}


