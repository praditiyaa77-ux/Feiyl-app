package com.feiyl.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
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
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.firestore.WriteBatch;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class MainActivity extends Activity {
    private final FirebaseAuth auth = FirebaseAuth.getInstance();
    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private ListenerRegistration chats;
    private String myName;
    private boolean visible;

    private final Runnable beat = new Runnable() {
        @Override
        public void run() {
            if (auth.getCurrentUser() != null && myName != null) Ui.heartbeat(auth.getCurrentUser().getUid());
            handler.postDelayed(this, 45000);
        }
    };

    @Override
    protected void onResume() {
        super.onResume();
        visible = true;
        route();
        handler.post(beat);
    }

    @Override
    protected void onPause() {
        super.onPause();
        visible = false;
        handler.removeCallbacks(beat);
        stop();
    }

    private void stop() {
        if (chats != null) chats.remove();
        chats = null;
    }

    private void route() {
        stop();
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) {
            showLogin();
            return;
        }
        db.collection("users").document(user.getUid()).get().addOnSuccessListener(doc -> {
            if (!visible) return;
            myName = doc.getString("username");
            if (myName == null) showUsername();
            else {
                Ui.heartbeat(user.getUid());
                showHome();
            }
        }).addOnFailureListener(e -> Ui.toast(this, "Gagal memuat: " + e.getMessage()));
    }

    private LinearLayout page(String title) {
        LinearLayout root = Ui.column(this);
        int p = Ui.dp(this, 20);
        root.setPadding(p, p, p, p);
        root.addView(Ui.text(this, title, 30, Color.BLACK));
        setContentView(root);
        return root;
    }

    private void showLogin() {
        LinearLayout root = page("Feiyl App!");
        EditText email = Ui.field(this, "Email", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        EditText pass = Ui.field(this, "Password (min. 6)", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        Button in = Ui.button(this, "Masuk");
        Button up = Ui.button(this, "Daftar akun baru");
        root.addView(email, Ui.wide(this, 24));
        root.addView(pass, Ui.wide(this, 10));
        root.addView(in, Ui.wide(this, 18));
        root.addView(up, Ui.wide(this, 8));
        in.setOnClickListener(v -> sign(email, pass, false));
        up.setOnClickListener(v -> sign(email, pass, true));
    }

    private void sign(EditText email, EditText pass, boolean create) {
        String e = email.getText().toString().trim(), p = pass.getText().toString();
        if (e.isEmpty() || p.length() < 6) {
            Ui.toast(this, "Isi email dan password minimal 6 karakter");
            return;
        }
        (create ? auth.createUserWithEmailAndPassword(e, p) : auth.signInWithEmailAndPassword(e, p))
                .addOnSuccessListener(r -> route())
                .addOnFailureListener(x -> Ui.toast(this, x.getMessage()));
    }

    private void showUsername() {
        LinearLayout root = page("Pilih username");
        EditText name = Ui.field(this, "huruf kecil, angka, _ (3-20)", InputType.TYPE_CLASS_TEXT);
        Button save = Ui.button(this, "Simpan");
        root.addView(name, Ui.wide(this, 24));
        root.addView(save, Ui.wide(this, 18));
        save.setOnClickListener(v -> {
            String n = name.getText().toString().trim().toLowerCase(java.util.Locale.US);
            if (!n.matches("[a-z0-9_]{3,20}")) {
                Ui.toast(this, "Format username salah");
                return;
            }
            String uid = auth.getCurrentUser().getUid();
            Map<String, Object> owner = new HashMap<>();
            owner.put("uid", uid);
            Map<String, Object> profile = new HashMap<>();
            profile.put("username", n);
            WriteBatch batch = db.batch();
            batch.set(db.collection("usernames").document(n), owner);
            batch.set(db.collection("users").document(uid), profile, SetOptions.merge());
            batch.commit().addOnSuccessListener(r -> route())
                    .addOnFailureListener(x -> Ui.toast(this, "Username sudah dipakai atau aturan Firestore belum dipasang"));
        });
    }

    private void showHome() {
        String uid = auth.getCurrentUser().getUid();
        LinearLayout root = page("Chats");
        TextView me = Ui.text(this, "@" + myName + "  •  ID: " + uid + "\n(ketuk untuk salin ID)", 12, Ui.MUTED);
        me.setOnClickListener(v -> {
            ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("ID", uid));
            Ui.toast(this, "ID disalin");
        });
        root.addView(me, Ui.wide(this, 4));
        Button add = Ui.button(this, "+ Chat baru");
        root.addView(add, Ui.wide(this, 12));
        LinearLayout list = Ui.column(this);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        TextView out = Ui.text(this, "Keluar akun", 14, Color.RED);
        out.setGravity(Gravity.CENTER);
        out.setOnClickListener(v -> {
            stop();
            auth.signOut();
            myName = null;
            showLogin();
        });
        root.addView(out, Ui.wide(this, 8));
        add.setOnClickListener(v -> newChat());

        chats = db.collection("chats").whereArrayContains("members", uid).addSnapshotListener((snap, error) -> {
            if (error != null) {
                Ui.toast(this, "Gagal memuat chat: " + error.getMessage());
                return;
            }
            if (snap == null) return;
            List<DocumentSnapshot> docs = new ArrayList<>(snap.getDocuments());
            docs.sort((a, b) -> Long.compare(time(b), time(a)));
            list.removeAllViews();
            for (DocumentSnapshot doc : docs) addRow(list, doc, uid);
        });
    }

    private static long time(DocumentSnapshot doc) {
        Timestamp t = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE);
        return t == null ? 0 : t.toDate().getTime();
    }

    @SuppressWarnings("unchecked")
    private void addRow(LinearLayout list, DocumentSnapshot doc, String uid) {
        List<String> members = (List<String>) doc.get("members");
        Map<String, Object> names = (Map<String, Object>) doc.get("names");
        if (members == null || names == null) return;
        String other = members.get(0).equals(uid) ? members.get(1) : members.get(0);
        String name = String.valueOf(names.get(other));
        String last = doc.getString("last");
        TextView row = Ui.text(this, "@" + name + "\n" + (last == null ? "Belum ada pesan" : last), 16, Color.BLACK);
        row.setMaxLines(2);
        row.setBackground(Ui.round(this, Ui.GRAY, 16));
        int p = Ui.dp(this, 14);
        row.setPadding(p, p, p, p);
        row.setOnClickListener(v -> open(doc.getId(), other, name));
        list.addView(row, Ui.wide(this, 10));
    }

    private void newChat() {
        EditText input = Ui.field(this, "username teman", InputType.TYPE_CLASS_TEXT);
        new AlertDialog.Builder(this).setTitle("Chat baru").setView(input).setPositiveButton("Cari", (d, w) -> {
            String n = input.getText().toString().trim().toLowerCase(java.util.Locale.US).replace("@", "");
            if (!n.matches("[a-z0-9_]{3,20}") || n.equals(myName)) {
                Ui.toast(this, "Username tidak valid");
                return;
            }
            db.collection("usernames").document(n).get().addOnSuccessListener(doc -> {
                String other = doc.getString("uid");
                if (other == null) {
                    Ui.toast(this, "Username tidak ditemukan");
                    return;
                }
                String uid = auth.getCurrentUser().getUid();
                boolean first = uid.compareTo(other) < 0;
                String a = first ? uid : other, b = first ? other : uid;
                Map<String, Object> names = new HashMap<>();
                names.put(uid, myName);
                names.put(other, n);
                Map<String, Object> chat = new HashMap<>();
                chat.put("members", java.util.Arrays.asList(a, b));
                chat.put("names", names);
                db.collection("chats").document(a + "_" + b).set(chat, SetOptions.merge())
                        .addOnSuccessListener(r -> open(a + "_" + b, other, n))
                        .addOnFailureListener(x -> Ui.toast(this, x.getMessage()));
            }).addOnFailureListener(x -> Ui.toast(this, x.getMessage()));
        }).setNegativeButton("Batal", null).show();
    }

    private void open(String chatId, String other, String name) {
        startActivity(new Intent(this, ChatActivity.class).putExtra("chat", chatId).putExtra("other", other).putExtra("name", name));
    }
}
