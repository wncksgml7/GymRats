package com.gymrats.ui.worldcup;

import android.app.DatePickerDialog;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Source;
import com.gymrats.R;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.Locale;

public class WorldCupCreateFragment extends Fragment {
    private WorldCupCreateViewModel model;
    public WorldCupCreateFragment() { super(R.layout.fragment_worldcup); }
    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        model = new ViewModelProvider(this).get(WorldCupCreateViewModel.class);
        LinearLayout root = view.findViewById(R.id.cupContent);
        backIcon(root);
        TextView status = label(root, "운영자 권한 확인 중…", 16);
        WorldCupRepository.isOperator().addOnSuccessListener(allowed -> {
            if (getView() != view) return;
            if (!allowed) {
                status.setText("운영자 권한이 없거나 권한을 확인할 수 없습니다.");
                return;
            }
            String id = getArguments() == null ? null : getArguments().getString("cupId");
            if (id != null && !model.initialized) {
                FirebaseFirestore.getInstance().collection(WorldCupRepository.COLLECTION).document(id)
                        .get(Source.SERVER).addOnSuccessListener(cup -> {
                            if (getView() != view) return;
                            if (!"recruiting".equals(cup.getString("status"))) { status.setText("모집 중인 월드컵만 확정할 수 있습니다."); return; }
                            model.editId = id; model.title = cup.getString("title");
                            Timestamp start = cup.getTimestamp("startAt"), end = cup.getTimestamp("endAt");
                            if (start != null) model.start = start.toDate();
                            if (end != null) model.end = end.toDate();
                            model.publish = true; model.initialized = true; build(root);
                        }).addOnFailureListener(error -> { if (getView() == view) status.setText("월드컵 조회 실패. 뒤로 갔다가 다시 시도해주세요."); });
            } else { model.initialized = true; build(root); }
        });
    }
    private void build(LinearLayout root) {
        root.removeAllViews();
        backIcon(root);
        label(root, model.editId == null ? "월드컵 만들기" : "모집 월드컵 대진 확정", 26);
        label(root, model.editId == null
                ? "모집을 먼저 열거나, 후보 8개 또는 16개를 선택해 공개하세요. 공개 후 후보와 대진은 변경할 수 없습니다."
                : "이 월드컵에 신청한 공개 게시글만 표시됩니다. 후보 8개 또는 16개를 선택해 대진을 확정하세요.", 14);
        EditText title = new EditText(requireContext()); title.setHint("월드컵 제목 (최대 80자)");
        title.setSingleLine(true); title.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(80)});
        title.setText(model.title); root.addView(title);
        title.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            public void onTextChanged(CharSequence s, int st, int before, int count) { model.title = s.toString(); }
            public void afterTextChanged(Editable e) {}
        });
        Button start = button(root, "", () -> pickDate(true));
        button(root, "시작 시간을 지금으로 설정", () -> { model.start = new Date(); model.notifyChanged(); });
        Button end = button(root, "", () -> pickDate(false));
        CheckBox publish = new CheckBox(requireContext()); publish.setText("후보를 확정하고 플레이 일정 공개");
        publish.setChecked(model.publish); root.addView(publish);
        publish.setOnCheckedChangeListener((v, checked) -> { model.publish = checked; model.notifyChanged(); });
        label(root, "해제하면 모집만 열립니다. 모집 마감은 플레이 시작 시각입니다. 날짜를 고른 뒤 시작·종료 시각을 분 단위로 설정하세요.", 13);
        TextView count = label(root, "", 17);
        LinearLayout candidates = new LinearLayout(requireContext()); candidates.setOrientation(LinearLayout.VERTICAL); root.addView(candidates);
        LinearLayout pages = new LinearLayout(requireContext());
        pages.setGravity(android.view.Gravity.CENTER);
        root.addView(pages, new LinearLayout.LayoutParams(-1, -2));
        Button previous = button(pages, "‹", () -> {
            if (model.page > 0) { model.page--; model.notifyChanged(); }
        });
        TextView pageNumber = new TextView(requireContext());
        pageNumber.setTextSize(16); pageNumber.setTextColor(0xFF4169E1);
        pageNumber.setGravity(android.view.Gravity.CENTER);
        pages.addView(pageNumber, new LinearLayout.LayoutParams(dp(48), dp(48)));
        Button next = button(pages, "›", () -> {
            if ((model.page + 1) * WorldCupCreateViewModel.PAGE_SIZE < model.posts.size()) {
                model.page++; model.notifyChanged();
            } else if (!model.exhausted) model.loadMore(true);
        });
        button(root, "선택한 후보 순서 섞기", () -> { Collections.shuffle(model.selected); model.notifyChanged(); });
        button(root, "대진 미리보기", () -> {
            StringBuilder text = new StringBuilder();
            for (int i = 0; i < model.selected.size(); i += 2) {
                text.append(i / 2 + 1).append("경기  ").append(postTitle(model.selected.get(i))).append("\n  VS  ")
                        .append(i + 1 < model.selected.size() ? postTitle(model.selected.get(i + 1)) : "후보 미선택").append("\n\n");
            }
            new AlertDialog.Builder(requireContext()).setTitle("첫 라운드 대진")
                    .setMessage(text.length() == 0 ? "후보를 먼저 선택해주세요." : text.toString()).setPositiveButton("확인", null).show();
        });
        TextView message = label(root, "", 14);
        Button save = button(root, "", () -> {
            if (model.busy) return;
            String invalid = WorldCupValidation.error(model.title, model.start.getTime(), model.end.getTime(),
                    System.currentTimeMillis(), model.publish, model.selected);
            if (invalid != null) {
                model.message = invalid; message.setText(invalid);
                new AlertDialog.Builder(requireContext()).setTitle("입력 내용을 확인해주세요")
                        .setMessage(invalid).setPositiveButton("확인", null).show(); return;
            }
            new AlertDialog.Builder(requireContext()).setTitle(model.publish ? "대진을 확정할까요?" : "모집을 시작할까요?")
                    .setMessage(model.title + "\n" + format(model.start) + " ~ " + format(model.end)
                            + (model.publish ? "\n후보 " + model.selected.size() + "개 · 공개 후 대진 변경 불가" : "\n후보 신청을 받은 뒤 운영자가 대진을 확정합니다."))
                    .setPositiveButton("저장", (d, w) -> model.save()).setNegativeButton("취소", null).show();
        });
        final int[] renderedPosts = {-1};
        final int[] renderedPage = {-1};
        model.changed.observe(getViewLifecycleOwner(), ignored -> {
            start.setText("플레이 시작: " + format(model.start)); end.setText("플레이 종료: " + format(model.end));
            count.setText((model.editId == null ? "공개 게시물" : "신청한 후보") + " · 선택 " + model.selected.size() + "개 / 8개 또는 16개");
            if (renderedPosts[0] != model.posts.size() || renderedPage[0] != model.page) {
            renderedPosts[0] = model.posts.size();
            renderedPage[0] = model.page;
            candidates.removeAllViews();
            int from = model.page * WorldCupCreateViewModel.PAGE_SIZE;
            int to = Math.min(from + WorldCupCreateViewModel.PAGE_SIZE, model.posts.size());
            for (int index = from; index < to; index++) {
                DocumentSnapshot post = model.posts.get(index);
                String name = post.getString("title"); if (name == null || name.trim().isEmpty()) continue;
                CheckBox check = new CheckBox(requireContext());
                check.setText(name + (model.editId != null && model.editId.equals(post.getString("worldCupApplicationId")) ? "  · 참가 신청" : ""));
                check.setChecked(model.selected.contains(post.getId())); candidates.addView(check);
                check.setOnCheckedChangeListener((v, checked) -> {
                    if (checked && model.selected.size() >= 16) {
                        check.setChecked(false); Toast.makeText(requireContext(), "최대 16개를 선택할 수 있습니다.", Toast.LENGTH_SHORT).show(); return;
                    }
                    if (checked) model.selected.add(post.getId()); else model.selected.remove(post.getId());
                    count.setText((model.editId == null ? "공개 게시물" : "신청한 후보") + " · 선택 " + model.selected.size() + "개 / 8개 또는 16개");
                });
            }
            }
            pageNumber.setText(String.valueOf(model.page + 1));
            previous.setEnabled(!model.busy && model.page > 0);
            next.setEnabled(!model.busy && !model.loadingPosts
                    && ((model.page + 1) * WorldCupCreateViewModel.PAGE_SIZE < model.posts.size()
                        || !model.exhausted));
            message.setText(model.message); save.setText(model.busy ? "저장 중…" : model.publish ? "대진 확정하고 공개" : "후보 모집 시작");
            save.setBackgroundTintList(android.content.res.ColorStateList.valueOf(model.publish ? 0xFF4169E1 : 0xFF9CA5B3));
            save.setTextColor(0xFFFFFFFF);
            setEnabled(root, !model.busy);
            previous.setEnabled(!model.busy && model.page > 0);
            next.setEnabled(!model.busy && !model.loadingPosts
                    && ((model.page + 1) * WorldCupCreateViewModel.PAGE_SIZE < model.posts.size()
                        || !model.exhausted));
        });
        model.saveError.observe(getViewLifecycleOwner(), error -> {
            if (error == null) return;
            model.saveError.setValue(null);
            new AlertDialog.Builder(requireContext()).setTitle("월드컵 저장 실패")
                    .setMessage(error).setPositiveButton("확인", null).show();
        });
        model.completed.observe(getViewLifecycleOwner(), done -> {
            if (Boolean.TRUE.equals(done)) {
                model.completed.setValue(false);
                Toast.makeText(requireContext(), "월드컵이 저장되었습니다.", Toast.LENGTH_SHORT).show();
                NavHostFragment.findNavController(this).popBackStack();
            }
        });
        if (model.posts.isEmpty()) model.loadMore();
    }
    private String postTitle(String id) {
        for (DocumentSnapshot post : model.posts) if (id.equals(post.getId())) return post.getString("title");
        return id;
    }
    private void pickDate(boolean start) {
        Calendar calendar = Calendar.getInstance(); calendar.setTime(start ? model.start : model.end);
        new DatePickerDialog(requireContext(), (v, y, m, d) -> {
            new android.app.TimePickerDialog(requireContext(), (time, hour, minute) -> {
                Calendar selected = Calendar.getInstance();
                selected.clear();
                selected.set(y, m, d, hour, minute);
                if (start) model.start = selected.getTime();
                else model.end = selected.getTime();
                model.notifyChanged();
            }, calendar.get(Calendar.HOUR_OF_DAY), calendar.get(Calendar.MINUTE), true).show();
        }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), calendar.get(Calendar.DAY_OF_MONTH)).show();
    }
    private String format(Date date) { return new SimpleDateFormat("yyyy.MM.dd HH:mm", Locale.KOREA).format(date); }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private void backIcon(LinearLayout root) {
        TextView back = new TextView(requireContext());
        back.setText("‹"); back.setTextSize(32); back.setTextColor(0xFF4169E1);
        back.setGravity(android.view.Gravity.CENTER);
        back.setContentDescription("뒤로가기");
        root.addView(back, new LinearLayout.LayoutParams(dp(48), dp(48)));
        back.setOnClickListener(v -> NavHostFragment.findNavController(this).popBackStack());
    }
    private TextView label(LinearLayout parent, String text, int size) {
        TextView view = new TextView(requireContext()); view.setText(text); view.setTextSize(size); view.setTextColor(0xFF202844);
        view.setPadding(0, 20, 0, 12); parent.addView(view); return view;
    }
    private Button button(LinearLayout parent, String text, Runnable action) {
        Button button = new Button(requireContext()); button.setText(text); parent.addView(button);
        button.setOnClickListener(v -> action.run()); return button;
    }
    private void setEnabled(View view, boolean enabled) {
        view.setEnabled(enabled);
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) setEnabled(group.getChildAt(i), enabled);
        }
    }
}
