package com.gymrats.ui.worldcup;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.NavOptions;
import androidx.navigation.fragment.NavHostFragment;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.gymrats.R;
import com.gymrats.databinding.FragmentWorldCupMatchBinding;

import java.util.ArrayList;
import java.util.List;

public class WorldCupMatchFragment extends Fragment {

    private static final String PREFS_NAME = "world_cup";
    private String cupId = WorldCupCatalog.CURRENT;
    private String cupTitle;
    private CupVideoPlayback videos;

    private FragmentWorldCupMatchBinding binding;

    private List<WorldCupCandidate> currentRound = new ArrayList<>();
    private final List<WorldCupCandidate> nextRound = new ArrayList<>();
    private final StringBuilder choices = new StringBuilder();
    private int matchIndex = 0;

    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentWorldCupMatchBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(
            @NonNull View view,
            @Nullable Bundle savedInstanceState
    ) {
        super.onViewCreated(view, savedInstanceState);
        cupId = getArguments() == null ? WorldCupCatalog.CURRENT
                : getArguments().getString("cupId", WorldCupCatalog.CURRENT);
        cupTitle = WorldCupCatalog.title(cupId);
        if (cupId.isEmpty() || cupId.contains("/")) {
            NavHostFragment.findNavController(this).popBackStack();
            return;
        }
        // Old saved sessions are no longer resumed. Only Android view recreation preserves this match.
        worldCupPrefs().edit().remove(WorldCupCatalog.key(cupId)).apply();
        videos = new CupVideoPlayback(requireActivity().getApplication(), binding.playerLeft, binding.playerRight,
                binding.imageLeftCandidate, binding.imageRightCandidate, binding.btnPlayLeft, binding.btnPlayRight,
                binding.videoStatusLeft, binding.videoStatusRight);
        int padding = Math.round(12 * getResources().getDisplayMetrics().density);
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(view, (v, insets) -> {
            androidx.core.graphics.Insets cutout = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.displayCutout());
            v.setPadding(padding + cutout.left, padding + cutout.top, padding + cutout.right, padding + cutout.bottom);
            return insets;
        });
        androidx.core.view.ViewCompat.requestApplyInsets(view);
        if (savedInstanceState != null) {
            choices.setLength(0);
            choices.append(savedInstanceState.getString("choices", ""));
        }

        binding.btnSelectLeft.setOnClickListener(v -> selectCandidate(0));
        binding.btnSelectRight.setOnClickListener(v -> selectCandidate(1));

        binding.btnCloseWorldCup.setOnClickListener(v ->
                NavHostFragment.findNavController(this).popBackStack());

        binding.btnRetryCandidates.setOnClickListener(v -> loadCandidates());

        loadCandidates();
    }

    private void loadCandidates() {
        FragmentWorldCupMatchBinding loadingBinding = binding;

        binding.tvRoundStatus.setText("후보 불러오는 중…");
        binding.tvLeftCandidateTitle.setText("");
        binding.tvRightCandidateTitle.setText("");
        binding.btnSelectLeft.setEnabled(false);
        binding.btnSelectRight.setEnabled(false);
        binding.btnRetryCandidates.setVisibility(View.GONE);

        if (java.util.Arrays.asList(WorldCupCatalog.ARCHIVE_IDS).contains(cupId)) {
            restoreRound(WorldCupCatalog.demoCandidates(cupId));
            return;
        }
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        if (!WorldCupCatalog.CURRENT.equals(cupId)) {
            db.collection(WorldCupRepository.COLLECTION).document(cupId)
                    .get(com.google.firebase.firestore.Source.SERVER).addOnSuccessListener(cup -> {
                        if (binding != loadingBinding) return;
                        List<WorldCupCandidate> candidates = WorldCupRepository.candidates(cup);
                        String title = cup.getString("title");
                        if (title != null && !title.trim().isEmpty()) cupTitle = title;
                        if (!WorldCupRepository.canPlay(cup, System.currentTimeMillis()) || candidates.isEmpty()) {
                            showCandidateLoadError(); return;
                        }
                        restoreRound(candidates);
                    }).addOnFailureListener(error -> { if (binding == loadingBinding) showCandidateLoadError(); });
            return;
        }
        List<Task<DocumentSnapshot>> requests = new ArrayList<>();

        for (String postId : WorldCupCatalog.POST_IDS) {
            requests.add(db.collection("posts").document(postId).get());
        }

        Tasks.whenAll(requests)
                .addOnSuccessListener(unused -> {
                    if (binding != loadingBinding) return;

                    List<WorldCupCandidate> candidates = new ArrayList<>();

                    // 요청한 순서대로 읽어 첫 라운드의 대진을 유지한다.
                    for (Task<DocumentSnapshot> request : requests) {
                        DocumentSnapshot post = request.getResult();
                        String title = post.getString("title");

                        if (!post.exists()
                                || !"published".equals(post.getString("status"))
                                || title == null
                                || title.trim().isEmpty()) {
                            Log.w("WorldCup", "유효하지 않은 후보 ID " + post.getId());
                            showCandidateLoadError();
                            return;
                        }

                        candidates.add(new WorldCupCandidate(
                                post.getId(),
                                title,
                                post.getString("thumbnailPath"), post.getString("videoPath")
                        ));
                    }

                    restoreRound(candidates);
                })
                .addOnFailureListener(error -> {
                    if (binding != loadingBinding) return;

                    Log.e("WorldCup", "후보 조회 실패", error);
                    showCandidateLoadError();
                });
    }

    private void restoreRound(List<WorldCupCandidate> candidates) {
        String previousChoices = choices.toString();

        currentRound = candidates;
        nextRound.clear();
        matchIndex = 0;
        choices.setLength(0);

        // 후보 수에 따라 결승 직전까지의 선택만 복원한다.
        if (WorldCupValidation.restorable(previousChoices, candidates.size())) {
            for (int i = 0; i < previousChoices.length(); i++) {
                advanceMatch(previousChoices.charAt(i) - '0');
            }
        }

        showMatch();
        binding.btnSelectLeft.setEnabled(true);
        binding.btnSelectRight.setEnabled(true);

    }

    private void showMatch() {
        int candidateCount = currentRound.size();
        int matchCount = candidateCount / 2;
        int leftIndex = matchIndex * 2;

        String roundName = candidateCount == 2 ? "결승" : candidateCount + "강";

        binding.tvRoundStatus.setText(
                roundName + " · " + (matchIndex + 1) + "/" + matchCount + " 대결"
        );
        binding.progressMatch.setMax(matchCount);
        binding.progressMatch.setProgress(matchIndex);

        WorldCupCandidate leftCandidate = currentRound.get(leftIndex);
        WorldCupCandidate rightCandidate = currentRound.get(leftIndex + 1);

        binding.tvLeftCandidateTitle.setText(leftCandidate.title);
        binding.tvRightCandidateTitle.setText(rightCandidate.title);
        videos.bind(leftCandidate, rightCandidate, java.util.Arrays.asList(WorldCupCatalog.ARCHIVE_IDS).contains(cupId));
    }

    private void selectCandidate(int side) {
        if (currentRound.size() < 2) return;

        advanceMatch(side);

        if (currentRound.size() == 1) {
            showWinner(currentRound.get(0));
            return;
        }

        showMatch();
    }

    private void advanceMatch(int side) {
        int selectedIndex = matchIndex * 2 + side;

        choices.append(side);
        nextRound.add(currentRound.get(selectedIndex));
        matchIndex++;

        if (matchIndex == currentRound.size() / 2) {
            currentRound = new ArrayList<>(nextRound);
            nextRound.clear();
            matchIndex = 0;
        }
    }

    private void showWinner(WorldCupCandidate winner) {
        Bundle args = new Bundle();
        args.putString("winnerTitle", winner.title);
        args.putString("cupTitle", cupTitle);
        args.putString("winnerPostId", winner.postId);
        args.putString("winnerVideoPath", winner.videoPath);
        args.putString("cupId", cupId);
        args.putString("winnerThumbnail", winner.thumbnailPath);
        worldCupPrefs().edit().putString("winner_" + cupId, winner.title).apply();

        NavOptions options = new NavOptions.Builder()
                .setPopUpTo(R.id.worldCupMatchFragment, true)
                .build();

        NavHostFragment.findNavController(this)
                .navigate(R.id.worldCupResultFragment, args, options);
    }

    private void showCandidateLoadError() {
        binding.tvRoundStatus.setText("후보를 불러오지 못했습니다");
        binding.btnRetryCandidates.setVisibility(View.VISIBLE);
        Toast.makeText(requireContext(),
                "대진 공개 여부, 시작 시각 또는 네트워크 연결을 확인해주세요.",
                Toast.LENGTH_SHORT).show();
    }

    private SharedPreferences worldCupPrefs() {
        return requireContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString("choices", choices.toString());
    }

    @Override
    public void onResume() {
        super.onResume();
        if (videos != null) videos.start();
        androidx.core.view.WindowCompat.getInsetsController(requireActivity().getWindow(), requireActivity().getWindow().getDecorView())
                .hide(androidx.core.view.WindowInsetsCompat.Type.systemBars());
    }

    @Override
    public void onPause() {
        if (videos != null) videos.pause();
        super.onPause();
    }

    @Override
    public void onStop() {
        if (videos != null) videos.stop();
        super.onStop();
    }

    @Override
    public void onDestroyView() {
        if (videos != null) { videos.dispose(); videos = null; }
        super.onDestroyView();
        binding = null;
    }
}
