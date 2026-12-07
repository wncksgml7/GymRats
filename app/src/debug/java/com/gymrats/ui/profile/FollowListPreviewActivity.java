package com.gymrats.ui.profile;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentContainerView;

import com.gymrats.R;

import java.util.Arrays;
import java.util.List;

/** 로그인 없이 프로필 숫자와 팔로우 목록을 확인하는 디버그 전용 화면. */
public class FollowListPreviewActivity extends AppCompatActivity {
    private static final List<String> FOLLOWERS = Arrays.asList("운동하는 민수", "러너 지수", "헬스 초보");
    private static final List<String> FOLLOWING = Arrays.asList("윤종", "주말 러너");

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        FragmentContainerView container = new FragmentContainerView(this);
        container.setId(R.id.fragmentContainer);
        setContentView(container);
        if (getSupportFragmentManager().findFragmentById(R.id.fragmentContainer) == null) {
            getSupportFragmentManager().beginTransaction()
                    .replace(R.id.fragmentContainer, new CountsFragment()).commitNow();
        }
    }

    public static class CountsFragment extends Fragment {
        public CountsFragment() {
            super(R.layout.fragment_preview_follow_counts);
        }

        @Override
        public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
            super.onViewCreated(view, state);
            ((TextView) view.findViewById(R.id.tvFollowerCount)).setText(String.valueOf(FOLLOWERS.size()));
            ((TextView) view.findViewById(R.id.tvFollowingCount)).setText(String.valueOf(FOLLOWING.size()));
            view.findViewById(R.id.boxFollowerCount).setOnClickListener(v -> open(false));
            view.findViewById(R.id.boxFollowingCount).setOnClickListener(v -> open(true));
        }

        private void open(boolean following) {
            Bundle args = new Bundle();
            args.putBoolean("following", following);
            MembersFragment members = new MembersFragment();
            members.setArguments(args);
            getParentFragmentManager().beginTransaction()
                    .replace(R.id.fragmentContainer, members).addToBackStack(null).commit();
        }
    }

    public static class MembersFragment extends FollowListFragment {
        @Override
        void load(View view, boolean following) {
            List<String> members = following ? FOLLOWING : FOLLOWERS;
            TextView summary = view.findViewById(R.id.tvFollowListSummary);
            summary.setText((following ? "팔로잉 " : "팔로워 ") + members.size() + "명");
            showMembers(view, members, position -> {
                Bundle args = new Bundle();
                args.putString("nickname", members.get(position));
                SampleProfileFragment profile = new SampleProfileFragment();
                profile.setArguments(args);
                getParentFragmentManager().beginTransaction()
                        .replace(R.id.fragmentContainer, profile).addToBackStack(null).commit();
            });
        }
    }

    public static class SampleProfileFragment extends Fragment {
        public SampleProfileFragment() {
            super(R.layout.fragment_author_profile);
        }

        @Override
        public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
            super.onViewCreated(view, state);
            ((TextView) view.findViewById(R.id.textAuthorNickname))
                    .setText(requireArguments().getString("nickname"));
            ((TextView) view.findViewById(R.id.textAuthorFollowCounts)).setText("미리보기 프로필");
            view.findViewById(R.id.moduleContainer).setVisibility(View.GONE);
            view.findViewById(R.id.btnFollowAuthor).setVisibility(View.GONE);
            view.findViewById(R.id.btnBack).setOnClickListener(v ->
                    getParentFragmentManager().popBackStack());
        }
    }
}
