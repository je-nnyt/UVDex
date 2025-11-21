package com.example.uvdex;


import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.fragment.app.Fragment;

import com.github.mikephil.charting.charts.BarChart;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.data.BarData;
import com.github.mikephil.charting.data.BarDataSet;
import com.github.mikephil.charting.data.BarEntry;
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Calendar;

public class HourApplications extends Fragment {

    public HourApplications(){
        // Empty Constructor
    }
    private static final String ARG_UID  = "uid";
    private static final String ARG_DATE = "dateKey";

    public static HourApplications newInstance(String uid, String dateKey) {
        HourApplications f = new HourApplications();
        Bundle b = new Bundle();
        b.putString(ARG_UID, uid);
        b.putString(ARG_DATE, dateKey);
        f.setArguments(b);
        return f;

    }
    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState){

        View view = inflater.inflate(R.layout.fragment_stats_hour, container, false);
        BarChart hourChart = view.findViewById(R.id.hourChart);

        Bundle args = getArguments();
        if (args == null) return view;

        String h_uid = args.getString(ARG_UID);
        String dateKey = args.getString(ARG_DATE);

        //HourlyApplications(h_uid, dateKey, hourChart);
        return view;
    }

    public HourApplications(String uid, String datekey, BarChart hchart){

        DatabaseReference ref = FirebaseDatabase.getInstance()
                .getReference("sunscreen_stats")
                .child(uid);// each user has their node

        ref.get().addOnSuccessListener(dataSnapshot -> {
            ArrayList<BarEntry> h_entries = new ArrayList<>();
            ArrayList<String> labels = new ArrayList<>();
            int i = 0;

            for (DataSnapshot app : dataSnapshot.getChildren()){
                Long ts = app.getValue(Long.class);
                if (ts == null) continue;

                ZonedDateTime time = ZonedDateTime.from(Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault()));
                int hour = time.getHour();
                int min = time.getMinute();

                labels.add(String.format("00:00", hour,min));
                h_entries.add(new BarEntry(i, 1f));
                i++;
            }
            if (h_entries.isEmpty()) {
                h_entries.add(new BarEntry(0, 0f));
                labels.add("No data");
            }
            BarDataSet set = new BarDataSet(h_entries,datekey);
            BarData data   = new BarData(set);
            hchart.setData(data);

            XAxis x = hchart.getXAxis();
            x.setValueFormatter(new IndexAxisValueFormatter(labels));
            x.setGranularity(1f);
            x.setPosition(XAxis.XAxisPosition.BOTTOM);
            hchart.getAxisRight().setEnabled(false);
            hchart.getDescription().setEnabled(false);

            hchart.invalidate();
        });
    }

}