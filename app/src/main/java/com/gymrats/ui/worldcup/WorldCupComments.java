package com.gymrats.ui.worldcup;

import android.graphics.Typeface;
import android.text.Editable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.View;
import android.widget.*;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;
import androidx.lifecycle.ViewModelProvider;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.*;
import com.gymrats.R;
import java.text.SimpleDateFormat;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

final class WorldCupComments implements DefaultLifecycleObserver {
    private final Fragment fragment;
    private final String cupId, winnerId;
    private final boolean supported;
    private final TextView heading, status, nickname;
    private final EditText input;
    private final Button send, more, retry;
    private final LinearLayout rows;
    private final WorldCupCommentViewModel model;
    private final Map<String, String> names = new HashMap<>();
    private ListenerRegistration listener;
    private int limit = 20, generation;
    private boolean alive;

    WorldCupComments(Fragment fragment, View view, String cupId, String winnerId, boolean supported) {
        this.fragment = fragment; this.cupId = cupId; this.winnerId = winnerId; this.supported = supported;
        heading = view.findViewById(R.id.textCupCommentHeading); status = view.findViewById(R.id.textCupCommentStatus);
        nickname = view.findViewById(R.id.textCupCommentNickname); input = view.findViewById(R.id.editCupComment);
        send = view.findViewById(R.id.btnSendCupComment); more = view.findViewById(R.id.btnMoreCupComments);
        retry = view.findViewById(R.id.btnRetryCupComments); rows = view.findViewById(R.id.cupCommentRows);
        model = new ViewModelProvider(fragment).get(WorldCupCommentViewModel.class);
        input.setText(model.state.<String>get("draft"));
        input.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) { model.state.set("draft", s.toString()); }
            public void afterTextChanged(Editable e) {}
        });
        send.setOnClickListener(v -> {
            String content = input.getText().toString().trim();
            if (content.isEmpty()) { input.setError("댓글을 입력해주세요."); input.requestFocus(); return; }
            model.send(cupId, winnerId, content);
        });
        more.setOnClickListener(v -> { limit += 20; listen(); }); retry.setOnClickListener(v -> listen());
        model.sending.observe(fragment.getViewLifecycleOwner(), sending -> {
            boolean allowed = supported && FirebaseAuth.getInstance().getCurrentUser() != null;
            send.setEnabled(allowed && !sending); input.setEnabled(allowed && !sending);
            send.setText(sending ? "등록 중…" : "댓글 등록");
        });
        model.sent.observe(fragment.getViewLifecycleOwner(), sent -> {
            if (!Boolean.TRUE.equals(sent)) return;
            model.sent.setValue(false); input.setText("");
            Toast.makeText(fragment.requireContext(), "댓글이 등록되었습니다.", Toast.LENGTH_SHORT).show();
        });
        model.error.observe(fragment.getViewLifecycleOwner(), error -> {
            if (error == null) return; model.error.setValue(null);
            new AlertDialog.Builder(fragment.requireContext()).setTitle("댓글 등록 실패")
                    .setMessage(error).setPositiveButton("확인", null).show();
        });
        fragment.getViewLifecycleOwner().getLifecycle().addObserver(this);
    }
    @Override public void onStart(@NonNull LifecycleOwner owner) {
        alive = true;
        String uid = FirebaseAuth.getInstance().getUid();
        nickname.setText(uid == null ? "로그인이 필요합니다" : "회원");
        if (uid != null) FirebaseFirestore.getInstance().collection("publicProfiles").document(uid).get()
                .addOnSuccessListener(profile -> { if (alive) nickname.setText(name(profile)); });
        if (supported) listen();
        else status.setText("예시 월드컵은 댓글을 지원하지 않습니다.");
    }
    @Override public void onStop(@NonNull LifecycleOwner owner) {
        alive = false; generation++;
        if (listener != null) { listener.remove(); listener = null; }
    }
    private void listen() {
        if (!alive || !supported) return;
        if (listener != null) listener.remove();
        final int request = ++generation;
        status.setText("댓글을 불러오는 중…"); retry.setVisibility(View.GONE); more.setVisibility(View.GONE);
        listener = WorldCupCommentRepository.comments(cupId).orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(limit + 1L).addSnapshotListener((snapshot, error) -> {
                    if (!alive || request != generation) return;
                    if (error != null) {
                        status.setText(WorldCupCommentRepository.error(error)); retry.setVisibility(View.VISIBLE); return;
                    }
                    rows.removeAllViews();
                    if (snapshot == null) return;
                    status.setText(snapshot.isEmpty() ? "첫 의견을 남겨주세요." : "");
                    int count = Math.min(limit, snapshot.size());
                    for (int i = 0; i < count; i++) row(snapshot.getDocuments().get(i), request);
                    more.setVisibility(snapshot.size() > limit ? View.VISIBLE : View.GONE);
                    WorldCupCommentRepository.comments(cupId).count().get(AggregateSource.SERVER)
                            .addOnSuccessListener(total -> { if (alive && request == generation) heading.setText("사용자 의견 (" + total.getCount() + ")"); });
                });
    }
    private void row(DocumentSnapshot comment, int request) {
        LinearLayout card = new LinearLayout(fragment.requireContext()); card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(0, dp(14), 0, dp(14)); rows.addView(card);
        String uid = comment.getString("authorId"), winner = comment.getString("winnerTitle");
        TextView author = text(card, "", 14);
        showAuthor(author, names.getOrDefault(uid, "회원"), winner);
        if (uid != null && !names.containsKey(uid)) FirebaseFirestore.getInstance().collection("publicProfiles").document(uid).get()
                .addOnSuccessListener(profile -> {
                    if (!alive || request != generation) return;
                    String name = name(profile); names.put(uid, name); showAuthor(author, name, winner);
                });
        TextView date = text(card, comment.getTimestamp("createdAt") == null ? "등록 중…" :
                new SimpleDateFormat("yyyy.MM.dd HH:mm", Locale.KOREA).format(comment.getTimestamp("createdAt").toDate()), 12);
        date.setTextColor(0xFF8991A1);
        TextView content = text(card, comment.getString("content"), 15); content.setTextIsSelectable(true);
        content.setLineSpacing(0, 1.3f);
        if (uid != null && uid.equals(FirebaseAuth.getInstance().getUid())) {
            Button manage = new Button(fragment.requireContext()); manage.setText("수정 · 삭제");
            card.addView(manage, new LinearLayout.LayoutParams(-2, dp(40)));
            manage.setOnClickListener(v -> {
                androidx.appcompat.widget.PopupMenu menu = new androidx.appcompat.widget.PopupMenu(
                        new androidx.appcompat.view.ContextThemeWrapper(fragment.requireContext(), R.style.GymRatsPostPopupTheme), manage);
                menu.getMenu().add("수정").setOnMenuItemClickListener(item -> {
                    EditText editor = new EditText(fragment.requireContext());
                    LinearLayout fields = new LinearLayout(fragment.requireContext());
                    fields.setOrientation(LinearLayout.VERTICAL);
                    fields.setPadding(dp(20), 0, dp(20), 0);
                    com.gymrats.ui.common.EditFieldLabel.add(fields, "내용");
                    fields.addView(editor);
                    editor.setText(comment.getString("content"));
                    editor.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(1000)});
                    AlertDialog dialog = new AlertDialog.Builder(fragment.requireContext()).setTitle("댓글 수정")
                            .setView(fields).setNegativeButton("취소", null).setPositiveButton("저장", null).create();
                    dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(save ->
                            WorldCupCommentRepository.edit(comment.getReference(), editor.getText().toString())
                                    .addOnCompleteListener(result -> {
                                        if (!alive) return;
                                        if (result.isSuccessful()) dialog.dismiss(); else showError(result.getException());
                                    })));
                    dialog.show(); return true;
                });
                menu.getMenu().add("삭제").setOnMenuItemClickListener(item -> {
                    new AlertDialog.Builder(fragment.requireContext()).setMessage("댓글을 삭제할까요?")
                            .setNegativeButton("취소", null).setPositiveButton("삭제", (dialog, which) ->
                                    WorldCupCommentRepository.delete(comment.getReference()).addOnCompleteListener(result -> {
                                        if (alive && !result.isSuccessful()) showError(result.getException());
                                    })).show(); return true;
                });
                menu.show();
            });
        }
        View divider = new View(fragment.requireContext()); divider.setBackgroundColor(0xFFE6E8EF);
        rows.addView(divider, new LinearLayout.LayoutParams(-1, dp(1)));
    }
    private void showError(Exception error) {
        new AlertDialog.Builder(fragment.requireContext()).setMessage(WorldCupCommentRepository.error(error))
                .setPositiveButton("확인", null).show();
    }
    private void showAuthor(TextView view, String name, String winner) {
        String badge = "  ·  (" + (winner == null ? "우승 후보" : winner) + ")";
        SpannableString label = new SpannableString(name + badge);
        label.setSpan(new StyleSpan(Typeface.BOLD), 0, name.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        label.setSpan(new ForegroundColorSpan(0xFF6658AA), name.length(), label.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        view.setText(label);
    }
    private String name(DocumentSnapshot profile) {
        String name = profile.getString("nickname"); return name == null || name.trim().isEmpty() ? "회원" : name;
    }
    private TextView text(LinearLayout parent, String value, int size) {
        TextView view = new TextView(fragment.requireContext()); view.setText(value); view.setTextSize(size);
        view.setTextColor(0xFF343A48); view.setPadding(0, dp(3), 0, dp(3)); parent.addView(view); return view;
    }
    private int dp(int value) { return Math.round(value * rows.getResources().getDisplayMetrics().density); }
}
