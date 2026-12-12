package com.gymrats.ui.profile;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.AggregateSource;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.android.gms.tasks.Tasks;
import android.os.Handler;
import android.os.Looper;
import com.gymrats.R;
import com.gymrats.model.ProfileModule;
import com.gymrats.ui.auth.LoginActivity;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.time.LocalDate;
import java.util.Set;

import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.gymrats.ui.community.PostAdapter;
import java.util.Collections;

import android.annotation.SuppressLint;
import android.text.InputFilter;
import android.view.LayoutInflater;
import android.widget.EditText;
import androidx.appcompat.app.AlertDialog;
import com.google.android.gms.tasks.Task;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;
import java.util.function.Consumer;

import android.graphics.Bitmap;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.util.Log;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import com.bumptech.glide.Glide;
import com.bumptech.glide.request.target.CustomTarget;
import com.bumptech.glide.request.transition.Transition;
import java.io.ByteArrayOutputStream;

import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.view.Gravity;
import java.time.YearMonth;

import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import com.google.firebase.Timestamp;
import java.text.SimpleDateFormat;
import com.gymrats.ui.shop.ShopCatalog;

import com.gymrats.ui.shop.ShopFragment;

public class MyPageFragment extends Fragment {

    private static final int MONTHS = 6; // 최근 6개월까지 넘겨 볼 수 있음

    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private com.google.firebase.firestore.ListenerRegistration pointsListener;

    private TextView tvNickname, tvBio, tvFollowerCount, tvFollowingCount, tvPostCount;
    private TextView tvStreak, tvContributionTotal;
    private GridLayout gridContribution;

    private TextView tvCalendarMonth, btnPrevMonth, btnNextMonth;
    private Set<Long> attendedDays = Collections.emptySet();
    private YearMonth shownMonth = YearMonth.from(LocalDate.ofEpochDay(AttendanceRepository.today()));
    private LinearLayout moduleContainer;
    private int loadRequest;
    private final Handler loadHandler = new Handler(Looper.getMainLooper());
    private Runnable loadTimeout;

    // 내가 만든 운동법 카드에 보여줄 최근 글 개수 지정
    private static final int MY_POSTS_PREVIEW = 4;
    private PostAdapter myPostsAdapter;

    private static final int COLLECTION_PREVIEW = 4;
    private final BookmarkCollections bookmarkCollections = new BookmarkCollections();
    private BookmarkCollectionAdapter collectionsAdapter;

    private final TrophyRepository trophyRepository = new TrophyRepository();

    // 마지막으로 불러온 트로피 목록 (기록 보기 창에서 사용)
    private List<DocumentSnapshot> trophies = Collections.emptyList();

    private final AttendanceRepository attendanceRepository = new AttendanceRepository();

    private final ProfileEditor profileEditor = new ProfileEditor();
    // 지금 화면에 표시 중인 값 (입력 창을 열 때 기본값으로 넣음)
    private String currentNickname = "";
    private String currentBio = "";

    private String currentImagePath = null;
    private boolean uploadingPhoto = false;

    // 프로필 꾸미기 화면을 열고, "꾸미기 아이템"을 눌러 닫혔으면 상점의 내 아이템 탭으로 이동
    private final ActivityResultLauncher<Intent> customizeLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == ProfileCustomizeActivity.RESULT_OPEN_SHOP) {
                    Bundle args = new Bundle();
                    args.putString(ShopFragment.ARG_START_TAB, ShopFragment.OWNED_TAB);
                    NavHostFragment.findNavController(this).navigate(R.id.shopFragment, args);
                }
            });


    // 시스템 사진 선택기 (권한 요청 없이 사진 한 장 고르기)
    private final ActivityResultLauncher<PickVisualMediaRequest> pickPhoto =
            registerForActivityResult(new ActivityResultContracts.PickVisualMedia(), this::onPhotoPicked);


    // profileModules의 type → 화면의 카드 
    private final Map<String, View> moduleViews = new HashMap<>();

    public MyPageFragment() {
        super(R.layout.fragment_my_page);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        tvCalendarMonth = view.findViewById(R.id.tvCalendarMonth);
        btnPrevMonth = view.findViewById(R.id.btnPrevMonth);
        btnNextMonth = view.findViewById(R.id.btnNextMonth);
        btnPrevMonth.setOnClickListener(v -> moveMonth(-1));
        btnNextMonth.setOnClickListener(v -> moveMonth(1));

        tvNickname = view.findViewById(R.id.tvNickname);
        tvBio = view.findViewById(R.id.tvBio);
        tvFollowerCount = view.findViewById(R.id.tvFollowerCount);
        tvFollowingCount = view.findViewById(R.id.tvFollowingCount);
        tvPostCount = view.findViewById(R.id.tvPostCount);
        tvStreak = view.findViewById(R.id.tvStreak);
        tvContributionTotal = view.findViewById(R.id.tvContributionTotal);
        gridContribution = view.findViewById(R.id.gridContribution);
        moduleContainer = view.findViewById(R.id.moduleContainer);

        moduleViews.clear();
        moduleViews.put(ProfileModule.CONTRIBUTION, view.findViewById(R.id.cardContribution));

        moduleViews.put(ProfileModule.TROPHIES, view.findViewById(R.id.cardTrophies));
        moduleViews.put(ProfileModule.MY_POSTS, view.findViewById(R.id.cardMyPosts));
        moduleViews.put(ProfileModule.COLLECTIONS, view.findViewById(R.id.cardCollections));

        view.findViewById(R.id.btnEditProfile).setOnClickListener(v ->
                customizeLauncher.launch(new Intent(requireContext(), ProfileCustomizeActivity.class)));


        // 닉네임·소개를 누르면 바로 변경
        tvNickname.setOnClickListener(v -> editNickname());
        tvBio.setOnClickListener(v -> editBio());
        view.findViewById(R.id.ivProfile).setOnClickListener(v -> choosePhoto());
        view.findViewById(R.id.btnTrophyHistory).setOnClickListener(v -> showTrophyHistory());

        // 상점 열기
        view.findViewById(R.id.btnShop).setOnClickListener(v ->
                NavHostFragment.findNavController(this).navigate(R.id.shopFragment));

        view.findViewById(R.id.tvCollectionCount).setOnClickListener(v ->
                NavHostFragment.findNavController(this).navigate(R.id.bookmarkCollectionsFragment));

        view.findViewById(R.id.tvMyPostsAll).setOnClickListener(v ->
                NavHostFragment.findNavController(this).navigate(R.id.myPostsFragment));

        // 통계 줄: 게시글 → 내가 만든 운동법 목록, 댓글 → 내가 쓴 후기·댓글 목록
        view.findViewById(R.id.boxPostCount).setOnClickListener(v ->
                NavHostFragment.findNavController(this).navigate(R.id.myPostsFragment));
        view.findViewById(R.id.boxFollowerCount).setOnClickListener(v -> openFollowList(false));
        view.findViewById(R.id.boxFollowingCount).setOnClickListener(v -> openFollowList(true));
        view.findViewById(R.id.boxCommentCount).setOnClickListener(v ->
                NavHostFragment.findNavController(this).navigate(R.id.myCommentsFragment));

        // 내가 만든 운동법 카드: 커뮤니티와 같은 게시글 카드를 2열로 표시
        myPostsAdapter = new PostAdapter(postId -> MyPostsHelper.openPost(this, postId));
        RecyclerView rvMyPosts = view.findViewById(R.id.rvMyPosts);
        rvMyPosts.setLayoutManager(new GridLayoutManager(requireContext(), 2));
        rvMyPosts.setNestedScrollingEnabled(false);
        rvMyPosts.setAdapter(myPostsAdapter);

        // 북마크 컬렉션 카드: 미리보기 2열, 누르면 그 컬렉션 상세
        collectionsAdapter = new BookmarkCollectionAdapter(this::openCollection);
        RecyclerView rvCollections = view.findViewById(R.id.rvCollections);
        rvCollections.setLayoutManager(new GridLayoutManager(requireContext(), 2));
        rvCollections.setNestedScrollingEnabled(false);
        rvCollections.setAdapter(collectionsAdapter);


        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        TextView textEmail = view.findViewById(R.id.textEmail);
        if (user != null) {
            textEmail.setText(user.getEmail());
            pointsListener = db.collection("users").document(user.getUid()).addSnapshotListener((doc, error) -> {
                if (getView() != view || error != null || doc == null) return;
                Long points = doc.getLong("points");
                ((TextView) view.findViewById(R.id.tvPoints)).setText("🪙 "
                        + java.text.NumberFormat.getIntegerInstance(Locale.KOREA).format(points == null ? 0 : points) + " P");
            });
        }

        Button btnLogout = view.findViewById(R.id.btnLogout);
        btnLogout.setOnClickListener(v -> {
            FirebaseAuth.getInstance().signOut();
            Intent intent = new Intent(requireContext(), LoginActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
        });

        view.findViewById(R.id.btnRetryMyPage).setOnClickListener(v -> loadProfile());
    }

    @Override
    public void onResume() {
        super.onResume();
        // 프로필 꾸미기에서 저장하고 돌아왔을 때도 다시 읽도록 여기서 불러옴
        loadProfile();
    }

    private void loadProfile() {
        View view = getView();
        if (view == null) return;
        int request = ++loadRequest;
        cancelLoadTimeout();
        view.findViewById(R.id.scrollMyPageContent).setVisibility(View.GONE);
        view.findViewById(R.id.myPageLoadState).setVisibility(View.VISIBLE);
        view.findViewById(R.id.progressMyPage).setVisibility(View.VISIBLE);
        view.findViewById(R.id.btnRetryMyPage).setVisibility(View.GONE);
        ((TextView) view.findViewById(R.id.textMyPageLoadState)).setText(R.string.my_page_loading);
        String uid = FirebaseAuth.getInstance().getUid();
        if (uid == null) {
            showLoadError(view, R.string.my_page_user_missing);
            return;
        }
        var profileTask = db.collection("users").document(uid).get();
        var countTask = db.collection("posts").whereEqualTo("authorId", uid)
                .whereEqualTo("status", "published")
                .count().get(AggregateSource.SERVER);
        loadTimeout = () -> {
            if (getView() != view || request != loadRequest) return;
            loadRequest++;
            showLoadError(view, R.string.my_page_load_failed);
        };
        loadHandler.postDelayed(loadTimeout, 15000);

        // 두 조회가 끝난 뒤 저장된 구성으로 한 번에 표시
        Tasks.whenAllComplete(profileTask, countTask).addOnCompleteListener(done -> {
            if (!isAdded() || getView() != view || request != loadRequest) return;
            cancelLoadTimeout();
            if (!profileTask.isSuccessful()) {
                showLoadError(view, R.string.my_page_load_failed);
                return;
            }
            DocumentSnapshot doc = profileTask.getResult();
            if (doc == null || !doc.exists()) {
                showLoadError(view, R.string.my_page_user_missing);
                return;
            }
            bindProfile(doc);
            applyModules(ProfileModule.fromFirestore(doc.get("profileModules")));

            // 집계 조회 실패를 게시글 0개로 잘못 표시하지 않음
            tvPostCount.setText(countTask.isSuccessful() ? formatCount(countTask.getResult().getCount())
                    : getString(R.string.my_page_count_unavailable));
            view.findViewById(R.id.myPageLoadState).setVisibility(View.GONE);
            view.findViewById(R.id.scrollMyPageContent).setVisibility(View.VISIBLE);
            //프로필을 먼저 보여 준 뒤 따로 불러옴(게시글 조회가 늦거나 실패해도 화면은 일단 열림)
            loadMyPosts(view, request, uid);
            loadCommentCount(view, request, uid);
            loadCollections(view, request);
            loadTrophies(view, request);
            loadAttendance(view, request);
        });
    }

    // 내가 만든 운동법 카드: 통계는 전체(최대 50개)로 계산하고 카드에는 최근 4개만 표시
    private void openFollowList(boolean following) {
        Bundle args = new Bundle();
        args.putBoolean("following", following);
        NavHostFragment.findNavController(this).navigate(R.id.followListFragment, args);
    }

    private void loadMyPosts(View view, int request, String uid) {
        TextView stats = view.findViewById(R.id.tvMyPostsStats);
        stats.setText("운동법 불러오는 중…");
        MyPostsHelper.query(db, uid).get().addOnCompleteListener(task -> {
            //화면이 새로 바뀌었거나 새 요청이 있으면 현재 결과는 버림
            if (!isAdded() || getView() != view || request != loadRequest) return;
            if (!task.isSuccessful()) {
                myPostsAdapter.submitPosts(Collections.emptyList());
                stats.setText("운동법을 불러오지 못했습니다.");
                return;
            }
            List<DocumentSnapshot> posts = task.getResult().getDocuments();
            myPostsAdapter.submitPosts(posts.subList(0, Math.min(MY_POSTS_PREVIEW, posts.size())));
            stats.setText(posts.isEmpty() ? "아직 작성한 운동법이 없습니다." : MyPostsHelper.summary(posts));
        });
    }

    // 후기·댓글 수. 실패하면(색인·규칙 미설정 등) 0 대신 "—" 표시
    private void loadCommentCount(View view, int request, String uid) {
        TextView count = view.findViewById(R.id.tvCommentCount);
        MyCommentsHelper.countAll(db, uid).addOnCompleteListener(task -> {
            if (!isAdded() || getView() != view || request != loadRequest) return;
            count.setText(task.isSuccessful() ? formatCount(task.getResult())
                    : getString(R.string.my_page_count_unavailable));
        });
    }

    // 북마크 컬렉션 카드: 폴더 수와 미리보기(전체 저장 + 컬렉션, 최대 4장)
    private void loadCollections(View view, int request) {
        TextView count = view.findViewById(R.id.tvCollectionCount);
        bookmarkCollections.load().addOnCompleteListener(task -> {
            if (!isAdded() || getView() != view || request != loadRequest) return;
            if (!task.isSuccessful()) {
                collectionsAdapter.submitCards(Collections.emptyList());
                count.setText("— 폴더 ›");
                return;
            }
            List<BookmarkCollectionAdapter.Card> cards = BookmarkCollectionAdapter.cardsFrom(task.getResult());
            collectionsAdapter.submitCards(cards.subList(0, Math.min(COLLECTION_PREVIEW, cards.size())));
            count.setText(task.getResult().collections.size() + "개 폴더 ›");
        });
    }


    // 트로피 진열장: 금·은·동 개수만 표시, 프로필에는 받은 트로피 개수 배지
    private void loadTrophies(View view, int request) {
        View counts = view.findViewById(R.id.layoutTrophyCounts);
        TextView empty = view.findViewById(R.id.tvTrophyEmpty);
        TextView badge = view.findViewById(R.id.tvTrophyBadge);
        View history = view.findViewById(R.id.btnTrophyHistory);
        trophyRepository.syncAndLoad().addOnCompleteListener(task -> {
            if (!isAdded() || getView() != view || request != loadRequest) return;
            if (!task.isSuccessful()) {
                counts.setVisibility(View.GONE);
                empty.setText("트로피를 불러오지 못했습니다.");
                empty.setVisibility(View.VISIBLE);
                badge.setVisibility(View.GONE);
                history.setVisibility(View.GONE);
                return;
            }
            List<DocumentSnapshot> all = task.getResult();
            int[] byRank = TrophyRepository.counts(all);
            ((TextView) view.findViewById(R.id.tvGoldCount)).setText(byRank[1] + "개");
            ((TextView) view.findViewById(R.id.tvSilverCount)).setText(byRank[2] + "개");
            ((TextView) view.findViewById(R.id.tvBronzeCount)).setText(byRank[3] + "개");

            // 하나도 없으면 0개 세 칸 대신 안내 문구
            counts.setVisibility(all.isEmpty() ? View.GONE : View.VISIBLE);
            empty.setText("월드컵에서 1~3위를 하면 트로피를 받아요.");
            empty.setVisibility(all.isEmpty() ? View.VISIBLE : View.GONE);
            badge.setText("🏆 트로피 " + all.size() + "개");
            badge.setVisibility(all.isEmpty() ? View.GONE : View.VISIBLE);
            trophies = all;
            history.setVisibility(all.isEmpty() ? View.GONE : View.VISIBLE);
        });
    }

    // 수상 기록: 최신순, 줄을 누르면 출전했던 운동법 게시글로 이동
    private void showTrophyHistory() {
        List<DocumentSnapshot> list = trophies;
        if (list.isEmpty()) return;
        String[] medals = {"🏆", "🥇", "🥈", "🥉"};
        SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy.MM.dd", Locale.KOREA);

        CharSequence[] rows = new CharSequence[list.size()];
        for (int i = 0; i < list.size(); i++) {
            DocumentSnapshot trophy = list.get(i);
            Long rank = trophy.getLong("rank");
            int medal = rank == null || rank < 1 || rank > 3 ? 0 : rank.intValue();
            String title = trophy.getString("title");
            String rankLabel = trophy.getString("rankLabel");
            String postTitle = trophy.getString("postTitle");
            Timestamp wonAt = trophy.getTimestamp("wonAt");

            // 첫 줄: 메달 · 순위 · 월드컵 제목
            SpannableStringBuilder row = new SpannableStringBuilder();
            row.append(medals[medal]).append(" ")
                    .append(rankLabel == null ? "" : rankLabel).append(" · ")
                    .append(title == null || title.isEmpty() ? "이상형 월드컵" : title);
            // 둘째 줄(작은 회색): 출전 운동법 · 날짜
            int detailStart = row.length();
            row.append("\n").append(postTitle == null || postTitle.isEmpty() ? "출전 운동법" : postTitle);
            if (wonAt != null) row.append(" · ").append(dateFormat.format(wonAt.toDate()));
            row.setSpan(new RelativeSizeSpan(0.85f), detailStart, row.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            row.setSpan(new ForegroundColorSpan(Color.parseColor("#777777")), detailStart, row.length(),
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            rows[i] = row;
        }

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("수상 기록 " + list.size() + "개")
                .setItems(rows, (dialog, which) -> {
                    String postId = list.get(which).getString("postId");
                    if (postId != null && !postId.isEmpty() && !"null".equals(postId)) {
                        MyPostsHelper.openPost(this, postId);
                    }
                })
                .setNegativeButton("닫기", null)
                .show();
    }

    // 컬렉션 카드를 누르면 상세 화면으로 ("전체 저장"은 빈 ID)
    private void openCollection(BookmarkCollectionAdapter.Card card) {
        Bundle args = new Bundle();
        args.putString(CollectionDetailFragment.ARG_COLLECTION_ID,
                card.collectionId == null ? "" : card.collectionId);
        NavHostFragment.findNavController(this).navigate(R.id.collectionDetailFragment, args);
    }

    private void showLoadError(View view, int message) {
        view.findViewById(R.id.progressMyPage).setVisibility(View.GONE);
        view.findViewById(R.id.btnRetryMyPage).setVisibility(View.VISIBLE);
        ((TextView) view.findViewById(R.id.textMyPageLoadState)).setText(message);
    }

    private void cancelLoadTimeout() {
        if (loadTimeout != null) loadHandler.removeCallbacks(loadTimeout);
        loadTimeout = null;
    }

    @Override public void onDestroyView() {
        if (pointsListener != null) { pointsListener.remove(); pointsListener = null; }
        loadRequest++;
        cancelLoadTimeout();
        ProfileImageLoader.clear(requireView().findViewById(R.id.ivProfile));
        ((RecyclerView) requireView().findViewById(R.id.rvMyPosts)).setAdapter(null);
        myPostsAdapter = null;
        ((RecyclerView) requireView().findViewById(R.id.rvCollections)).setAdapter(null);
        collectionsAdapter = null;
        moduleViews.clear();
        super.onDestroyView();
    }

    private void bindProfile(DocumentSnapshot doc) {
        currentImagePath = doc.getString("profileImagePath");
        ProfileImageLoader.show(requireView().findViewById(R.id.ivProfile), currentImagePath);
        ShopCatalog.showFrame(requireView().findViewById(R.id.ivProfileFrame), doc);
        String nickname = doc.getString("nickname");
        currentNickname = nickname == null ? "" : nickname;
        tvNickname.setText(currentNickname.isEmpty() ? "닉네임을 정해 주세요" : currentNickname);
        String bio = doc.getString("bio");
        currentBio = bio == null ? "" : bio;
        tvBio.setText(currentBio.isEmpty() ? "소개를 입력해 보세요" : currentBio);
        tvFollowerCount.setText(formatCount(getLong(doc, "followerCount")));
        tvFollowingCount.setText(formatCount(getLong(doc, "followingCount")));
    }


    private void editNickname() {
        showTextDialog("닉네임 변경", "닉네임 (" + ProfileEditor.NICKNAME_MIN + "~" + ProfileEditor.NICKNAME_MAX + "자)",
                currentNickname, ProfileEditor.NICKNAME_MAX, profileEditor::updateNickname, saved -> {
                    currentNickname = saved;
                    tvNickname.setText(saved);
                });
    }

    private void editBio() {
        showTextDialog("한 줄 소개", "한 줄 소개 (비워도 됩니다)",
                currentBio, ProfileEditor.BIO_MAX, profileEditor::updateBio, saved -> {
                    currentBio = saved;
                    tvBio.setText(saved.isEmpty() ? "소개를 입력해 보세요" : saved);
                });
    }

    // 닉네임·소개 공용 입력 창: 저장이 끝날 때까지 닫지 않고, 실패하면 이유를 입력칸 아래에 표시
    @SuppressLint("InflateParams")
    private void showTextDialog(String title, String hint, String current, int maxLength,
                                java.util.function.Function<String, Task<Void>> saver, Consumer<String> onSaved) {
        View form = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_edit_profile_text, null);
        TextInputLayout layout = form.findViewById(R.id.inputProfileText);
        EditText input = form.findViewById(R.id.editProfileText);
        layout.setHint(hint);
        layout.setCounterMaxLength(maxLength);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(maxLength)});
        input.setText(current);
        input.setSelection(input.length());

        AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(title)
                .setView(form)
                .setNegativeButton("취소", null)
                // 잘못 입력했을 때 창이 닫히지 않도록 버튼 동작은 아래에서 직접 연결
                .setPositiveButton("저장", null)
                .create();

        dialog.setOnShowListener(shown -> {
            Button saveButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            saveButton.setOnClickListener(v -> {
                String text = input.getText() == null ? "" : input.getText().toString().trim();
                layout.setError(null);
                saveButton.setEnabled(false);
                saver.apply(text).addOnCompleteListener(task -> {
                    if (!isAdded()) return;
                    if (task.isSuccessful()) {
                        dialog.dismiss();
                        onSaved.accept(text);
                    } else {
                        saveButton.setEnabled(true);
                        Exception error = task.getException();
                        layout.setError(error instanceof IllegalArgumentException
                                ? error.getMessage() : "저장하지 못했습니다. 다시 시도해 주세요.");
                    }
                });
            });
        });
        dialog.show();
    }
    private void choosePhoto() {
        if (uploadingPhoto) return; // 올리는 중에는 다시 고르지 않음
        pickPhoto.launch(new PickVisualMediaRequest.Builder()
                .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                .build());
    }

    private void onPhotoPicked(@Nullable Uri uri) {
        if (uri == null || getView() == null) return; // 고르지 않고 닫은 경우
        uploadingPhoto = true;
        Toast.makeText(requireContext(), "사진을 올리는 중...", Toast.LENGTH_SHORT).show();

        // 원본은 너무 크니 512px 정사각형으로 줄여서 올림
        Glide.with(this).asBitmap().load(uri).override(512, 512).centerCrop()
                .into(new CustomTarget<Bitmap>() {
                    @Override
                    public void onResourceReady(@NonNull Bitmap bitmap, @Nullable Transition<? super Bitmap> transition) {
                        ByteArrayOutputStream out = new ByteArrayOutputStream();
                        bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out);
                        uploadPhoto(out.toByteArray());
                    }

                    @Override
                    public void onLoadFailed(@Nullable Drawable errorDrawable) {
                        uploadingPhoto = false;
                        if (isAdded()) Toast.makeText(requireContext(), "사진을 불러오지 못했습니다.", Toast.LENGTH_SHORT).show();
                    }

                    @Override
                    public void onLoadCleared(@Nullable Drawable placeholder) { }
                });
    }

    private void uploadPhoto(byte[] jpeg) {
        profileEditor.updatePhoto(jpeg, currentImagePath).addOnCompleteListener(task -> {
            uploadingPhoto = false;
            if (!isAdded() || getView() == null) return;
            if (task.isSuccessful()) {
                currentImagePath = task.getResult();
                ProfileImageLoader.show(requireView().findViewById(R.id.ivProfile), currentImagePath);
                Toast.makeText(requireContext(), "프로필 사진을 바꿨어요.", Toast.LENGTH_SHORT).show();
            } else {
                Log.w("ProfileEditor", "프로필 사진 변경 실패", task.getException());
                Toast.makeText(requireContext(), "사진을 저장하지 못했습니다. 다시 시도해 주세요.", Toast.LENGTH_SHORT).show();
            }
        });
    }

    // 카드를 저장된 순서대로 다시 넣고, 꺼 둔 모듈은 숨깁
    private void applyModules(List<ProfileModule> modules) {
        moduleContainer.removeAllViews();
        for (ProfileModule module : modules) {
            View card = moduleViews.get(module.getType());
            if (card == null) continue;
            card.setVisibility(module.isVisible() ? View.VISIBLE : View.GONE);
            moduleContainer.addView(card);
        }
    }

    // 출석 달력: 최근 6개월 출석 기록을 한 번에 읽어 두고, 달을 넘길 때는 다시 조회하지 않음
    private void loadAttendance(View view, int request) {
        long today = AttendanceRepository.today();
        YearMonth thisMonth = YearMonth.from(LocalDate.ofEpochDay(today));
        long firstDay = thisMonth.minusMonths(MONTHS - 1).atDay(1).toEpochDay();
        tvContributionTotal.setText("출석 기록 불러오는 중…");

        attendanceRepository.attendedDays(firstDay, today).addOnCompleteListener(task -> {
            if (request != loadRequest || getView() == null) return;
            if (!task.isSuccessful()) {
                Log.w("Attendance", "출석 기록 조회 실패", task.getException());
                attendedDays = Collections.emptySet();
                showCalendar();
                tvContributionTotal.setText("출석 기록을 불러오지 못했습니다.");
                tvStreak.setText("");
                return;
            }
            attendedDays = task.getResult();
            tvStreak.setText(AttendanceRepository.streak(attendedDays, today) + "일 연속 출석");
            showCalendar();
        });
    }

    // ‹ › 버튼: 이번 달 ~ 5개월 전까지만 이동
    private void moveMonth(int delta) {
        YearMonth thisMonth = YearMonth.from(LocalDate.ofEpochDay(AttendanceRepository.today()));
        YearMonth target = shownMonth.plusMonths(delta);
        if (target.isAfter(thisMonth) || target.isBefore(thisMonth.minusMonths(MONTHS - 1))) return;
        shownMonth = target;
        showCalendar();
    }

    private void showCalendar() {
        long today = AttendanceRepository.today();
        YearMonth thisMonth = YearMonth.from(LocalDate.ofEpochDay(today));
        int green = Color.parseColor("#3F8F4E");

        tvCalendarMonth.setText(shownMonth.getYear() + "년 " + shownMonth.getMonthValue() + "월");
        boolean canPrev = shownMonth.isAfter(thisMonth.minusMonths(MONTHS - 1));
        boolean canNext = shownMonth.isBefore(thisMonth);
        btnPrevMonth.setEnabled(canPrev);
        btnPrevMonth.setAlpha(canPrev ? 1f : 0.3f);
        btnNextMonth.setEnabled(canNext);
        btnNextMonth.setAlpha(canNext ? 1f : 0.3f);

        gridContribution.removeAllViews();
        // 요일 머리글
        for (String name : new String[]{"일", "월", "화", "수", "목", "금", "토"}) {
            TextView header = calendarCell(name, 24);
            header.setTextColor(Color.parseColor("#999999"));
            header.setTextSize(11);
            gridContribution.addView(header);
        }
        // 1일 앞의 빈칸 (일요일=0칸 … 토요일=6칸)
        int blanks = shownMonth.atDay(1).getDayOfWeek().getValue() % 7;
        for (int i = 0; i < blanks; i++) gridContribution.addView(calendarCell("", 36));

        int attendedCount = 0;
        for (int d = 1; d <= shownMonth.lengthOfMonth(); d++) {
            long day = shownMonth.atDay(d).toEpochDay();
            TextView cell = calendarCell(String.valueOf(d), 36);
            if (attendedDays.contains(day)) {
                cell.setBackground(dayCircle(green, 0));          // 출석한 날
                cell.setTextColor(Color.WHITE);
                attendedCount++;
            } else if (day == today) {
                cell.setBackground(dayCircle(Color.TRANSPARENT, green)); // 오늘 (아직 출석 전)
            } else if (day > today) {
                cell.setTextColor(Color.parseColor("#C4C7CC"));   // 아직 안 온 날
            }
            gridContribution.addView(cell);
        }
        tvContributionTotal.setText(shownMonth.getMonthValue() + "월 · " + attendedCount + "일 출석");
    }

    // 달력 한 칸: 가로는 7칸이 카드 너비를 똑같이 나눠 가짐
    private TextView calendarCell(String text, int heightDp) {
        TextView cell = new TextView(requireContext());
        GridLayout.LayoutParams lp = new GridLayout.LayoutParams(
                GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f));
        lp.width = 0;
        lp.height = dp(heightDp);
        cell.setLayoutParams(lp);
        cell.setGravity(Gravity.CENTER);
        cell.setTextSize(12);
        cell.setTextColor(Color.parseColor("#333333"));
        cell.setText(text);
        return cell;
    }

    // 칸 가운데에 놓이는 동그라미 (칸이 가로로 길어도 찌그러지지 않게 크기 고정)
    private android.graphics.drawable.Drawable dayCircle(int fillColor, int strokeColor) {
        GradientDrawable oval = new GradientDrawable();
        oval.setShape(GradientDrawable.OVAL);
        oval.setColor(fillColor);
        if (strokeColor != 0) oval.setStroke(dp(2), strokeColor);
        LayerDrawable layer = new LayerDrawable(new android.graphics.drawable.Drawable[]{oval});
        layer.setLayerSize(0, dp(30), dp(30));
        layer.setLayerGravity(0, Gravity.CENTER);
        return layer;
    }

    private static long getLong(DocumentSnapshot doc, String field) {
        Long value = doc.getLong(field);
        return value == null ? 0 : value;
    }

    private static String formatCount(long n) {
        if (n >= 1000) return String.format(Locale.US, "%.1fK", n / 1000.0).replace(".0K", "K");
        return String.valueOf(n);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
