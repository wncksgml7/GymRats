package com.gymrats.ui.community;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.res.ResourcesCompat;
import androidx.transition.TransitionManager;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.chip.Chip;
import com.gymrats.R;
import com.gymrats.databinding.DialogPostSearchBinding;

import java.util.ArrayList;
import java.util.Set;

public final class PostSearchSheet extends BottomSheetDialogFragment {
    public interface OnApply { void apply(PostSearchCriteria criteria); }
    private static final int BLUE = Color.rgb(65, 105, 225);
    private static final int DARK = Color.rgb(32, 36, 44);
    private static final int MUTED = Color.rgb(146, 152, 163);
    private DialogPostSearchBinding binding;
    private PostSearchCriteria draft;
    private OnApply listener;
    private final ArrayList<Row> rows = new ArrayList<>();

    static PostSearchSheet create(PostSearchCriteria applied, OnApply listener) {
        PostSearchSheet sheet = new PostSearchSheet();
        sheet.draft = applied.copy();
        sheet.listener = listener;
        return sheet;
    }

    @Nullable @Override public View onCreateView(@NonNull LayoutInflater inflater,
            @Nullable ViewGroup container, @Nullable Bundle state) {
        binding = DialogPostSearchBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        super.onViewCreated(view, state);
        if (draft == null) draft = new PostSearchCriteria();
        binding.searchTitle.setText(draft.title);
        binding.clearTitle.setVisibility(draft.title.isEmpty() ? View.GONE : View.VISIBLE);
        binding.searchTitle.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                draft.title = s.toString();
                binding.clearTitle.setVisibility(s.length() == 0 ? View.GONE : View.VISIBLE);
            }
            public void afterTextChanged(Editable s) { }
        });
        binding.clearTitle.setOnClickListener(v -> binding.searchTitle.setText(""));
        binding.closeSearch.setOnClickListener(v -> dismiss());
        binding.resetFilters.setOnClickListener(v -> {
            draft.bodies.clear(); draft.details.clear(); draft.equipment.clear();
            draft.reportedOnly = false; refresh();
        });
        PostReports.isOperator().addOnSuccessListener(operator -> {
            if (operator && binding != null) binding.adminReportFilter.setVisibility(View.VISIBLE);
        });
        binding.adminReportFilter.setOnClickListener(v -> {
            draft.reportedOnly = !draft.reportedOnly; refresh();
        });
        binding.applySearch.setOnClickListener(v -> submit());
        binding.searchTitle.setOnEditorActionListener((v, action, event) -> {
            if (action == EditorInfo.IME_ACTION_SEARCH) { submit(); return true; }
            return false;
        });
        addRow("운동 타겟 부위", "가슴, 등, 하체, 어깨 등", "◎", draft.bodies, 0);
        addRow("상세 부위", "광배근, 삼각근, 이두근 등", "▧", draft.details, 1);
        addRow("사용하는 기구", "덤벨, 바벨, 벤치 등", "♧", draft.equipment, 2);
        refresh();
    }

    @Override public void onStart() {
        super.onStart();
        if (!(getDialog() instanceof BottomSheetDialog)) return;
        BottomSheetDialog dialog = (BottomSheetDialog) getDialog();
        View sheet = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
        if (sheet == null) return;
        sheet.setBackgroundResource(android.R.color.transparent);
        int height = (int) (getResources().getDisplayMetrics().heightPixels * .88f);
        sheet.getLayoutParams().height = height;
        sheet.requestLayout();
        BottomSheetBehavior<View> behavior = BottomSheetBehavior.from(sheet);
        behavior.setPeekHeight(height);
        behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
        behavior.setSkipCollapsed(true);
        if (dialog.getWindow() != null) {
            dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams params = dialog.getWindow().getAttributes();
            params.dimAmount = .5f;
            dialog.getWindow().setAttributes(params);
            dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
    }

    private void submit() {
        if (listener != null) listener.apply(draft.copy());
        dismiss();
    }

    private void addRow(String title, String hint, String symbol, Set<String> selected, int type) {
        if (!rows.isEmpty()) {
            View line = new View(requireContext()); line.setBackgroundColor(0xffEAECF0);
            binding.filterRows.addView(line, new LinearLayout.LayoutParams(-1, dp(1)));
        }
        LinearLayout wrapper = vertical();
        LinearLayout head = new LinearLayout(requireContext());
        head.setGravity(Gravity.CENTER_VERTICAL); head.setPadding(dp(12), dp(8), dp(12), dp(8));
        head.setMinimumHeight(dp(68));
        TextView icon = label(symbol, 20, BLUE, true);
        icon.setGravity(Gravity.CENTER);
        icon.setBackground(shape(0xffEDF2FF, 0xffEDF2FF, 9));
        head.addView(icon, new LinearLayout.LayoutParams(dp(38), dp(38)));
        LinearLayout caption = vertical();
        LinearLayout titleLine = new LinearLayout(requireContext());
        TextView name = label(title, 14, DARK, true);
        TextView count = label("", 12, BLUE, true);
        LinearLayout.LayoutParams countParams = new LinearLayout.LayoutParams(-2, -2);
        countParams.leftMargin = dp(6);
        titleLine.addView(name); titleLine.addView(count, countParams);
        caption.addView(titleLine);
        TextView description = label(hint, 12, MUTED, false);
        description.setMaxLines(2); description.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams descParams = new LinearLayout.LayoutParams(-1, -2);
        descParams.topMargin = dp(4); caption.addView(description, descParams);
        LinearLayout.LayoutParams captionParams = new LinearLayout.LayoutParams(0, -2, 1);
        captionParams.leftMargin = dp(12); head.addView(caption, captionParams);
        TextView chevron = label("›", 24, MUTED, false);
        chevron.setGravity(Gravity.CENTER);
        head.addView(chevron, new LinearLayout.LayoutParams(dp(20), dp(32)));
        wrapper.addView(head);
        LinearLayout content = vertical(); content.setPadding(dp(12), dp(12), dp(12), dp(12));
        content.setBackgroundColor(0xffF8F9FC); content.setVisibility(View.GONE);
        wrapper.addView(content);
        binding.filterRows.addView(wrapper);
        Row row = new Row(type, hint, selected, description, count, chevron, content);
        rows.add(row);
        head.setOnClickListener(v -> {
            TransitionManager.beginDelayedTransition(binding.filterRows);
            boolean open = content.getVisibility() != View.VISIBLE;
            content.setVisibility(open ? View.VISIBLE : View.GONE);
            chevron.setText(open ? "⌄" : "›");
            chevron.setTextColor(open ? BLUE : MUTED);
        });
    }

    private void refresh() {
        if (binding == null) return;
        for (Row row : rows) {
            row.content.removeAllViews();
            if (row.type == 0) addGrid(row.content, ExerciseFilters.BODY_NAMES,
                    ExerciseFilters.BODY_IDS, 3, row.selected, true);
            else if (row.type == 2) addGrid(row.content, ExerciseFilters.EQUIPMENT_NAMES,
                    ExerciseFilters.EQUIPMENT_IDS, 3, row.selected, false);
            else for (int i = 0; i < ExerciseFilters.BODY_IDS.length; i++) {
                if (!draft.bodies.isEmpty() && !draft.bodies.contains(ExerciseFilters.BODY_IDS[i])) continue;
                TextView group = label(ExerciseFilters.BODY_NAMES[i], 12, MUTED, true);
                LinearLayout.LayoutParams groupParams = new LinearLayout.LayoutParams(-1, -2);
                groupParams.topMargin = dp(row.content.getChildCount() == 0 ? 0 : 16);
                groupParams.bottomMargin = dp(8);
                row.content.addView(group, groupParams);
                addGrid(row.content, ExerciseFilters.DETAIL_NAMES[i],
                        ExerciseFilters.DETAIL_IDS[i], 2, row.selected, false);
            }
            row.count.setText(row.selected.isEmpty() ? "" : row.selected.size() + "개");
            if (row.selected.isEmpty()) {
                row.description.setText(row.hint); row.description.setTextColor(MUTED);
            } else {
                ArrayList<String> names = new ArrayList<>();
                for (String id : row.selected) names.add(ExerciseFilters.label(id));
                row.description.setText(TextUtils.join(", ", names));
                row.description.setTextColor(BLUE);
            }
        }
        int count = draft.count();
        binding.adminReportFilter.setText(draft.reportedOnly
                ? "✓  신고된 게시글만 보기 · 최근 신고순" : "신고된 게시글만 보기");
        binding.totalCount.setText(count == 0 ? "" : count + "개");
        binding.applySearch.setText(count == 0 ? "⌕  검색하기" : "⌕  검색하기 (" + count + "개 필터)");
        binding.summaryArea.setVisibility(count == 0 ? View.GONE : View.VISIBLE);
        binding.summaryChips.removeAllViews();
        addChips(draft.bodies); addChips(draft.details); addChips(draft.equipment);
    }

    private void addChips(Set<String> selected) {
        for (String id : new ArrayList<>(selected)) {
            Chip chip = new Chip(requireContext());
            chip.setText(ExerciseFilters.label(id)); chip.setTextSize(12);
            chip.setTextColor(BLUE); chip.setChipBackgroundColor(ColorStateList.valueOf(0xffEDF2FF));
            chip.setChipCornerRadius(dp(6)); chip.setChipStrokeWidth(0);
            chip.setCloseIconVisible(true); chip.setCloseIconTint(ColorStateList.valueOf(BLUE));
            chip.setOnCloseIconClickListener(v -> remove(selected, id));
            binding.summaryChips.addView(chip);
        }
    }

    private void addGrid(LinearLayout parent, String[] names, String[] ids, int columns,
            Set<String> selected, boolean body) {
        for (int start = 0; start < names.length; start += columns) {
            LinearLayout line = new LinearLayout(requireContext());
            LinearLayout.LayoutParams lineParams = new LinearLayout.LayoutParams(-1, -2);
            if (start != 0) lineParams.topMargin = dp(8);
            parent.addView(line, lineParams);
            for (int c = 0; c < columns; c++) {
                int index = start + c;
                if (index < names.length) {
                    String id = ids[index];
                    boolean checked = selected.contains(id);
                    TextView cell = label((checked ? "✓  " : "") + names[index], 13,
                            checked ? BLUE : 0xff4B5360, checked);
                    cell.setGravity(Gravity.CENTER); cell.setMinHeight(dp(40));
                    cell.setPadding(dp(3), dp(7), dp(3), dp(7));
                    cell.setBackground(shape(checked ? 0xffEDF2FF : Color.WHITE,
                            checked ? BLUE : 0xffDDE1E8, 7));
                    cell.setOnClickListener(v -> {
                        if (!selected.add(id)) selected.remove(id);
                        if (body && !draft.bodies.isEmpty()) {
                            draft.details.removeIf(detail -> {
                                int group = ExerciseFilters.detailGroup(detail);
                                return group < 0 || !draft.bodies.contains(ExerciseFilters.BODY_IDS[group]);
                            });
                        }
                        refresh();
                    });
                    LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1);
                    if (c > 0) params.leftMargin = dp(8);
                    line.addView(cell, params);
                } else line.addView(new View(requireContext()),
                        new LinearLayout.LayoutParams(0, dp(40), 1));
            }
        }
    }

    private void remove(Set<String> selected, String id) {
        selected.remove(id);
        if (selected == draft.bodies && !draft.bodies.isEmpty())
            draft.details.removeIf(detail -> {
                int group = ExerciseFilters.detailGroup(detail);
                return group < 0 || !draft.bodies.contains(ExerciseFilters.BODY_IDS[group]);
            });
        refresh();
    }

    private LinearLayout vertical() {
        LinearLayout layout = new LinearLayout(requireContext());
        layout.setOrientation(LinearLayout.VERTICAL); return layout;
    }
    private TextView label(String text, int size, int color, boolean bold) {
        TextView view = new TextView(requireContext()); view.setText(text); view.setTextSize(size);
        view.setTextColor(color);
        view.setTypeface(ResourcesCompat.getFont(requireContext(),
                bold ? R.font.pretendard_semibold : R.font.pretendard_regular));
        return view;
    }
    private GradientDrawable shape(int fill, int stroke, int radius) {
        GradientDrawable drawable = new GradientDrawable(); drawable.setColor(fill);
        drawable.setCornerRadius(dp(radius)); drawable.setStroke(dp(1), stroke); return drawable;
    }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    @Override public void onDestroyView() { binding = null; rows.clear(); super.onDestroyView(); }

    private static final class Row {
        final int type; final String hint; final Set<String> selected;
        final TextView description, count, chevron; final LinearLayout content;
        Row(int type, String hint, Set<String> selected, TextView description,
                TextView count, TextView chevron, LinearLayout content) {
            this.type = type; this.hint = hint; this.selected = selected;
            this.description = description; this.count = count;
            this.chevron = chevron; this.content = content;
        }
    }
}
