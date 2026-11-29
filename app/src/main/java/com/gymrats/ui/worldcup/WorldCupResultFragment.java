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

    public WorldCupResultFragment() {
        super(R.layout.fragment_world_cup_result);
    }

    @Override
    public void onViewCreated(
            @NonNull View view,
            @Nullable Bundle savedInstanceState
    ) {
        super.onViewCreated(view, savedInstanceState);

        FragmentWorldCupResultBinding binding =
                FragmentWorldCupResultBinding.bind(view);

        binding.tvWinnerTitle.setText(
                requireArguments().getString("winnerTitle")
        );
        binding.imgWinner.load(requireArguments().getString("winnerThumbnail"));

        binding.btnViewRanking.setText("지난 월드컵 보기");
        binding.btnViewRanking.setOnClickListener(v -> {
            androidx.navigation.NavController nav = NavHostFragment.findNavController(this);
            if (!nav.popBackStack(R.id.worldCupArchiveFragment, false)) {
                nav.navigate(R.id.worldCupArchiveFragment, null,
                        new androidx.navigation.NavOptions.Builder()
                                .setPopUpTo(R.id.worldCupResultFragment, true).build());
            }
        });

        binding.btnCloseResult.setOnClickListener(v ->
                NavHostFragment.findNavController(this).popBackStack());
    }
}
