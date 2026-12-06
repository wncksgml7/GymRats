package com.gymrats.ui.worldcup;

import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.gymrats.R;
import com.gymrats.databinding.FragmentWorldCupRankingBinding;
import java.text.DateFormat;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class WorldCupRankingFragment extends Fragment {
    private FragmentWorldCupRankingBinding binding;
    private ListenerRegistration listener;
    private final List<Rank> ranks = new ArrayList<>();
    private final RankingAdapter adapter = new RankingAdapter();
    private int page;
    public WorldCupRankingFragment() { super(R.layout.fragment_world_cup_ranking); }
    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        binding = FragmentWorldCupRankingBinding.bind(view);
        page = state == null ? 0 : state.getInt("page", 0);
        binding.btnBackRanking.setOnClickListener(v -> NavHostFragment.findNavController(this).popBackStack());
        binding.rankingList.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rankingList.setAdapter(adapter);
        String cupId = requireArguments().getString("cupId", "");
        if (cupId.isEmpty() || cupId.contains("/")) { binding.rankingStatus.setText("잘못된 월드컵입니다."); return; }
        listener = FirebaseFirestore.getInstance().collection("worldCups").document(cupId)
                .addSnapshotListener((snapshot, error) -> {
                    if (binding == null) return;
                    if (error != null || snapshot == null || !snapshot.exists()) {
                        binding.rankingStatus.setText("랭킹을 불러오지 못했습니다."); return;
                    }
                    showCup(snapshot);
                });
    }
    private void showCup(DocumentSnapshot cup) {
        boolean ended = "ENDED".equals(cup.getString("competitionStatus"));
        binding.rankingTitle.setText(cup.getString("title"));
        long total = ended ? number(cup.get("finalPlayCount")) : number(cup.get("officialPlayCount"));
        String status = ended ? "종료 · 최종 랭킹" : "진행 중";
        if (ended && cup.getTimestamp("endedAt") != null)
            status += " · " + DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, Locale.KOREA)
                    .format(cup.getTimestamp("endedAt").toDate());
        binding.rankingStatus.setText(status + "\n공식 플레이 " + NumberFormat.getIntegerInstance(Locale.KOREA).format(total) + "회");
        ranks.clear();
        if (ended) {
            Object frozen = cup.get("finalRanking");
            if (frozen instanceof List) for (Object item : (List<?>) frozen)
                if (item instanceof Map) ranks.add(Rank.from((Map<?, ?>) item, total));
        } else {
            Map<?, ?> counts = cup.get("winnerCounts") instanceof Map ? (Map<?, ?>) cup.get("winnerCounts") : Collections.emptyMap();
            Object candidates = cup.get("candidates");
            if (candidates instanceof List) for (Object item : (List<?>) candidates)
                if (item instanceof Map) ranks.add(Rank.fromCandidate((Map<?, ?>) item, counts, total));
            ranks.sort((a, b) -> b.wins == a.wins ? a.id.compareTo(b.id) : Long.compare(b.wins, a.wins));
        }
        page = Math.min(page, Math.max(0, (ranks.size() - 1) / 10));
        showPage();
    }
    private void showPage() {
        adapter.notifyDataSetChanged(); binding.rankingList.scrollToPosition(0);
        LinearLayout pages = binding.rankingPages; pages.removeAllViews();
        int total = Math.max(1, (ranks.size() + 9) / 10);
        pageButton(pages, "‹", page > 0, () -> { page--; showPage(); }, false);
        for (int i = 0; i < total; i++) {
            if (total > 7 && i != 0 && i != total - 1 && Math.abs(i - page) > 1) {
                if (i == 1 || i == page + 2) pageButton(pages, "…", false, null, false);
                continue;
            }
            final int target = i;
            pageButton(pages, String.valueOf(i + 1), true, () -> { page = target; showPage(); }, i == page);
        }
        pageButton(pages, "›", page < total - 1, () -> { page++; showPage(); }, false);
    }
    private void pageButton(LinearLayout parent, String label, boolean enabled, Runnable action, boolean selected) {
        TextView button = new TextView(requireContext()); button.setText(label); button.setGravity(Gravity.CENTER);
        button.setTextSize(15); button.setMinWidth(dp(38)); button.setMinHeight(dp(44));
        button.setTextColor(selected ? 0xFF4169E1 : enabled ? 0xFF20242C : 0xFFB9BFC9);
        if (selected) button.setTypeface(null, android.graphics.Typeface.BOLD);
        button.setEnabled(enabled); if (action != null) button.setOnClickListener(v -> action.run());
        parent.addView(button);
    }
    private static long number(Object value) { return value instanceof Number ? ((Number) value).longValue() : 0; }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    @Override public void onSaveInstanceState(@NonNull Bundle state) { state.putInt("page", page); super.onSaveInstanceState(state); }
    @Override public void onDestroyView() { if (listener != null) listener.remove(); listener = null; binding = null; super.onDestroyView(); }

    private static final class Rank {
        final String id, title, image; final long wins; final int percent;
        Rank(String id, String title, String image, long wins, long total) {
            this.id = id; this.title = title; this.image = image; this.wins = wins;
            this.percent = total == 0 ? 0 : (int) Math.round(wins * 100.0 / total);
        }
        static Rank from(Map<?, ?> row, long total) {
            return new Rank(String.valueOf(row.get("postId")), String.valueOf(row.get("title")),
                    row.get("thumbnailPath") instanceof String ? (String) row.get("thumbnailPath") : null,
                    number(row.get("wins")), total);
        }
        static Rank fromCandidate(Map<?, ?> row, Map<?, ?> counts, long total) {
            String id = String.valueOf(row.get("postId"));
            return new Rank(id, String.valueOf(row.get("title")),
                    row.get("thumbnailPath") instanceof String ? (String) row.get("thumbnailPath") : null,
                    number(counts.get(id)), total);
        }
    }
    private final class RankingAdapter extends RecyclerView.Adapter<RankingAdapter.Holder> {
        @NonNull @Override public Holder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
            LinearLayout root = new LinearLayout(requireContext()); root.setGravity(Gravity.CENTER_VERTICAL);
            root.setLayoutParams(new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            root.setPadding(dp(12), dp(12), dp(12), dp(12)); root.setBackgroundColor(0xFFFFFFFF);
            TextView rank = new TextView(requireContext()); rank.setTextSize(19); rank.setGravity(Gravity.CENTER);
            root.addView(rank, new LinearLayout.LayoutParams(dp(36), dp(72)));
            CupThumbnailView image = new CupThumbnailView(requireContext());
            root.addView(image, new LinearLayout.LayoutParams(dp(68), dp(68)));
            LinearLayout detail = new LinearLayout(requireContext()); detail.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams detailParams = new LinearLayout.LayoutParams(0, -2, 1);
            detailParams.setMarginStart(dp(12)); root.addView(detail, detailParams);
            TextView title = new TextView(requireContext()); title.setTextSize(15); title.setTextColor(0xFF20242C); title.setMaxLines(2);
            detail.addView(title);
            TextView count = new TextView(requireContext()); count.setTextSize(12); count.setTextColor(0xFF626C7F);
            detail.addView(count);
            ProgressBar bar = new ProgressBar(requireContext(), null, android.R.attr.progressBarStyleHorizontal);
            bar.setMax(100);
            bar.setProgressTintList(android.content.res.ColorStateList.valueOf(0xFF4169E1));
            bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFFECEEF5));
            detail.addView(bar, new LinearLayout.LayoutParams(-1, dp(8)));
            return new Holder(root, rank, image, title, count, bar);
        }
        @Override public void onBindViewHolder(@NonNull Holder holder, int position) {
            int index = page * 10 + position; Rank item = ranks.get(index); int order = index + 1;
            holder.rank.setText(String.valueOf(order));
            holder.rank.setTextColor(order == 1 ? 0xFFAC7F27 : order == 2 ? 0xFF768197 : order == 3 ? 0xFF9E6235 : 0xFF4169E1);
            holder.image.load(item.image); holder.title.setText(item.title);
            holder.count.setText(NumberFormat.getIntegerInstance(Locale.KOREA).format(item.wins) + "회 · " + item.percent + "%");
            holder.bar.setProgress(item.percent);
            holder.itemView.setOnClickListener(v -> FirebaseFirestore.getInstance().collection("posts").document(item.id).get()
                    .addOnSuccessListener(post -> {
                        if (!isAdded()) return;
                        if (!post.exists() || !"published".equals(post.getString("status"))) {
                            android.widget.Toast.makeText(requireContext(), "게시글을 볼 수 없습니다.", android.widget.Toast.LENGTH_SHORT).show(); return;
                        }
                        Bundle args = new Bundle(); args.putString("postId", item.id);
                        NavHostFragment.findNavController(WorldCupRankingFragment.this).navigate(R.id.postDetailFragment, args);
                    }));
        }
        @Override public int getItemCount() { return Math.min(10, Math.max(0, ranks.size() - page * 10)); }
        final class Holder extends RecyclerView.ViewHolder {
            final TextView rank, title, count; final CupThumbnailView image; final ProgressBar bar;
            Holder(View root, TextView rank, CupThumbnailView image, TextView title, TextView count, ProgressBar bar) {
                super(root); this.rank = rank; this.image = image; this.title = title; this.count = count; this.bar = bar;
            }
        }
    }
}
