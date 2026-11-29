package com.gymrats.ui.news;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.*;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;
import com.gymrats.R;
import com.gymrats.ui.worldcup.WorldCupRepository;

public class AnnouncementCreateFragment extends Fragment {
    private boolean operator;
    public AnnouncementCreateFragment() { super(R.layout.fragment_announcement_create); }
    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle saved) {
        operator = false;
        AnnouncementCreateViewModel model = new ViewModelProvider(this).get(AnnouncementCreateViewModel.class);
        EditText title = view.findViewById(R.id.newsTitle), body = view.findViewById(R.id.newsBody);
        Spinner category = view.findViewById(R.id.newsCategory);
        Button publish = view.findViewById(R.id.newsPublish);
        TextView status = view.findViewById(R.id.newsPublishStatus);
        category.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_dropdown_item, AnnouncementRepository.CATEGORIES));
        title.setText(model.state.<String>get("title")); body.setText(model.state.<String>get("body"));
        Integer previousCategory = model.state.get("category"); category.setSelection(previousCategory == null ? 0 : previousCategory);
        remember(title, model, "title"); remember(body, model, "body");
        category.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) { model.state.set("category", pos); }
            @Override public void onNothingSelected(AdapterView<?> p) {}
        });
        view.findViewById(R.id.newsCancel).setOnClickListener(v -> NavHostFragment.findNavController(this).popBackStack());
        WorldCupRepository.isOperator().addOnSuccessListener(allowed -> {
            if (getView() != view) return;
            operator = allowed; publish.setEnabled(allowed && !Boolean.TRUE.equals(model.busy.getValue()));
            if (!allowed) status.setText("운영자 권한을 확인할 수 없습니다. 운영자 계정과 연결 상태를 확인해주세요.");
            else if (!Boolean.TRUE.equals(model.busy.getValue())) status.setText("월드컵 우승 소식이나 업데이트 내용을 알려주세요.");
        });
        publish.setOnClickListener(v -> {
            if (!operator || Boolean.TRUE.equals(model.busy.getValue())) return;
            String headline = title.getText().toString().trim(), content = body.getText().toString().trim();
            if (headline.isEmpty()) { title.setError("제목을 입력해주세요."); title.requestFocus(); return; }
            if (content.isEmpty()) { body.setError("내용을 입력해주세요."); body.requestFocus(); return; }
            int type = category.getSelectedItemPosition();
            new AlertDialog.Builder(requireContext()).setTitle("공지를 등록할까요?")
                    .setMessage(headline + "\n\n등록 즉시 사용자에게 공개됩니다.")
                    .setPositiveButton("등록", (d, w) -> model.publish(headline, content, type))
                    .setNegativeButton("취소", null).show();
        });
        model.busy.observe(getViewLifecycleOwner(), busy -> {
            publish.setEnabled(operator && !busy); publish.setText(busy ? "등록 중…" : "공지 등록");
            title.setEnabled(!busy); body.setEnabled(!busy); category.setEnabled(!busy);
        });
        model.status.observe(getViewLifecycleOwner(), text -> { if (!text.isEmpty()) status.setText(text); });
        model.error.observe(getViewLifecycleOwner(), error -> {
            if (error == null) return; model.error.setValue(null);
            new AlertDialog.Builder(requireContext()).setTitle("공지 등록 실패").setMessage(error).setPositiveButton("확인", null).show();
        });
        model.completed.observe(getViewLifecycleOwner(), done -> {
            if (!Boolean.TRUE.equals(done)) return;
            model.completed.setValue(false);
            Toast.makeText(requireContext(), "공지가 등록되었습니다.", Toast.LENGTH_SHORT).show();
            NavHostFragment.findNavController(this).popBackStack();
        });
    }
    private void remember(EditText input, AnnouncementCreateViewModel model, String key) {
        input.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) { model.state.set(key, s.toString()); }
            public void afterTextChanged(Editable e) {}
        });
    }
}
