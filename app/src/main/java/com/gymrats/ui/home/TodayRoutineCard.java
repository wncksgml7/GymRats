package com.gymrats.ui.home;

import android.content.Context;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Transaction;
import com.gymrats.R;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.LongSupplier;

final class TodayRoutineCard {
    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private final FirebaseAuth auth = FirebaseAuth.getInstance();
    private final LinearLayout root;
    private final View empty;
    private final LinearLayout details;
    private final Context context;
    private final LongSupplier timer;
    private final Runnable midnight = this::bindDay;
    private final FirebaseAuth.AuthStateListener accountChanged = ignored -> bindDay();
    private ListenerRegistration listener;
    private DocumentReference day;
    private AlertDialog dialog;
    private boolean active;

    TodayRoutineCard(LinearLayout root, LongSupplier timer) {
        this.root = root;
        this.timer = timer;
        context = root.getContext();
        Button load = root.findViewById(R.id.btnLoadRoutine);
        empty = (View) load.getParent();
        details = panel();
        details.setBackgroundResource(R.drawable.bg_widget_card);
        root.addView(details);
        load.setOnClickListener(v -> chooseRoutine());
    }

    void resume() {
        active = true;
        auth.addAuthStateListener(accountChanged);
    }

    void pause() {
        active = false;
        auth.removeAuthStateListener(accountChanged);
        root.removeCallbacks(midnight);
        if (listener != null) listener.remove();
        listener = null;
    }

    void close() {
        pause();
        if (dialog != null) dialog.dismiss();
    }

    private static String today() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
    }

    private void bindDay() {
        if (!active) return;
        if (listener != null) listener.remove();
        if (dialog != null) dialog.dismiss();
        day = null;
        details.removeAllViews();
        empty.setVisibility(View.GONE);
        details.setVisibility(View.VISIBLE);
        if (auth.getUid() == null) {
            label(details, "로그인하면 오늘의 루틴을 불러올 수 있어요.");
            return;
        }
        day = db.collection("users").document(auth.getUid()).collection("dailyRoutines").document(today());
        DocumentReference target = day;
        label(details, "오늘의 루틴을 불러오는 중…");
        listener = target.addSnapshotListener((snapshot, error) -> {
            if (!current(target)) return;
            if (error != null) {
                empty.setVisibility(View.GONE);
                details.setVisibility(View.VISIBLE);
                details.removeAllViews();
                android.util.Log.w("TodayRoutine", "Failed to load daily routine", error);
                label(details, errorMessage(error));
                button(details, "다시 시도", this::bindDay);
                return;
            }
            if (snapshot != null) render(snapshot);
        });
        Calendar next = Calendar.getInstance();
        next.add(Calendar.DATE, 1);
        next.set(Calendar.HOUR_OF_DAY, 0);
        next.set(Calendar.MINUTE, 0);
        next.set(Calendar.SECOND, 0);
        next.set(Calendar.MILLISECOND, 0);
        root.removeCallbacks(midnight);
        root.postDelayed(midnight, Math.max(1L, next.getTimeInMillis() - System.currentTimeMillis()));
    }

    private boolean current(DocumentReference target) {
        return active && target != null && target.equals(day) && today().equals(target.getId())
                && target.getParent().getParent().getId().equals(auth.getUid());
    }

    private void chooseRoutine() {
        DocumentReference target = day;
        if (!current(target)) return;
        target.getParent().getParent().collection("routines").get().addOnSuccessListener(result -> {
            if (!current(target)) return;
            List<DocumentSnapshot> routines = result.getDocuments();
            List<String> titles = new ArrayList<>();
            for (DocumentSnapshot routine : routines) {
                titles.add(routine.getString("name") + " · 운동 " + exercises(routine).size() + "개");
            }
            AlertDialog.Builder builder = new AlertDialog.Builder(context).setTitle("내 루틴")
                    .setPositiveButton("새 루틴 만들기", (d, w) -> createRoutine(target))
                    .setNegativeButton("닫기", null);
            if (titles.isEmpty()) builder.setMessage("저장한 루틴이 없어요. 첫 루틴을 만들어 보세요.");
            else builder.setItems(titles.toArray(new String[0]), (d, i) -> select(target, routines.get(i)));
            show(builder);
        }).addOnFailureListener(e -> failed(target, e));
    }

    private void createRoutine(DocumentReference target) {
        LinearLayout form = panel();
        EditText name = new EditText(context);
        name.setSingleLine();
        name.setHint("루틴 이름");
        EditText items = new EditText(context);
        items.setHint("운동 이름을 한 줄에 하나씩 입력");
        items.setMinLines(3);
        form.addView(name);
        form.addView(items);
        AlertDialog editor = show(new AlertDialog.Builder(context).setTitle("새 루틴 만들기")
                .setView(form).setPositiveButton("저장하고 불러오기", null).setNegativeButton("취소", null));
        Button save = editor.getButton(AlertDialog.BUTTON_POSITIVE);
        save.setOnClickListener(v -> {
            String title = name.getText().toString().trim();
            List<Map<String, String>> rows = new ArrayList<>();
            for (String line : items.getText().toString().split("\n")) {
                if (!line.trim().isEmpty()) rows.add(Collections.singletonMap("name", line.trim()));
            }
            if (title.isEmpty()) { name.setError("루틴 이름을 입력하세요."); return; }
            if (rows.isEmpty()) { items.setError("운동을 하나 이상 입력하세요."); return; }
            if (!current(target)) return;
            save.setEnabled(false);
            DocumentReference template = target.getParent().getParent().collection("routines").document();
            Map<String, Object> data = new HashMap<>();
            data.put("name", title);
            data.put("exercises", rows);
            data.put("createdAt", FieldValue.serverTimestamp());
            db.runTransaction(tx -> {
                ensureEditable(tx.get(target));
                tx.set(template, data);
                tx.set(target, draft(template.getId(), title, rows));
                return null;
            }).addOnSuccessListener(ok -> editor.dismiss()).addOnFailureListener(e -> {
                save.setEnabled(true);
                failed(target, e);
            });
        });
    }

    private static List<Map<String, Object>> exercises(DocumentSnapshot snapshot) {
        List<Map<String, Object>> result = new ArrayList<>();
        Object value = snapshot.get("exercises");
        if (!(value instanceof List)) return result;
        for (Object row : (List<?>) value) {
            if (!(row instanceof Map)) continue;
            Map<?, ?> fields = (Map<?, ?>) row;
            if (!(fields.get("name") instanceof String)) continue;
            Map<String, Object> copy = new HashMap<>();
            for (Map.Entry<?, ?> field : fields.entrySet()) {
                if (field.getKey() instanceof String) copy.put((String) field.getKey(), field.getValue());
            }
            result.add(copy);
        }
        return result;
    }

    private static Map<String, Object> draft(String id, String name, List<?> rows) {
        Map<String, Object> data = new HashMap<>();
        data.put("routineId", id);
        data.put("name", name);
        data.put("exercises", rows);
        data.put("completed", false);
        data.put("checked", Collections.emptyMap());
        return data;
    }

    private static void ensureEditable(DocumentSnapshot snapshot) {
        if (Boolean.TRUE.equals(snapshot.getBoolean("completed")))
            throw new IllegalStateException("이미 등록한 기록이에요.");
    }

    private void select(DocumentReference target, DocumentSnapshot template) {
        List<Map<String, Object>> rows = exercises(template);
        if (!current(target)) return;
        if (rows.isEmpty()) { toast("운동이 없는 루틴이에요."); return; }
        db.runTransaction(tx -> {
            DocumentSnapshot existing = tx.get(target);
            ensureEditable(existing);
            if (!template.getId().equals(existing.getString("routineId")))
                tx.set(target, draft(template.getId(), template.getString("name"), rows));
            return null;
        }).addOnFailureListener(e -> failed(target, e));
    }

    private void render(DocumentSnapshot snapshot) {
        empty.setVisibility(snapshot.exists() ? View.GONE : View.VISIBLE);
        details.setVisibility(snapshot.exists() ? View.VISIBLE : View.GONE);
        details.removeAllViews();
        if (!snapshot.exists()) return;
        boolean done = Boolean.TRUE.equals(snapshot.getBoolean("completed"));
        List<Map<String, Object>> rows = exercises(snapshot);
        String id = snapshot.getString("routineId");
        label(details, snapshot.getString("name")).setTextSize(20);
        int count = 0;
        for (int i = 0; i < rows.size(); i++) {
            String field = "checked." + i;
            CheckBox box = new CheckBox(context);
            box.setText(String.valueOf(rows.get(i).get("name")));
            boolean checked = Boolean.TRUE.equals(snapshot.getBoolean(field));
            if (checked) count++;
            box.setChecked(checked);
            box.setEnabled(!done);
            details.addView(box);
            box.setOnClickListener(v -> {
                boolean desired = box.isChecked();
                box.setChecked(checked);
                mutate(snapshot.getReference(), id, (tx, fresh) -> tx.update(fresh.getReference(), field, desired));
            });
        }
        ProgressBar progress = new ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(rows.size());
        progress.setProgress(count);
        details.addView(progress);
        label(details, "진행 상태   " + count + " / " + rows.size());
        if (done) {
            Long duration = snapshot.getLong("workoutDurationMs");
            label(details, duration == null ? "운동 완료" : "운동 완료 · " + format(duration));
        } else {
            button(details, "운동 완료 등록", () -> confirm(snapshot.getReference(), id))
                    .setEnabled(!rows.isEmpty() && count == rows.size());
            button(details, "루틴 변경", this::chooseRoutine);
        }
    }

    private interface Change { void apply(Transaction tx, DocumentSnapshot fresh); }

    private void mutate(DocumentReference target, String routineId, Change change) {
        if (!current(target)) return;
        db.runTransaction(tx -> {
            DocumentSnapshot fresh = tx.get(target);
            ensureEditable(fresh);
            if (routineId == null || !routineId.equals(fresh.getString("routineId")))
                throw new IllegalStateException("오늘의 루틴이 변경됐어요.");
            change.apply(tx, fresh);
            return null;
        }).addOnFailureListener(e -> failed(target, e));
    }

    private void confirm(DocumentReference target, String id) {
        long duration = timer.getAsLong();
        CheckBox attach = new CheckBox(context);
        attach.setText(duration > 0 ? "운동 타이머 기록 추가 · " + format(duration) : "측정한 운동 시간이 없어요.");
        attach.setEnabled(duration > 0);
        show(new AlertDialog.Builder(context).setTitle("오늘 운동을 완료할까요?")
                .setView(attach).setNegativeButton("취소", null)
                .setPositiveButton("완료 등록", (d, w) -> {
                    boolean includeDuration = attach.isChecked();
                    mutate(target, id, (tx, fresh) -> {
                        int size = exercises(fresh).size();
                        if (size == 0) throw new IllegalStateException("운동을 먼저 추가하세요.");
                        for (int i = 0; i < size; i++)
                            if (!Boolean.TRUE.equals(fresh.getBoolean("checked." + i)))
                                throw new IllegalStateException("모든 운동을 체크하세요.");
                        Map<String, Object> fields = new HashMap<>();
                        fields.put("completed", true);
                        fields.put("completedAt", FieldValue.serverTimestamp());
                        if (includeDuration) fields.put("workoutDurationMs", duration);
                        tx.update(target, fields);
                    });
                }));
    }

    private static String format(long millis) {
        long sec = millis / 1000;
        return String.format(Locale.getDefault(), "%02d:%02d:%02d", sec / 3600, sec / 60 % 60, sec % 60);
    }

    private AlertDialog show(AlertDialog.Builder builder) {
        if (dialog != null) dialog.dismiss();
        dialog = builder.show();
        return dialog;
    }

    private LinearLayout panel() {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(16 * context.getResources().getDisplayMetrics().density);
        layout.setPadding(pad, pad, pad, pad);
        return layout;
    }

    private TextView label(LinearLayout parent, String text) {
        TextView view = new TextView(context);
        view.setText(text);
        parent.addView(view);
        return view;
    }

    private Button button(LinearLayout parent, String text, Runnable action) {
        Button view = new Button(context);
        view.setText(text);
        view.setOnClickListener(v -> action.run());
        parent.addView(view);
        return view;
    }

    private String errorMessage(Exception error) {
        if (error instanceof FirebaseFirestoreException) {
            FirebaseFirestoreException.Code code = ((FirebaseFirestoreException) error).getCode();
            switch (code) {
                case PERMISSION_DENIED:
                    return "루틴 접근 권한이 없어요. Firestore 규칙을 확인하세요. (PERMISSION_DENIED)";
                case UNAUTHENTICATED:
                    return "로그인 정보를 확인할 수 없어요. 다시 로그인해 주세요. (UNAUTHENTICATED)";
                case UNAVAILABLE:
                    return "서버에 연결할 수 없어요. 네트워크 연결 후 다시 시도하세요. (UNAVAILABLE)";
                default:
                    return "루틴 요청에 실패했어요. (" + code + ")";
            }
        }
        return "루틴 요청에 실패했어요. " + error.getLocalizedMessage();
    }

    private void failed(DocumentReference target, Exception error) {
        if (current(target)) toast(errorMessage(error));
    }

    private void toast(String text) { Toast.makeText(context, text, Toast.LENGTH_LONG).show(); }
}
