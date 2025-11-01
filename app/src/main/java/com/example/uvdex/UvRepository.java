package com.example.uvdex;

import androidx.annotation.NonNull;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.Query;
import com.google.firebase.database.ValueEventListener;

/**
 * Reads the latest UVI for the currently signed-in user.
 * Primary path:   readings/{uid}/samples/{autoId} -> { uvi: number, ts: number, device: string, ... }
 * Fallback path:  uv_index (legacy single global value)
 */
public class UvRepository {

    public interface UvCallback {
        void onValue(Double uvi);
        void onError(@NonNull DatabaseError e);
    }

    private ValueEventListener mainListener, fallbackListener;
    private Query mainQuery;
    private DatabaseReference fallbackRef;

    public void start(UvCallback cb) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            cb.onValue(null);
            return;
        }

        // Listen under /readings/{uid}/samples ordered by ts, newest only
        DatabaseReference userSamples =
                FirebaseDatabase.getInstance()
                        .getReference("readings")
                        .child(user.getUid())
                        .child("samples");

        mainQuery = userSamples.orderByChild("ts").limitToLast(1);

        mainListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snap) {
                if (!snap.hasChildren()) {
                    // No samples yet for this user → try legacy once
                    tryLegacy(cb);
                    return;
                }

                Double latest = null;
                for (DataSnapshot sample : snap.getChildren()) {
                    Object v = sample.child("uvi").getValue();
                    if (v instanceof Number) {
                        latest = ((Number) v).doubleValue();
                    } else if (sample.getValue() instanceof Number) {
                        // tolerate very old flat format: readings/{uid}/samples/{ts}: <number>
                        latest = ((Number) sample.getValue()).doubleValue();
                    }
                }

                if (latest != null) {
                    cb.onValue(latest);
                } else {
                    // structure present but missing uvi → fall back
                    tryLegacy(cb);
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                cb.onError(error);
            }
        };

        mainQuery.addValueEventListener(mainListener);
    }

    private void tryLegacy(UvCallback cb) {
        if (fallbackListener != null) return; // already attached

        fallbackRef = FirebaseDatabase.getInstance().getReference("uv_index");
        fallbackListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snap) {
                Double val = snap.getValue(Double.class);
                cb.onValue(val); // may be null if nothing there
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                cb.onError(error);
            }
        };
        fallbackRef.addValueEventListener(fallbackListener);
    }

    public void stop() {
        if (mainQuery != null && mainListener != null) {
            mainQuery.removeEventListener(mainListener);
            mainListener = null;
            mainQuery = null;
        }
        if (fallbackRef != null && fallbackListener != null) {
            fallbackRef.removeEventListener(fallbackListener);
            fallbackListener = null;
            fallbackRef = null;
        }
    }
}
