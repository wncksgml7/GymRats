package com.gymrats.ui.worldcup;

import android.os.Bundle;
import android.view.View;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;
import com.gymrats.R;
import com.gymrats.databinding.FragmentWorldCupResultBinding;

public class WorldCupResultFragment extends Fragment {
    private CupVideoPlayback video;
    public WorldCupResultFragment() { super(R.layout.fragment_world_cup_result); }
    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        FragmentWorldCupResultBinding binding = FragmentWorldCupResultBinding.bind(view);
        Bundle args = requireArguments();
        String cupId = args.getString("cupId", WorldCupCatalog.CURRENT);
        String winnerId = args.getString("winnerPostId", "");
        String title = args.getString("cupTitle");
        binding.tvCupTitle.setText(title == null || title.trim().isEmpty() ? WorldCupCatalog.title(cupId) : title);
        binding.btnBackResult.setOnClickListener(v -> NavHostFragment.findNavController(this).popBackStack());
        binding.btnViewRanking.setOnClickListener(v -> {
            Bundle ranking = new Bundle(); ranking.putString("cupId", cupId);
            NavHostFragment.findNavController(this).navigate(R.id.worldCupRankingFragment, ranking);
        });
        boolean demo = java.util.Arrays.asList(WorldCupCatalog.ARCHIVE_IDS).contains(cupId);
        if (demo || WorldCupCatalog.CURRENT.equals(cupId)) binding.btnViewRanking.setVisibility(View.GONE);
        WorldCupCandidate winner = new WorldCupCandidate(winnerId, args.getString("winnerTitle", "우승 후보"),
                args.getString("winnerThumbnail"), args.getString("winnerVideoPath"));
        video = new CupVideoPlayback(requireActivity().getApplication(), binding.winnerPlayer, binding.winnerPoster,
                binding.btnPlayWinner, binding.winnerVideoStatus);
        video.bind(winner, winner, demo || winnerId.isEmpty());
        boolean commentsSupported = !demo && !WorldCupCatalog.CURRENT.equals(cupId) && !winnerId.isEmpty()
                && !cupId.isEmpty() && !cupId.contains("/");
        new WorldCupComments(this, view, cupId, winnerId, commentsSupported);
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(view, (v, insets) -> {
            androidx.core.graphics.Insets safe = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.displayCutout());
            int keyboard = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.ime()).bottom;
            v.setPadding(safe.left, safe.top, safe.right, Math.max(safe.bottom, keyboard)); return insets;
        });
        androidx.core.view.ViewCompat.requestApplyInsets(view);
    }
    @Override public void onResume() {
        super.onResume(); if (video != null) video.start();
        androidx.core.view.WindowCompat.getInsetsController(requireActivity().getWindow(), requireActivity().getWindow().getDecorView())
                .hide(androidx.core.view.WindowInsetsCompat.Type.systemBars());
    }
    @Override public void onPause() { if (video != null) video.pause(); super.onPause(); }
    @Override public void onStop() { if (video != null) video.stop(); super.onStop(); }
    @Override public void onDestroyView() {
        if (video != null) { video.dispose(); video = null; }
        super.onDestroyView();
    }
}
