package com.gymrats.ui.community;

import android.os.Bundle;
import android.content.Intent;
import android.net.Uri;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.SeekBar;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.lifecycle.ViewModelProvider;
import com.bumptech.glide.Glide;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Spinner;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;
import android.widget.EditText;
import android.widget.Toast;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FieldValue;

import java.util.HashMap;
import java.util.Map;

import com.gymrats.R;

import java.util.ArrayList;

public class PostCreateFragment extends Fragment {
    private final ArrayList<String> recruitingCupIds = new ArrayList<>();
    private String selectedCupId;
    private boolean checkingApplication;
    private PostUploadViewModel uploadModel;
    private final ActivityResultLauncher<String[]> videoPicker = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri == null) return;
                try {
                    requireContext().getContentResolver().takePersistableUriPermission(
                            uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                } catch (SecurityException ignored) {
                    // 일부 파일 제공자는 현재 세션에서만 읽기 권한을 허용합니다.
                }
                uploadModel.selectVideo(uri);
            });

    // 표시 이름과 DB에 저장할 ID는 같은 순서로 관리
    private static final String[] BODY_NAMES = ExerciseFilters.BODY_NAMES;
    private static final String[] BODY_IDS = ExerciseFilters.BODY_IDS;
    private static final String[] EQUIPMENT_NAMES = ExerciseFilters.EQUIPMENT_NAMES;
    private static final String[] EQUIPMENT_IDS = ExerciseFilters.EQUIPMENT_IDS;

    // 선택한 항목의 상태
    private final boolean[] equipmentSelected =
            new boolean[EQUIPMENT_NAMES.length];

    private final boolean[] bodySelected = new boolean[BODY_NAMES.length];
    private final java.util.Set<String> detailSelected = new java.util.LinkedHashSet<>();
    private PostCreateChoice bodyChoice, equipmentChoice;

    private void setupDetailChoices(View root) {
        View section = root.findViewById(R.id.createDetailSection);
        android.widget.LinearLayout container = root.findViewById(R.id.createDetailChoices);
        container.removeAllViews();
        boolean hasBody = false;
        for (int group = 0; group < ExerciseFilters.BODY_NAMES.length; group++) {
            if (!bodySelected[group]) {
                for (String id : ExerciseFilters.DETAIL_IDS[group]) detailSelected.remove(id);
                continue;
            }
            hasBody = true;
            TextView heading = new TextView(requireContext());
            heading.setText(ExerciseFilters.BODY_NAMES[group]);
            heading.setTextColor(0xff9298A3);
            heading.setTextSize(12);
            heading.setTypeface(androidx.core.content.res.ResourcesCompat.getFont(
                    requireContext(), R.font.pretendard_semibold));
            android.widget.LinearLayout.LayoutParams headingParams = new android.widget.LinearLayout.LayoutParams(-1, -2);
            headingParams.topMargin = (int) (12 * getResources().getDisplayMetrics().density);
            container.addView(heading, headingParams);
            for (int index = 0; index < ExerciseFilters.DETAIL_IDS[group].length; index++) {
                String id = ExerciseFilters.DETAIL_IDS[group][index];
                android.widget.CheckBox choice = new android.widget.CheckBox(requireContext());
                choice.setText(ExerciseFilters.DETAIL_NAMES[group][index]);
                choice.setTextColor(0xff4B5360);
                choice.setButtonTintList(android.content.res.ColorStateList.valueOf(0xff4169E1));
                choice.setChecked(detailSelected.contains(id));
                choice.setOnCheckedChangeListener((button, checked) -> {
                    if (checked) detailSelected.add(id); else detailSelected.remove(id);
                });
                container.addView(choice);
            }
        }
        section.setVisibility(hasBody ? View.VISIBLE : View.GONE);
    }

    public PostCreateFragment() {
        super(R.layout.fragment_post_create);
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        uploadModel = new ViewModelProvider(this).get(PostUploadViewModel.class);
        if (savedInstanceState != null && uploadModel.videoUri == null && !uploadModel.busy) {
            String savedUri = savedInstanceState.getString("videoUri");
            if (savedUri != null) uploadModel.selectVideo(Uri.parse(savedUri),
                    savedInstanceState.getLong("thumbnailTimeMs", 0));
        }

        // 화면 회전 등으로 Fragment가 다시 만들어지면 선택값 복원
        if (savedInstanceState != null) {
            restoreSelection(savedInstanceState, "body", bodySelected);
            restoreSelection(savedInstanceState, "equipment", equipmentSelected);
            ArrayList<String> details = savedInstanceState.getStringArrayList("detailBodyPartIds");
            if (details != null) detailSelected.addAll(details);
        }
    }

    @Override
    public void onViewCreated(
            @NonNull View view,
            @Nullable Bundle savedInstanceState
    ) {
        super.onViewCreated(view, savedInstanceState);
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(view, (v, insets) -> {
            androidx.core.graphics.Insets bars = insets.getInsets(
                    androidx.core.view.WindowInsetsCompat.Type.systemBars()
                    | androidx.core.view.WindowInsetsCompat.Type.ime());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        androidx.core.view.ViewCompat.requestApplyInsets(view);
        EditText description = view.findViewById(R.id.editPostDescription);
        EditText precaution = view.findViewById(R.id.editPostPrecaution);
        precaution.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            public void onTextChanged(CharSequence s, int start, int before, int count) { updateSubmit(view); }
            public void afterTextChanged(android.text.Editable s) { }
        });
        TextView counter = view.findViewById(R.id.textDescriptionCount);
        description.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                counter.setText(s.length() + " / 3000");
                updateSubmit(view);
            }
            public void afterTextChanged(android.text.Editable s) { }
        });
        selectedCupId = savedInstanceState != null ? savedInstanceState.getString("selectedCupId")
                : getArguments() == null ? null : getArguments().getString("worldCupId");
        loadRecruitingCups(view, savedInstanceState);
        view.findViewById(R.id.btnSelectVideo).setOnClickListener(v -> videoPicker.launch(new String[]{"video/*"}));
        view.findViewById(R.id.btnRemoveVideo).setOnClickListener(v -> {
            uploadModel.clearVideo();
        });
        view.findViewById(R.id.thumbnailPicker).setOnClickListener(v -> {
            if (uploadModel.videoUri == null) return;
            View timelineView = view.findViewById(R.id.thumbnailTimeline);
            timelineView.setVisibility(timelineView.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
        });
        view.findViewById(R.id.btnMoreOptions).setOnClickListener(v -> {
            View options = view.findViewById(R.id.moreOptions);
            options.setVisibility(options.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
        });
        bodyChoice = new PostCreateChoice(view,R.id.containerBodyChoice,R.id.headerBodyChoice,
                R.id.listBodyChoice,R.id.imageBodyChevron,R.id.textBodyChoice,R.id.textBodyCount,
                "타겟 부위 선택하기",BODY_NAMES,bodySelected,()->{
                    setupDetailChoices(view);
                    updateSubmit(view);
                });
        equipmentChoice = new PostCreateChoice(view,R.id.containerEquipmentChoice,R.id.headerEquipmentChoice,
                R.id.listEquipmentChoice,R.id.imageEquipmentChevron,R.id.textEquipmentChoice,R.id.textEquipmentCount,
                "필요 기구 선택하기",EQUIPMENT_NAMES,equipmentSelected,()->updateSubmit(view));
        bodyChoice.other(equipmentChoice);equipmentChoice.other(bodyChoice);
        setupDetailChoices(view);
        EditText title = view.findViewById(R.id.editPostTitle);
        title.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s,int start,int count,int after) { }
            public void onTextChanged(CharSequence s,int start,int before,int count) { updateSubmit(view); }
            public void afterTextChanged(android.text.Editable s) { }
        });
        SeekBar timeline = view.findViewById(R.id.seekThumbnailTime);
        timeline.setMax(ThumbnailTimeline.MAX_PROGRESS);
        timeline.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) uploadModel.selectThumbnail(
                        ThumbnailTimeline.timeAt(progress, uploadModel.durationMs));
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
                seekBar.getParent().requestDisallowInterceptTouchEvent(true);
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                seekBar.getParent().requestDisallowInterceptTouchEvent(false);
            }
        });
        uploadModel.status.observe(getViewLifecycleOwner(), status -> {
            ((TextView) view.findViewById(R.id.textVideoStatus)).setText(status);
            boolean selected = uploadModel.videoUri != null;
            view.findViewById(R.id.btnSelectVideo).setVisibility(selected ? View.GONE : View.VISIBLE);
            view.findViewById(R.id.videoSelectedArea).setVisibility(selected ? View.VISIBLE : View.GONE);
            view.findViewById(R.id.videoFileRow).setVisibility(selected ? View.VISIBLE : View.GONE);
            ((TextView)view.findViewById(R.id.textVideoCount)).setText(selected ? "1 / 1" : "0 / 1");
            view.findViewById(R.id.thumbnailPicker).setEnabled(selected);
            view.findViewById(R.id.thumbnailPicker).setBackgroundResource(selected ? R.drawable.create_thumb_enabled : R.drawable.create_thumb_disabled);
            ((TextView)view.findViewById(R.id.textThumbnailAction)).setText(selected ? "썸네일 변경하기" : "썸네일 선택하기");
            ((TextView)view.findViewById(R.id.textThumbnailAction)).setTextColor(requireContext().getColor(selected ? R.color.detail_primary : R.color.detail_secondary));
            ((TextView)view.findViewById(R.id.textThumbnailHint)).setText(selected
                    ? "선택된 구간 " + ThumbnailTimeline.formatTime(uploadModel.selectedTimeMs)
                    : "영상 첨부 후 선택할 수 있어요.");
            ((ImageView)view.findViewById(R.id.imageThumbnailChevron)).setImageTintList(
                    android.content.res.ColorStateList.valueOf(requireContext().getColor(
                            selected ? R.color.detail_primary : R.color.create_disabled_icon)));
            if (!selected) view.findViewById(R.id.thumbnailTimeline).setVisibility(View.GONE);
            if (selected) {
                Uri uri = uploadModel.videoUri;
                ((TextView)view.findViewById(R.id.textVideoFileName)).setText(videoName(uri));
            }
            updateSubmit(view);
            timeline.setEnabled(!uploadModel.busy);
            if (!timeline.isPressed()) timeline.setProgress(ThumbnailTimeline.progressAt(
                    uploadModel.selectedTimeMs, uploadModel.durationMs));
            ((TextView) view.findViewById(R.id.textThumbnailTime)).setText(getString(
                    R.string.thumbnail_time,
                    ThumbnailTimeline.formatTime(uploadModel.selectedTimeMs),
                    ThumbnailTimeline.formatTime(uploadModel.durationMs)));
            ImageView preview = view.findViewById(R.id.imageVideoPreview);
            preview.setVisibility(uploadModel.thumbnail == null ? View.GONE : View.VISIBLE);
            ImageView large = view.findViewById(R.id.imageVideoLarge);
            if (uploadModel.thumbnail != null && large.getTag() != uploadModel.thumbnail) {
                large.setTag(uploadModel.thumbnail);
                Glide.with(this).load(uploadModel.thumbnail).into(large);
            }
            preview.setAlpha(uploadModel.extracting ? 0.45f : 1f);
            if (uploadModel.thumbnail != null && preview.getTag() != uploadModel.thumbnail) {
                preview.setTag(uploadModel.thumbnail);
                Glide.with(this).load(uploadModel.thumbnail).into(preview);
            }
        });
        uploadModel.uploadError.observe(getViewLifecycleOwner(), error -> {
            if (error == null) return;
            uploadModel.uploadError.setValue(null);
            new androidx.appcompat.app.AlertDialog.Builder(requireContext())
                    .setTitle("게시글 등록 실패").setMessage(error).setPositiveButton("확인", null).show();
        });
        uploadModel.completed.observe(getViewLifecycleOwner(), completed -> {
            if (Boolean.TRUE.equals(completed)) {
                uploadModel.completed.setValue(false);
                Toast.makeText(requireContext(), "게시글이 등록되었습니다.", Toast.LENGTH_SHORT).show();
                NavHostFragment.findNavController(this).popBackStack();
            }
        });
        // 작성 화면을 닫고 이전 화면으로 복귀
        view.findViewById(R.id.btnBack).setOnClickListener(v ->
                NavHostFragment.findNavController(this).popBackStack()
        );

        // 입력 검증 후 Firestore에 게시글 저장
        TextView submitButton = view.findViewById(R.id.btnSubmitPost);
        updateSubmit(view);
        submitButton.setOnClickListener(v -> submitPost(view));
    }

    private String videoName(Uri uri) {
        try (android.database.Cursor cursor = requireContext().getContentResolver().query(
                uri, new String[]{android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) return cursor.getString(0);
        } catch (Exception ignored) { }
        String last = uri.getLastPathSegment();
        return last == null ? "선택한 영상" : last;
    }
    private void updateSubmit(View view) {
        TextView submit=view.findViewById(R.id.btnSubmitPost);
        EditText title=view.findViewById(R.id.editPostTitle);
        EditText description=view.findViewById(R.id.editPostDescription);
        EditText precaution=view.findViewById(R.id.editPostPrecaution);
        boolean body=false,equipment=false;
        for(boolean item:bodySelected) body |= item;
        for(boolean item:equipmentSelected) equipment |= item;
        submit.setEnabled(!uploadModel.busy && !uploadModel.extracting && !checkingApplication
                && uploadModel.videoUri != null && uploadModel.thumbnail != null
                && !title.getText().toString().trim().isEmpty()
                && !description.getText().toString().trim().isEmpty()
                && !precaution.getText().toString().trim().isEmpty() && body && equipment);
        submit.setText(uploadModel.busy || uploadModel.extracting ? "처리 중…" : "등록");
    }
    // 다음 단계의 Firestore 저장 코드에서 사용할 선택값
    private String getPrimaryBodyPartId() {
        for (int i=0;i<bodySelected.length;i++) if(bodySelected[i]) return BODY_IDS[i];
        return null;
    }

    private ArrayList<String> getSecondaryBodyPartIds() {
        ArrayList<String> result=new ArrayList<>();
        boolean first=true;
        for(int i=0;i<bodySelected.length;i++) if(bodySelected[i]) {
            if(first) first=false; else result.add(BODY_IDS[i]);
        }
        return result;
    }

    private ArrayList<String> getEquipmentIds() {
        return collectSelectedIds(EQUIPMENT_IDS, equipmentSelected);
    }

    private ArrayList<String> collectSelectedIds(
            String[] ids,
            boolean[] selected
    ) {
        ArrayList<String> result = new ArrayList<>();

        for (int i = 0; i < selected.length; i++) {
            if (selected[i]) {
                result.add(ids[i]);
            }
        }

        return result;
    }

    // 다중 선택값을 화면 재생성 시 유지
    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);

        outState.putString("selectedCupId", selectedCupId);
        outState.putBooleanArray("body", bodySelected);
        outState.putBooleanArray("equipment", equipmentSelected);
        outState.putStringArrayList("detailBodyPartIds", new ArrayList<>(detailSelected));
        if (uploadModel.videoUri != null) outState.putString("videoUri", uploadModel.videoUri.toString());
        outState.putLong("thumbnailTimeMs", uploadModel.selectedTimeMs);
    }

    private void restoreSelection(
            Bundle state,
            String key,
            boolean[] target
    ) {
        boolean[] saved = state.getBooleanArray(key);

        if (saved != null && saved.length == target.length) {
            System.arraycopy(saved, 0, target, 0, target.length);
        }
    }
    private void submitPost(View view) {
        if (uploadModel.busy || uploadModel.extracting || checkingApplication) return;
        if (uploadModel.videoUri == null || uploadModel.thumbnail == null) {
            Toast.makeText(requireContext(), "동영상을 먼저 선택해주세요.", Toast.LENGTH_SHORT).show();
            return;
        }
        EditText titleInput = view.findViewById(R.id.editPostTitle);
        EditText descriptionInput =
                view.findViewById(R.id.editPostDescription);
        EditText precautionInput =
                view.findViewById(R.id.editPostPrecaution);

        String title = titleInput.getText().toString().trim();
        String description =
                descriptionInput.getText().toString().trim();
        String precaution =
                precautionInput.getText().toString().trim();

        // 필수 입력값 확인
        if (title.isEmpty()) {
            titleInput.setError("제목을 입력해주세요.");
            titleInput.requestFocus();
            return;
        }

        if (description.isEmpty()) {
            descriptionInput.setError("운동 설명을 입력해주세요.");
            descriptionInput.requestFocus();
            return;
        }

        if (precaution.isEmpty()) {
            precautionInput.setError("주의사항을 입력해주세요.");
            precautionInput.requestFocus();
            return;
        }

        ArrayList<String> equipmentIds = getEquipmentIds();
        if (getPrimaryBodyPartId() == null) {
            Toast.makeText(requireContext(), "타겟 부위를 선택해주세요.", Toast.LENGTH_SHORT).show(); return;
        }

        if (equipmentIds.isEmpty()) {
            Toast.makeText(
                    requireContext(),
                    "필요 기구를 선택해주세요. 기구가 없으면 맨몸을 선택해주세요.",
                    Toast.LENGTH_SHORT
            ).show();
            return;
        }

        // 로그인 사용자의 UID를 작성자로 사용
        FirebaseUser currentUser =
                FirebaseAuth.getInstance().getCurrentUser();

        if (currentUser == null) {
            Toast.makeText(
                    requireContext(),
                    "로그인이 필요합니다.",
                    Toast.LENGTH_SHORT
            ).show();
            return;
        }

        // 확정한 게시글 필드와 초기 집계값 구성
        Map<String, Object> post = new HashMap<>();
        post.put("authorId", currentUser.getUid());
        post.put("title", title);
        post.put("description", description);
        post.put("precaution", precaution);
        post.put("primaryBodyPartId", getPrimaryBodyPartId());
        post.put("secondaryBodyPartId", getSecondaryBodyPartIds());
        post.put("equipmentIds", equipmentIds);
        post.put("detailBodyPartIds", new ArrayList<>(detailSelected));
        boolean apply = ((android.widget.CheckBox) view.findViewById(R.id.checkJoinWorldCup)).isChecked();
        post.put("status", "published");
        post.put("likeCount", 0L);
        post.put("reviewCount", 0L);
        post.put("ratingSum", 0L);
        post.put("ratingAverage", 0.0);
        post.put("createdAt", FieldValue.serverTimestamp());

        if (!apply) { uploadModel.upload(post, currentUser.getUid()); return; }
        if (selectedCupId == null || !recruitingCupIds.contains(selectedCupId)) {
            Toast.makeText(requireContext(), "모집 중인 월드컵을 선택해주세요.", Toast.LENGTH_SHORT).show(); return;
        }
        String applicationId = selectedCupId;
        checkingApplication = true;
        updateSubmit(view);
        com.google.firebase.firestore.FirebaseFirestore.getInstance()
                .collection(com.gymrats.ui.worldcup.WorldCupRepository.COLLECTION).document(applicationId)
                .get(com.google.firebase.firestore.Source.SERVER).addOnCompleteListener(task -> {
                    checkingApplication = false;
                    if (getView() != view) return;
                    updateSubmit(view);
                    if (!task.isSuccessful() || !com.gymrats.ui.worldcup.WorldCupRepository.recruiting(task.getResult(), System.currentTimeMillis())) {
                        Toast.makeText(requireContext(), "모집이 마감되었거나 확인할 수 없습니다. 참가 선택을 해제하거나 다시 시도해주세요.", Toast.LENGTH_LONG).show(); return;
                    }
                    post.put("worldCupApplicationId", applicationId);
                    post.put("worldCupApplicationStatus", "pending");
                    uploadModel.upload(post, currentUser.getUid());
                });
    }

    private void loadRecruitingCups(View view, Bundle state) {
        android.widget.CheckBox join = view.findViewById(R.id.checkJoinWorldCup);
        Spinner spinner = view.findViewById(R.id.spinnerWorldCup);
        join.setEnabled(false); spinner.setEnabled(false);
        com.google.firebase.firestore.FirebaseFirestore.getInstance()
                .collection(com.gymrats.ui.worldcup.WorldCupRepository.COLLECTION)
                .whereEqualTo("status", "recruiting").get(com.google.firebase.firestore.Source.SERVER)
                .addOnSuccessListener(snapshot -> {
                    if (getView() != view) return;
                    recruitingCupIds.clear(); ArrayList<String> titles = new ArrayList<>();
                    for (com.google.firebase.firestore.DocumentSnapshot cup : snapshot) {
                        if (!com.gymrats.ui.worldcup.WorldCupRepository.recruiting(cup, System.currentTimeMillis())) continue;
                        recruitingCupIds.add(cup.getId()); titles.add(cup.getString("title"));
                    }
                    spinner.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_dropdown_item, titles));
                    boolean available = !titles.isEmpty(); join.setEnabled(available); spinner.setEnabled(available);
                    if (available) view.findViewById(R.id.moreOptions).setVisibility(View.VISIBLE);
                    if (!available) { join.setChecked(false); join.setText("현재 모집 중인 월드컵이 없습니다"); selectedCupId = null; return; }
                    int index = recruitingCupIds.indexOf(selectedCupId);
                    if (selectedCupId != null && index < 0) {
                        join.setChecked(false);
                        Toast.makeText(requireContext(), "선택했던 월드컵은 모집이 마감되었습니다.", Toast.LENGTH_SHORT).show();
                    } else if (state == null && getArguments() != null) join.setChecked(getArguments().getBoolean("joinWorldCup", false));
                    spinner.setSelection(Math.max(index, 0)); selectedCupId = recruitingCupIds.get(Math.max(index, 0));
                    spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                        @Override public void onItemSelected(AdapterView<?> parent, View v, int position, long id) {
                            selectedCupId = recruitingCupIds.get(position);
                        }
                        @Override public void onNothingSelected(AdapterView<?> parent) { selectedCupId = null; }
                    });
                }).addOnFailureListener(error -> {
                    if (getView() != view) return;
                    join.setChecked(false); join.setText("모집 목록을 확인할 수 없습니다 (게시물 등록은 가능)");
                });
    }
}
