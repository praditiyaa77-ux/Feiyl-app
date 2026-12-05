package com.feiyl.app;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;

import java.util.Collections;

final class Ui {
    static final int BLUE = Color.parseColor("#0A84FF");
    static final int GRAY = Color.parseColor("#F2F2F7");
    static final int MUTED = Color.parseColor("#8E8E93");

    static int dp(Activity a, int v) {
        return Math.round(v * a.getResources().getDisplayMetrics().density);
    }

    static GradientDrawable round(Activity a, int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(a, radius));
        return d;
    }

    static LinearLayout column(Activity a) {
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackgroundColor(Color.WHITE);
        return l;
    }

    static LinearLayout.LayoutParams wide(Activity a, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(a, top);
        return p;
    }

    static TextView text(Activity a, String value, int size, int color) {
        TextView t = new TextView(a);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }

    static EditText field(Activity a, String hint, int inputType) {
        EditText e = new EditText(a);
        e.setHint(hint);
        e.setInputType(inputType);
        e.setBackground(round(a, GRAY, 14));
        e.setPadding(dp(a, 16), dp(a, 12), dp(a, 16), dp(a, 12));
        return e;
    }

    static Button button(Activity a, String label) {
        Button b = new Button(a);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setBackground(round(a, BLUE, 14));
        return b;
    }

    static void toast(Activity a, String message) {
        Toast.makeText(a, message, Toast.LENGTH_LONG).show();
    }

    static void heartbeat(String uid) {
        FirebaseFirestore.getInstance().collection("users").document(uid)
                .set(Collections.singletonMap("lastSeen", FieldValue.serverTimestamp()), SetOptions.merge());
    }
}
