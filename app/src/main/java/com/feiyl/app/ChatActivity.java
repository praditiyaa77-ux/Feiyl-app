package com.feiyl.app;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.firestore.WriteBatch;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class ChatActivity extends Activity {
    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<ListenerRegistration> listeners = new ArrayList<>();
    private final List<DocumentSnapshot> messages = new ArrayList<>();
    private DocumentReference chat;
    private String uid, other;
    private TextView status;
    private LinearLayout list;
    private ScrollView scroll;
    private Timestamp otherRead, otherSeen;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            Ui.heartbeat(uid);
            showStatus();
            handler.postDelayed(this, 45000);
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (FirebaseAuth.getInstance().getCurrentUser() == null) {
            finish();
            return;
        }
        uid = FirebaseAuth.getInstance().getCurrentUser().getUid();
        other = getIntent().getStringExtra("other");
        chat = db.collection("chats").document(getIntent().getStringExtra("chat"));

        LinearLayout root = Ui.column(this);
        int p = Ui.dp(this, 12);
        root.setPadding(p, p, p, p);
        root.addView(Ui.text(this, "@" + getIntent().getStringExtra("name"), 22, Color.BLACK));
        status = Ui.text(this, "", 12, Ui.MUTED);
        root.addView(status);
        list = Ui.column(this);
        scroll = new ScrollView(this);
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout bar = new LinearLayout(this);
        EditText input = Ui.field(this, "Pesan", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setMaxLines(4);
        Button send = Ui.button(this, "Kirim");
        bar.addView(input, new LinearLayout.LayoutParams(0, -2, 1));
        bar.addView(send);
        root.addView(bar);
        setContentView(root);

        send.setOnClickListener(v -> {
            String text = input.getText().toString().trim();
            if (text.isEmpty()) return;
            if (text.length() > 4000) {
                Ui.toast(this, "Pesan terlalu panjang");
                return;
            }
            Map<String, Object> message = new HashMap<>();
            message.put("from", uid);
            message.put("text", text);
            message.put("at", FieldValue.serverTimestamp());
            Map<String, Object> summary = new HashMap<>();
            summary.put("last", text.length() > 80 ? text.substring(0, 80) : text);
            summary.put("updatedAt", FieldValue.serverTimestamp());
            WriteBatch batch = db.batch();
            batch.set(chat.collection("messages").document(), message);
            batch.set(chat, summary, SetOptions.merge());
            batch.commit().addOnFailureListener(x -> Ui.toast(this, "Gagal kirim: " + x.getMessage()));
            input.setText("");
        });
    }

    @Override
    @SuppressWarnings("unchecked")
    protected void onResume() {
        super.onResume();
        if (chat == null) return;
        listeners.add(chat.collection("messages").orderBy("at", Query.Direction.DESCENDING).limit(100).addSnapshotListener((snap, e) -> {
            if (snap == null) return;
            messages.clear();
            messages.addAll(snap.getDocuments());
            Collections.reverse(messages);
            render();
            if (!messages.isEmpty() && other.equals(messages.get(messages.size() - 1).getString("from"))) {
                chat.set(Collections.singletonMap("read", Collections.singletonMap(uid, FieldValue.serverTimestamp())), SetOptions.merge());
            }
        }));
        listeners.add(chat.addSnapshotListener((doc, e) -> {
            if (doc == null) return;
            Map<String, Object> read = (Map<String, Object>) doc.get("read");
            otherRead = read == null ? null : (Timestamp) read.get(other);
            render();
        }));
        listeners.add(db.collection("users").document(other).addSnapshotListener((doc, e) -> {
            if (doc == null) return;
            otherSeen = doc.getTimestamp("lastSeen");
            showStatus();
        }));
        handler.post(tick);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(tick);
        for (ListenerRegistration l : listeners) l.remove();
        listeners.clear();
    }

    private void showStatus() {
        if (otherSeen == null) status.setText("ID: " + other);
        else {
            boolean online = System.currentTimeMillis() - otherSeen.toDate().getTime() < 90000;
            String seen = new SimpleDateFormat("dd/MM HH:mm", Locale.US).format(otherSeen.toDate());
            status.setText((online ? "online" : "terakhir dilihat " + seen) + "  •  ID: " + other);
        }
    }

    private void render() {
        list.removeAllViews();
        SimpleDateFormat clock = new SimpleDateFormat("HH:mm", Locale.US);
        for (DocumentSnapshot m : messages) {
            boolean mine = uid.equals(m.getString("from"));
            Timestamp at = m.getTimestamp("at", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE);
            String meta = at == null ? "" : clock.format(at.toDate());
            if (mine) {
                if (m.getMetadata().hasPendingWrites()) meta += "  …";
                else meta += otherRead != null && at != null && otherRead.compareTo(at) >= 0 ? "  ✓✓" : "  ✓";
            }
            TextView bubble = Ui.text(this, m.getString("text") + "\n" + meta, 16, mine ? Color.WHITE : Color.BLACK);
            bubble.setBackground(Ui.round(this, mine ? Ui.BLUE : Ui.GRAY, 20));
            bubble.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 14), Ui.dp(this, 8));
            bubble.setMaxWidth(Ui.dp(this, 280));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
            p.topMargin = Ui.dp(this, 6);
            p.gravity = mine ? Gravity.END : Gravity.START;
            list.addView(bubble, p);
        }
        scroll.post(() -> scroll.fullScroll(ScrollView.FOCUS_DOWN));
    }
}
