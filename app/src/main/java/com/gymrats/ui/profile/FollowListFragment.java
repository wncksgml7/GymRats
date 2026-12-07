package com.gymrats.ui.profile;

import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.ListView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.gymrats.R;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

public class FollowListFragment extends Fragment {
    public FollowListFragment() {
        super(R.layout.fragment_follow_list);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        super.onViewCreated(view, state);
        boolean following = requireArguments().getBoolean("following");
        TextView title = view.findViewById(R.id.followListTitle);
        title.setText(following ? "팔로잉" : "팔로워");
        view.findViewById(R.id.btnBackFollowList).setOnClickListener(v ->
                requireActivity().getOnBackPressedDispatcher().onBackPressed());
        view.findViewById(R.id.btnRetryFollowList).setOnClickListener(v -> load(view, following));
        load(view, following);
    }

    void load(View view, boolean following) {
        String uid = FirebaseAuth.getInstance().getUid();
        showState(view, "목록을 불러오는 중…", true, false);
        if (uid == null) {
            showState(view, "로그인이 필요합니다.", false, false);
            return;
        }
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        db.collection("users").document(uid).collection(following ? "following" : "followers")
                .get().addOnCompleteListener(result -> {
                    if (getView() != view) return;
                    if (!result.isSuccessful()) {
                        showState(view, "목록을 불러오지 못했습니다.", false, true);
                        return;
                    }
                    List<String> ids = new ArrayList<>();
                    for (DocumentSnapshot member : result.getResult()) ids.add(member.getId());
                    TextView summary = view.findViewById(R.id.tvFollowListSummary);
                    summary.setText((following ? "팔로잉 " : "팔로워 ") + ids.size() + "명");
                    if (ids.isEmpty()) {
                        showState(view, following ? "아직 팔로우한 회원이 없습니다." : "아직 팔로워가 없습니다.", false, false);
                        return;
                    }
                    loadNames(view, db, ids);
                });
    }

    private void loadNames(View view, FirebaseFirestore db, List<String> ids) {
        List<Task<DocumentSnapshot>> queries = new ArrayList<>();
        for (String id : ids) {
            queries.add(db.collection("publicProfiles").document(id).get());
        }
        Tasks.whenAll(queries).addOnCompleteListener(result -> {
            if (getView() != view) return;
            if (!result.isSuccessful()) {
                showState(view, "회원 정보를 불러오지 못했습니다.", false, true);
                return;
            }
            List<String> rows = new ArrayList<>();
            for (Task<DocumentSnapshot> query : queries) {
                String name = query.getResult().getString("nickname");
                rows.add(name == null || name.trim().isEmpty() ? "닉네임 미설정" : name);
            }
            showMembers(view, rows, position -> {
                Uri profile = Uri.parse("gymrats://author").buildUpon()
                        .appendPath(ids.get(position)).build();
                NavHostFragment.findNavController(this).navigate(profile);
            });
        });
    }

    void showMembers(View view, List<String> rows, IntConsumer openMember) {
        ListView list = view.findViewById(R.id.followListMembers);
        list.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_list_item_1, rows));
        list.setOnItemClickListener((parent, row, position, id) -> openMember.accept(position));
        view.findViewById(R.id.followListState).setVisibility(View.GONE);
    }

    private void showState(View view, String message, boolean loading, boolean retry) {
        view.findViewById(R.id.followListState).setVisibility(View.VISIBLE);
        view.findViewById(R.id.progressFollowList).setVisibility(loading ? View.VISIBLE : View.GONE);
        view.findViewById(R.id.btnRetryFollowList).setVisibility(retry ? View.VISIBLE : View.GONE);
        ((TextView) view.findViewById(R.id.textFollowListState)).setText(message);
    }
}
