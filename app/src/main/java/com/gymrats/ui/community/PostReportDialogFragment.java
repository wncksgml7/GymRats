package com.gymrats.ui.community;

import android.app.Dialog;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;
import com.gymrats.R;

/** Report form UI. Submission is intentionally deferred until report storage is available. */
public final class PostReportDialogFragment extends DialogFragment {
    private static final String KEY_REASON = "reason";
    private static final String KEY_DETAIL = "detail";
    private RadioGroup reasons;
    private EditText detail;

    @NonNull @Override public Dialog onCreateDialog(@Nullable Bundle state) {
        View content = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_post_report, null);
        reasons = content.findViewById(R.id.reportReasons);
        detail = content.findViewById(R.id.editReportDetail);
        TextView submit = content.findViewById(R.id.btnSubmitReport);
        content.findViewById(R.id.btnCancelReport).setOnClickListener(v -> dismiss());
        if (state != null) {
            reasons.check(state.getInt(KEY_REASON, -1));
            detail.setText(state.getString(KEY_DETAIL, ""));
        }
        Runnable validate = () -> submit.setEnabled(reasons.getCheckedRadioButtonId() != -1
                && !detail.getText().toString().trim().isEmpty());
        reasons.setOnCheckedChangeListener((group, checkedId) -> validate.run());
        detail.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { validate.run(); }
            @Override public void afterTextChanged(Editable s) { }
        });
        validate.run();
        submit.setOnClickListener(v -> {
            if (!submit.isEnabled()) return;
            Toast.makeText(requireContext(), "신고 접수 기능은 아직 연결되지 않았습니다.", Toast.LENGTH_SHORT).show();
        });

        Dialog dialog = new Dialog(requireContext());
        dialog.setContentView(content);
        dialog.setTitle("게시글 신고");
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawableResource(android.R.color.transparent);
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        return dialog;
    }

    @Override public void onStart() {
        super.onStart();
        Window window = requireDialog().getWindow();
        if (window == null) return;
        int width = Math.min(getResources().getDisplayMetrics().widthPixels - PostDetailUi.dp(requireContext(), 32),
                PostDetailUi.dp(requireContext(), 420));
        window.setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT);
    }

    @Override public void onSaveInstanceState(@NonNull Bundle state) {
        if (reasons != null) state.putInt(KEY_REASON, reasons.getCheckedRadioButtonId());
        if (detail != null) state.putString(KEY_DETAIL, detail.getText().toString());
        super.onSaveInstanceState(state);
    }
}
