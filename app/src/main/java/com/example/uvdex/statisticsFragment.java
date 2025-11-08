package com.example.uvdex;

import android.graphics.Color;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebView;

import androidx.fragment.app.Fragment;

import com.github.mikephil.charting.charts.BarChart;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.data.BarData;
import com.github.mikephil.charting.data.BarDataSet;
import com.github.mikephil.charting.data.BarEntry;
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter;
import com.github.mikephil.charting.utils.ColorTemplate;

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

        int[] applications = loadWeeklyApplications(); // Mon..Sun

        // Sunscreen application Tracker
        ArrayList<BarEntry> entries = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            entries.add(new BarEntry(i, applications[i]));
        }

        BarDataSet dataSet = new BarDataSet(entries, "Application Tracker");

        // color of bar data set -> can be improved for cosmetic
        dataSet.setColors(ColorTemplate.MATERIAL_COLORS);
        dataSet.setValueTextColor(Color.BLACK);
        dataSet.setValueTextSize(14f);

        BarData barData = new BarData(dataSet);
        barData.setBarWidth(1f);
        barChart.setData(barData);

        final String[] days = {"Mon","Tue","Wed","Thu","Fri","Sat","Sun"};
        XAxis xAxis = barChart.getXAxis();
        xAxis.setValueFormatter(new IndexAxisValueFormatter(days));
        xAxis.setGranularity(1f);
        xAxis.setPosition(XAxis.XAxisPosition.BOTTOM);
        xAxis.setDrawGridLines(false);

        barChart.getAxisLeft().setAxisMinimum(0f);
        barChart.getAxisRight().setEnabled(false);
        barChart.getDescription().setEnabled(false);
        barChart.getLegend().setEnabled(true);
        barChart.setFitBars(true);
        barChart.animateY(1000);


        // UV indices Recording Tracker

        float[] uv = {2f, 3.5f, 6f, 4f, 7f, 8.5f, 5f}; // replace with real UV exposure metric
        ArrayList<BarEntry> uvEntries = new ArrayList<>();
        for (int i = 0; i < 7; i++) uvEntries.add(new BarEntry(i, uv[i]));

        BarDataSet uvSet = new BarDataSet(uvEntries, "UV Index");
        uvSet.setColors(ColorTemplate.COLORFUL_COLORS);
        uvSet.setValueTextSize(14f);

        BarData uvData = new BarData(uvSet);
        uvData.setBarWidth(0.7f);
        uvChart.setData(uvData);
        styleAxis(uvChart, days);

        return view;
    }
    // Chart graph details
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

    private int[] loadWeeklyApplications() {
        return new int[]{2, 1, 3, 0, 2, 4, 1};
    }
}


