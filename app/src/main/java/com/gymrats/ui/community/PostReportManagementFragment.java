package com.gymrats.ui.community;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.PagerSnapHelper;
import androidx.recyclerview.widget.RecyclerView;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.gymrats.R;
import com.gymrats.databinding.FragmentPostReportManagementBinding;
import com.gymrats.databinding.ItemPostReportBinding;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class PostReportManagementFragment extends Fragment {
    private FragmentPostReportManagementBinding binding;
    private final ArrayList<DocumentSnapshot> reports = new ArrayList<>();
    private ReportAdapter adapter;
    private String postId;
    private boolean busy;

    public PostReportManagementFragment() { super(R.layout.fragment_post_report_management); }

    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        binding = FragmentPostReportManagementBinding.bind(view);
        binding.reportManageBack.setOnClickListener(v ->
                NavHostFragment.findNavController(this).navigateUp());
        postId = requireArguments().getString("postId");
        adapter = new ReportAdapter();
        LinearLayoutManager manager = new LinearLayoutManager(requireContext(), RecyclerView.HORIZONTAL, false);
        binding.reportCards.setLayoutManager(manager);
        binding.reportCards.setAdapter(adapter);
        new PagerSnapHelper().attachToRecyclerView(binding.reportCards);
        binding.reportCards.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override public void onScrollStateChanged(@NonNull RecyclerView recycler, int state) {
                if (state == RecyclerView.SCROLL_STATE_IDLE) updatePosition(manager);
            }
        });
        binding.dismissPostReports.setOnClickListener(v -> confirm(false));
        binding.deleteReportedPost.setOnClickListener(v -> confirm(true));
        setActions(false);
        PostReports.isOperator().addOnCompleteListener(task -> {
            if (binding == null) return;
            if (!task.isSuccessful() || !Boolean.TRUE.equals(task.getResult())) {
                binding.reportManageMessage.setText("운영자만 신고를 관리할 수 있습니다.");
                binding.reportManageMessage.setVisibility(View.VISIBLE);
                return;
            }
            load();
        });
    }

    private void load() {
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        db.collection("posts").document(postId).get().addOnSuccessListener(post -> {
            if (binding == null) return;
            String title = post.getString("title");
            binding.reportPostTitle.setText("게시글 제목 : " + (title == null ? "" : title));
            setActions("open".equals(post.getString("reportStatus")));
        });
        db.collection("posts").document(postId).collection("reports")
                .orderBy("createdAt").get().addOnCompleteListener(task -> {
                    if (binding == null) return;
                    if (!task.isSuccessful() || task.getResult() == null) {
                        binding.reportManageMessage.setText("신고를 불러오지 못했습니다.");
                        binding.reportManageMessage.setVisibility(View.VISIBLE); return;
                    }
                    reports.clear(); reports.addAll(task.getResult().getDocuments());
                    adapter.notifyDataSetChanged();
                    updatePosition((LinearLayoutManager) binding.reportCards.getLayoutManager());
                    binding.reportManageMessage.setVisibility(reports.isEmpty() ? View.VISIBLE : View.GONE);
                    binding.reportManageMessage.setText("접수된 신고가 없습니다.");
                });
    }

    private void updatePosition(LinearLayoutManager manager) {
        if (binding == null) return;
        int current = Math.max(0, manager.findFirstCompletelyVisibleItemPosition());
        binding.reportPageCount.setText("접수된 신고  " + (reports.isEmpty() ? 0 : current + 1)
                + " / " + reports.size());
    }

    private void confirm(boolean deletePost) {
        if (busy || reports.isEmpty()) return;
        String reason = binding.reportDecisionReason.getText().toString().trim();
        if (reason.isEmpty()) {
            binding.reportDecisionReason.setError("결정 사유를 입력해주세요."); return;
        }
        new AlertDialog.Builder(requireContext())
                .setTitle(deletePost ? "게시글을 삭제할까요?" : "신고를 기각할까요?")
                .setMessage("결정 후 작성자와 신고자에게 입력한 사유가 알림으로 전달됩니다.")
                .setNegativeButton("취소", null)
                .setPositiveButton("결정", (dialog, which) -> decide(deletePost, reason)).show();
    }

    private void decide(boolean deletePost, String reason) {
        busy = true; setActions(false);
        PostReports.decide(postId, deletePost, reason).addOnCompleteListener(task -> {
            if (binding == null) return;
            if (task.isSuccessful()) {
                Toast.makeText(requireContext(), "신고 처리를 완료했습니다.", Toast.LENGTH_SHORT).show();
                NavHostFragment.findNavController(this).navigateUp();
            } else {
                busy = false; setActions(true);
                Toast.makeText(requireContext(), task.getException() == null ? "처리에 실패했습니다."
                        : task.getException().getMessage(), Toast.LENGTH_LONG).show();
            }
        });
    }

    private void setActions(boolean enabled) {
        if (binding == null) return;
        binding.dismissPostReports.setEnabled(enabled);
        binding.deleteReportedPost.setEnabled(enabled);
    }

    @Override public void onDestroyView() { binding = null; super.onDestroyView(); }

    private final class ReportAdapter extends RecyclerView.Adapter<ReportAdapter.Holder> {
        @NonNull @Override public Holder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
            return new Holder(ItemPostReportBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
        }
        @Override public void onBindViewHolder(@NonNull Holder holder, int position) {
            DocumentSnapshot report = reports.get(position);
            holder.item.reportReason.setText(report.getString("reason"));
            holder.item.reportDetail.setText(report.getString("detail"));
            holder.item.reportDate.setText(report.getTimestamp("createdAt") == null ? ""
                    : new SimpleDateFormat("yyyy.MM.dd HH:mm", Locale.KOREA)
                    .format(report.getTimestamp("createdAt").toDate()));
        }
        @Override public int getItemCount() { return reports.size(); }
        final class Holder extends RecyclerView.ViewHolder {
            final ItemPostReportBinding item;
            Holder(ItemPostReportBinding item) { super(item.getRoot()); this.item = item; }
        }
    }
}
