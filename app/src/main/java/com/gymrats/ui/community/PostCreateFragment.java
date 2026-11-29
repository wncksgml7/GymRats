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
import android.widget.Button;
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
    private static final String[] BODY_NAMES = {
            "가슴", "등", "하체", "어깨", "팔", "복근"
    };

    private static final String[] BODY_IDS = {
            "chest", "back", "legs", "shoulders", "arms", "abs"
    };

    private static final String[] EQUIPMENT_NAMES = {
            "바벨", "덤벨", "케이블", "머신", "맨몸", "밴드", "케틀벨"
    };

    private static final String[] EQUIPMENT_IDS = {
            "barbell", "dumbbell", "cable", "machine",
            "bodyweight", "band", "kettlebell"
    };

    // 선택한 항목의 상태
    private final boolean[] secondarySelected =
            new boolean[BODY_NAMES.length];

    private final boolean[] equipmentSelected =
            new boolean[EQUIPMENT_NAMES.length];

    private int primaryPosition = 0;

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
            primaryPosition = savedInstanceState.getInt("primaryPosition", 0);
            restoreSelection(savedInstanceState, "secondary", secondarySelected);
            restoreSelection(savedInstanceState, "equipment", equipmentSelected);
        }
    }

    @Override
    public void onViewCreated(
            @NonNull View view,
            @Nullable Bundle savedInstanceState
    ) {
        super.onViewCreated(view, savedInstanceState);
        android.widget.CheckBox joinCup = view.findViewById(R.id.checkJoinWorldCup);
        selectedCupId = savedInstanceState != null ? savedInstanceState.getString("selectedCupId")
                : getArguments() == null ? null : getArguments().getString("worldCupId");
        loadRecruitingCups(view, savedInstanceState);
        view.findViewById(R.id.btnSelectVideo).setOnClickListener(v ->
                videoPicker.launch(new String[]{"video/*"}));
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
            view.findViewById(R.id.btnSelectVideo).setEnabled(!uploadModel.busy);
            Button submit = view.findViewById(R.id.btnSubmitPost);
            submit.setEnabled(!uploadModel.busy && !uploadModel.extracting
                    && uploadModel.thumbnail != null);
            submit.setText(uploadModel.busy || uploadModel.extracting ? "처리 중…" : "등록");
            view.findViewById(R.id.thumbnailTimeline).setVisibility(
                    uploadModel.videoUri == null ? View.GONE : View.VISIBLE);
            timeline.setEnabled(!uploadModel.busy);
            if (!timeline.isPressed()) timeline.setProgress(ThumbnailTimeline.progressAt(
                    uploadModel.selectedTimeMs, uploadModel.durationMs));
            ((TextView) view.findViewById(R.id.textThumbnailTime)).setText(getString(
                    R.string.thumbnail_time,
                    ThumbnailTimeline.formatTime(uploadModel.selectedTimeMs),
                    ThumbnailTimeline.formatTime(uploadModel.durationMs)));
            ImageView preview = view.findViewById(R.id.imageVideoPreview);
            preview.setVisibility(uploadModel.thumbnail == null ? View.GONE : View.VISIBLE);
            preview.setAlpha(uploadModel.extracting ? 0.45f : 1f);
            if (uploadModel.thumbnail != null && preview.getTag() != uploadModel.thumbnail) {
                preview.setTag(uploadModel.thumbnail);
                Glide.with(this).load(uploadModel.thumbnail).into(preview);
            }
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

        Spinner primarySpinner =
                view.findViewById(R.id.spinnerPrimaryBodyPart);
        Button secondaryButton =
                view.findViewById(R.id.btnSecondaryBodyParts);
        Button equipmentButton =
                view.findViewById(R.id.btnEquipment);

        // 주 운동 부위 선택 목록 구성
        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                requireContext(),
                android.R.layout.simple_spinner_item,
                BODY_NAMES
        );
        adapter.setDropDownViewResource(
                android.R.layout.simple_spinner_dropdown_item
        );

        primarySpinner.setAdapter(adapter);
        primarySpinner.setSelection(primaryPosition);

        updateSelectionText(
                secondaryButton, BODY_NAMES, secondarySelected,
                "보조 운동 부위 선택"
        );
        updateSelectionText(
                equipmentButton, EQUIPMENT_NAMES, equipmentSelected,
                "기구 선택"
        );

        // 주 운동 부위와 보조 운동 부위가 중복되지 않도록 처리
        primarySpinner.setOnItemSelectedListener(
                new AdapterView.OnItemSelectedListener() {
                    @Override
                    public void onItemSelected(
                            AdapterView<?> parent,
                            View selectedView,
                            int position,
                            long id
                    ) {
                        primaryPosition = position;
                        secondarySelected[position] = false;

                        updateSelectionText(
                                secondaryButton, BODY_NAMES,
                                secondarySelected, "보조 운동 부위 선택"
                        );
                    }

                    @Override
                    public void onNothingSelected(AdapterView<?> parent) {
                    }
                }
        );

        // 여러 부위와 기구를 선택하는 대화상자
        secondaryButton.setOnClickListener(v ->
                showSelectionDialog(
                        "보조 운동 부위",
                        BODY_NAMES,
                        secondarySelected,
                        secondaryButton,
                        "보조 운동 부위 선택",
                        primaryPosition
                )
        );

        equipmentButton.setOnClickListener(v ->
                showSelectionDialog(
                        "필요 기구",
                        EQUIPMENT_NAMES,
                        equipmentSelected,
                        equipmentButton,
                        "기구 선택",
                        -1
                )
        );
        // 입력 검증 후 Firestore에 게시글 저장
        Button submitButton = view.findViewById(R.id.btnSubmitPost);
        submitButton.setEnabled(!uploadModel.busy && !uploadModel.extracting
                && uploadModel.thumbnail != null);
        submitButton.setOnClickListener(v -> submitPost(view));
    }

    private void showSelectionDialog(
            String title,
            String[] names,
            boolean[] selected,
            Button button,
            String emptyText,
            int excludedIndex
    ) {
        // 취소하면 기존 선택값이 유지되도록 임시 배열 사용
        boolean[] pending = selected.clone();

        AlertDialog dialog = new AlertDialog.Builder(requireContext())
                .setTitle(title)
                .setMultiChoiceItems(names, pending, (d, index, checked) -> {
                    if (index == excludedIndex) {
                        pending[index] = false;
                        ((AlertDialog) d).getListView()
                                .setItemChecked(index, false);
                        return;
                    }

                    pending[index] = checked;
                })
                .setPositiveButton("확인", (d, which) -> {
                    System.arraycopy(
                            pending, 0, selected, 0, selected.length
                    );
                    updateSelectionText(
                            button, names, selected, emptyText
                    );
                })
                .setNegativeButton("취소", null)
                .create();

        dialog.show();
    }

    private void updateSelectionText(
            Button button,
            String[] names,
            boolean[] selected,
            String emptyText
    ) {
        ArrayList<String> labels = new ArrayList<>();

        for (int i = 0; i < selected.length; i++) {
            if (selected[i]) {
                labels.add(names[i]);
            }
        }

        button.setText(
                labels.isEmpty()
                        ? emptyText
                        : android.text.TextUtils.join(", ", labels)
        );
    }

    // 다음 단계의 Firestore 저장 코드에서 사용할 선택값
    private String getPrimaryBodyPartId() {
        return BODY_IDS[primaryPosition];
    }

    private ArrayList<String> getSecondaryBodyPartIds() {
        return collectSelectedIds(BODY_IDS, secondarySelected);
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

        outState.putInt("primaryPosition", primaryPosition);
        outState.putString("selectedCupId", selectedCupId);
        outState.putBooleanArray("secondary", secondarySelected);
        outState.putBooleanArray("equipment", equipmentSelected);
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

        ArrayList<String> equipmentIds = getEquipmentIds();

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
        com.google.firebase.firestore.FirebaseFirestore.getInstance()
                .collection(com.gymrats.ui.worldcup.WorldCupRepository.COLLECTION).document(applicationId)
                .get(com.google.firebase.firestore.Source.SERVER).addOnCompleteListener(task -> {
                    checkingApplication = false;
                    if (getView() != view) return;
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
