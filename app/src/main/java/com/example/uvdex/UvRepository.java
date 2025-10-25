package com.example.uvdex;

import androidx.annotation.NonNull;

import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

public class UvRepository {
//ch
    public interface UvCallback {
        void onValue(Double uvi);
        void onError(@NonNull DatabaseError e);
    }

    private DatabaseReference uvRef;
    private ValueEventListener listener;

    public void start(UvCallback cb) {
        uvRef = FirebaseDatabase.getInstance().getReference("uv_index");
        listener = new ValueEventListener() {
            @Override public void onDataChange(@NonNull DataSnapshot snap) {
                cb.onValue(snap.getValue(Double.class));
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {
                cb.onError(error);
            }
        };
        uvRef.addValueEventListener(listener);
    }

    public void stop() {
        if (uvRef != null && listener != null) {
            uvRef.removeEventListener(listener);
        }
    }
}
