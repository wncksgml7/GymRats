package com.gymrats.ui.community;

import android.os.Bundle;
import android.net.Uri;
import android.text.TextUtils;
import android.util.Log;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;

import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.storage.FirebaseStorage;
import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;
import com.gymrats.R;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.PopupMenu;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import com.gymrats.ui.shop.ShopCatalog;

@androidx.annotation.OptIn(markerClass = UnstableApi.class)
public class PostDetailFragment extends Fragment {

    public static final String ARG_POST_ID = "postId";
    private static final String TAG = "PostDetailFragment";
    private ExoPlayer player;
    private PlayerView playerView;
    private String videoPath;
    private Uri videoUri;
    private long playbackPosition;
    private boolean playWhenReady;
    private boolean started;
    private boolean resolvingVideo;
    private int videoRequest;
    private boolean postLoaded;
    private VideoPlaybackCache playbackCache;
    private PostDiscussion discussion;
    private PostInteractions repository;
    private android.app.Dialog fullscreenDialog;
    private android.view.ViewGroup videoParent;
    private android.view.ViewGroup.LayoutParams videoLayout;
    protected ExoPlayer createPlayer() {
        return VideoPlayerFactory.create(requireContext());
    }
    protected PostInteractions createRepository() { return new PostInteractions(); }
    protected com.google.android.gms.tasks.Task<Uri> resolveVideoUri(String path) {
        return FirebaseStorage.getInstance().getReference().child(path).getDownloadUrl();
    }

    public PostDetailFragment() {
        super(R.layout.fragment_post_detail);
    }

    @Override
    public void onViewCreated(
            @NonNull View view,
            @Nullable Bundle savedInstanceState
    ) {
        super.onViewCreated(view, savedInstanceState);
        postLoaded = false;
        repository = createRepository();
        Button reviewButton = view.findViewById(R.id.btnWriteReview);
        reviewButton.setPaddingRelative(PostDetailUi.dp(requireContext(), 12), PostDetailUi.dp(requireContext(), 8),
                PostDetailUi.dp(requireContext(), 12), PostDetailUi.dp(requireContext(), 8));
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(view, (v, insets) -> {
            androidx.core.graphics.Insets bars = insets.getInsets(
                    androidx.core.view.WindowInsetsCompat.Type.systemBars()
                    | androidx.core.view.WindowInsetsCompat.Type.ime());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        androidx.core.view.ViewCompat.requestApplyInsets(view);
        playbackCache = new ViewModelProvider(this).get(VideoPlaybackCache.class);
        playerView = view.findViewById(R.id.postVideoPlayer);
        playerView.setShutterBackgroundColor(android.graphics.Color.parseColor("#171B23"));
        playerView.findViewById(R.id.btnVideoPlayPause).setOnClickListener(v -> {
            if (player == null) return;
            if (player.getPlayWhenReady()) player.pause();
            else {
                if (player.getPlaybackState() == Player.STATE_ENDED) player.seekTo(0);
                player.play();
            }
        });
        playerView.findViewById(R.id.btnVideoVolume).setOnClickListener(v -> {
            if (player == null) return;
            boolean mute = player.getVolume() > 0;
            player.setVolume(mute ? 0 : 1);
            v.setAlpha(mute ? .45f : 1f);
            v.setContentDescription(mute ? "음소거 해제" : "음소거");
        });
        playerView.findViewById(R.id.btnVideoFullscreen).setOnClickListener(v -> toggleFullscreen());
        if (savedInstanceState != null) {
            playbackPosition = savedInstanceState.getLong("videoPosition", 0);
            playWhenReady = savedInstanceState.getBoolean("videoPlaying", false);
            videoPath = savedInstanceState.getString("videoPath");
        }
        view.findViewById(R.id.btnRetryVideo).setOnClickListener(v -> {
            releasePlayer();
            videoUri = null;
            resolveVideo(view);
        });

        // 이전 피드 화면으로 복귀
        view.findViewById(R.id.btnBack).setOnClickListener(v ->
                NavHostFragment.findNavController(this)
                        .popBackStack()
        );

        // 목록에서 전달받은 게시글 ID 확인
        Bundle arguments = getArguments();
        String postId = arguments == null
                ? null
                : arguments.getString(ARG_POST_ID);

        if (postId == null || postId.trim().isEmpty()) {
            showError(view, "게시글 정보를 확인할 수 없습니다.");
            return;
        }

        discussion = new PostDiscussion(this, view, postId, repository);
        loadPost(view, postId);
    }

    private void loadPost(View view, String postId) {
        // 선택한 게시글 문서 하나 조회
        repository.post(postId)
                .get()
                .addOnCompleteListener(task -> {
                    // 화면을 떠났거나 새로 생성된 경우 이전 View 접근 방지
                    if (!isAdded() || getView() != view) {
                        return;
                    }

                    if (!task.isSuccessful()) {
                        Log.e(
                                TAG,
                                "게시글 상세 조회 실패",
                                task.getException()
                        );

                        showError(
                                view,
                                "게시글을 불러올 수 없습니다. 삭제되었거나 접근할 수 없는 글일 수 있습니다."
                        );
                        return;
                    }

                    DocumentSnapshot post = task.getResult();

                    if (post == null || !post.exists()) {
                        showError(view, "존재하지 않는 게시글입니다.");
                        return;
                    }

                    if ("deleted".equals(post.getString("status"))) {
                        showError(view, "삭제된 게시글입니다.");
                        return;
                    }

                    showPost(view, post);
                });
    }

    private void showPost(View view, DocumentSnapshot post) {
        postLoaded = true;
        setText(view, R.id.textDetailDate, post.getTimestamp("createdAt") == null ? ""
                : new java.text.SimpleDateFormat("yyyy.MM.dd", Locale.KOREA)
                        .format(post.getTimestamp("createdAt").toDate()));
        // 제목, 운동 설명과 주의사항 표시
        setText(view, R.id.textDetailTitle,
                getText(post, "title"));

        setText(view, R.id.textDetailDescription,
                getText(post, "description"));

        String precaution = getText(post, "precaution");
        view.findViewById(R.id.detailPrecautionSection).setVisibility(precaution.trim().isEmpty() ? View.GONE : View.VISIBLE);
        setText(view, R.id.textDetailViews, String.valueOf(PostInteractions.count(post, "viewCount")));
        view.findViewById(R.id.btnPostMore).setOnClickListener(v -> {
            PopupMenu menu = new PopupMenu(new androidx.appcompat.view.ContextThemeWrapper(requireContext(), R.style.GymRatsPostPopupTheme), v);
            boolean owner = repository.userId() != null && repository.userId().equals(post.getString("authorId"));
            if (owner) {
                menu.getMenu().add("수정").setOnMenuItemClickListener(item -> { editPost(post); return true; });
                menu.getMenu().add("삭제").setOnMenuItemClickListener(item -> { deletePost(post); return true; });
            }
            menu.getMenu().add("신고하기").setOnMenuItemClickListener(item -> {
                PostReportDialogFragment.forPost(post.getId()).show(getChildFragmentManager(), "postReport"); return true;
            });
            if (Boolean.TRUE.equals(v.getTag(R.id.btnPostMore)))
                menu.getMenu().add("신고 관리하기").setOnMenuItemClickListener(item -> { openReportManagement(post.getId()); return true; });
            menu.show();
        });

        PostReports.isOperator().addOnSuccessListener(operator -> {
            if (operator && isAdded() && getView() == view)
                view.findViewById(R.id.btnPostMore).setTag(R.id.btnPostMore, true);
        });

        setText(
                view,
                R.id.textDetailPrecaution,
                precaution.trim().isEmpty()
                        ? "등록된 주의사항이 없습니다."
                        : precaution
        );

        // DB의 분류 ID를 한글 표시 이름으로 변환
        String primaryId = post.getString("primaryBodyPartId");

        ArrayList<String> targets = new ArrayList<>();
        if (primaryId != null) targets.add(getLabel(primaryId));
        Object secondary = post.get("secondaryBodyPartId");
        if (secondary instanceof List<?>) {
            for (Object id : (List<?>) secondary) {
                if (id instanceof String && !targets.contains(getLabel((String) id))) targets.add(getLabel((String) id));
            }
        }
        setText(view, R.id.textDetailPrimaryBodyPart, targets.isEmpty() ? "미지정" : TextUtils.join(", ", targets));

        setText(
                view,
                R.id.textDetailEquipment,
                getLabels(post.get("equipmentIds"))
        );

        // 좋아요와 별점 집계 표시
        Long likeCount = post.getLong("likeCount");
        Long reviewCount = post.getLong("reviewCount");
        Double ratingAverage = post.getDouble("ratingAverage");

        Long commentCount = post.getLong("commentCount");
        long likes = likeCount == null ? 0L : likeCount;
        long comments = commentCount == null ? 0L : commentCount;
        double rating = ratingAverage == null ? 0.0 : ratingAverage;
        setText(view, R.id.textDetailLikes, "좋아요 " + likes);
        setText(view, R.id.textDetailRating, String.format(Locale.KOREA, "%.1f", rating));
        view.findViewById(R.id.textDetailLikes).setContentDescription(getString(R.string.post_likes_description, likes));
        view.findViewById(R.id.textDetailRating).setContentDescription(getString(
                R.string.post_rating_description, rating, reviewCount == null ? 0L : reviewCount));

        view.findViewById(R.id.progressPostDetail)
                .setVisibility(View.GONE);
        view.findViewById(R.id.textDetailMessage)
                .setVisibility(View.GONE);
        view.findViewById(R.id.scrollPostDetail)
                .setVisibility(View.VISIBLE);
        // 게시글 작성자의 공개 정보 조회
        loadAuthor(view, post.getString("authorId"));
        String path = post.getString("videoPath");
        if (videoPath != null && !videoPath.equals(path)) {
            releasePlayer();
            videoUri = null;
            playbackPosition = 0;
            playWhenReady = false;
        }
        videoPath = path;
        if (path == null || path.isEmpty()) {
            playerView.setVisibility(View.GONE);
            setVideoStatus(view, R.string.post_video_missing, false);
        } else {
            playerView.setVisibility(View.VISIBLE);
            resolveVideo(view);
        }
    }
    private void editPost(DocumentSnapshot post) {
        LinearLayout fields = new LinearLayout(requireContext());
        fields.setOrientation(LinearLayout.VERTICAL);
        fields.setPadding(PostDetailUi.dp(requireContext(), 20), 0, PostDetailUi.dp(requireContext(), 20), 0);
        com.gymrats.ui.common.EditFieldLabel.add(fields, "제목");
        EditText title = new EditText(requireContext()); title.setHint("제목"); title.setText(post.getString("title")); fields.addView(title);
        com.gymrats.ui.common.EditFieldLabel.add(fields, "내용");
        EditText description = new EditText(requireContext()); description.setHint("설명"); description.setText(post.getString("description")); fields.addView(description);
        com.gymrats.ui.common.EditFieldLabel.add(fields, "주의사항");
        EditText precaution = new EditText(requireContext()); precaution.setHint("주의사항"); precaution.setText(post.getString("precaution")); fields.addView(precaution);
        AlertDialog dialog = new AlertDialog.Builder(requireContext()).setTitle("게시글 수정").setView(fields)
                .setNegativeButton("취소", null).setPositiveButton("저장", null).create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v ->
                repository.editPost(post.getId(), title.getText().toString(), description.getText().toString(), precaution.getText().toString())
                        .addOnCompleteListener(result -> {
                            if (!isAdded()) return;
                            if (result.isSuccessful()) {
                                dialog.dismiss();
                                repository.post(post.getId()).get().addOnSuccessListener(updated -> {
                                    if (isAdded() && getView() != null) showPost(requireView(), updated);
                                });
                            }
                            else android.widget.Toast.makeText(requireContext(), "게시글을 수정하지 못했습니다.", android.widget.Toast.LENGTH_SHORT).show();
                        })));
        dialog.show();
    }
    private void deletePost(DocumentSnapshot post) {
        new AlertDialog.Builder(requireContext()).setMessage("게시글을 삭제할까요? 피드에서 숨겨집니다. 이미 확정된 월드컵의 후보 영상과 대진, 투표·순위·수상 기록은 유지됩니다.")
                .setNegativeButton("취소", null).setPositiveButton("삭제", (dialog, which) ->
                        repository.deletePost(post.getId()).addOnCompleteListener(result -> {
                            if (!isAdded()) return;
                            if (result.isSuccessful()) NavHostFragment.findNavController(this).popBackStack();
                            else {
                                Log.e(TAG, "Post deletion failed", result.getException());
                                android.widget.Toast.makeText(requireContext(), deleteError(result.getException()), android.widget.Toast.LENGTH_LONG).show();
                            }
                        })).show();
    }
    private String deleteError(Exception error) {
        if (error instanceof com.google.firebase.firestore.FirebaseFirestoreException
                && ((com.google.firebase.firestore.FirebaseFirestoreException) error).getCode()
                == com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED)
            return "Firebase 규칙이 게시글 삭제를 거부했습니다. 작성자 수정 권한을 확인해 주세요.";
        return error == null ? "게시글을 삭제하지 못했습니다." : "게시글 삭제 실패: " + error.getMessage();
    }

    private void openReportManagement(String postId) {
        Bundle args = new Bundle(); args.putString("postId", postId);
        NavHostFragment.findNavController(this).navigate(R.id.postReportManagementFragment, args);
    }

    private void resolveVideo(View view) {
        if (videoPath == null || videoPath.isEmpty() || resolvingVideo) return;
        if (videoUri != null) {
            initializePlayer();
            return;
        }
        resolvingVideo = true;
        int request = ++videoRequest;
        setVideoStatus(view, R.string.post_video_loading, false);
        resolveVideoUri(videoPath)
                .addOnCompleteListener(task -> {
                    if (request != videoRequest || getView() != view) return;
                    resolvingVideo = false;
                    if (!task.isSuccessful()) {
                        Log.w(TAG, "동영상 주소 조회 실패", task.getException());
                        setVideoStatus(view, R.string.post_video_failed, true);
                        return;
                    }
                    videoUri = task.getResult();
                    initializePlayer();
                });
    }

    private void initializePlayer() {
        View view = getView();
        if (!started || !postLoaded || view == null || playerView == null || videoUri == null || player != null) return;
        ExoPlayer current = createPlayer();
        player = current;
        current.setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true);
        current.setHandleAudioBecomingNoisy(true);
        playerView.setPlayer(current);
        current.addListener(new Player.Listener() {
            @Override
            public void onPlaybackStateChanged(int state) {
                if (player != current || getView() != view) return;
                if (state == Player.STATE_READY || state == Player.STATE_ENDED) {
                    if (current.getDuration() <= 0) {
                        if (videoUri != null && !"file".equals(videoUri.getScheme())) {
                            prepareLocalPlayback(view);
                        } else {
                            setVideoStatus(view, R.string.post_video_failed, true);
                        }
                        return;
                    }
                    view.findViewById(R.id.textVideoPlaybackStatus).setVisibility(View.GONE);
                    view.findViewById(R.id.btnRetryVideo).setVisibility(View.GONE);
                }
            }

            @Override
            public void onIsPlayingChanged(boolean playing) {
                if (player == current && playerView != null) {
                    playerView.setKeepScreenOn(playing);
                    android.widget.ImageButton button = playerView.findViewById(R.id.btnVideoPlayPause);
                    button.setImageResource(playing ? R.drawable.detail_ic_pause : R.drawable.detail_ic_play);
                    button.setContentDescription(playing ? "일시정지" : "재생");
                }
            }

            @Override
            public void onPlayerError(@NonNull PlaybackException error) {
                if (player != current || getView() != view) return;
                Log.w(TAG, "동영상 재생 실패", error);
                setVideoStatus(view, R.string.post_video_failed, true);
            }
        });
        setVideoStatus(view, R.string.post_video_loading, false);
        current.setMediaItem(MediaItem.fromUri(videoUri));
        current.seekTo(playbackPosition);
        current.setPlayWhenReady(playWhenReady);
        current.prepare();
        playerView.showController();
    }

    private void prepareLocalPlayback(View view) {
        releasePlayer();
        videoUri = null;
        resolvingVideo = true;
        int request = ++videoRequest;
        setVideoStatus(view, R.string.post_video_preparing, false);
        playbackCache.prepare(videoPath).addOnCompleteListener(task -> {
            if (request != videoRequest || getView() != view) return;
            resolvingVideo = false;
            if (!task.isSuccessful()) {
                Log.w(TAG, "기존 영상 재생 준비 실패", task.getException());
                setVideoStatus(view, R.string.post_video_failed, true);
                return;
            }
            videoUri = task.getResult();
            initializePlayer();
        });
    }

    private void setVideoStatus(View view, int message, boolean retry) {
        TextView status = view.findViewById(R.id.textVideoPlaybackStatus);
        status.setText(message);
        status.setVisibility(View.VISIBLE);
        view.findViewById(R.id.btnRetryVideo).setVisibility(retry ? View.VISIBLE : View.GONE);
    }

    private void toggleFullscreen() {
        if (fullscreenDialog != null) { fullscreenDialog.dismiss(); return; }
        if (playerView == null) return;
        videoParent = (android.view.ViewGroup) playerView.getParent();
        videoLayout = playerView.getLayoutParams();
        videoParent.removeView(playerView);
        fullscreenDialog = new android.app.Dialog(requireContext(), android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        fullscreenDialog.setContentView(playerView, new android.view.ViewGroup.LayoutParams(-1, -1));
        fullscreenDialog.setOnDismissListener(dialog -> {
            if (playerView != null && videoParent != null) {
                ((android.view.ViewGroup) playerView.getParent()).removeView(playerView);
                videoParent.addView(playerView, videoLayout);
            }
            fullscreenDialog = null;
        });
        fullscreenDialog.show();
        fullscreenDialog.getWindow().setLayout(-1, -1);
        androidx.core.view.WindowInsetsControllerCompat bars = androidx.core.view.WindowCompat.getInsetsController(
                fullscreenDialog.getWindow(), fullscreenDialog.getWindow().getDecorView());
        bars.setSystemBarsBehavior(androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        bars.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars());
        playerView.showController();
    }

    private void releasePlayer() {
        if (player == null) return;
        playbackPosition = player.getCurrentPosition();
        playWhenReady = player.getPlayWhenReady();
        if (playerView != null) {
            playerView.setKeepScreenOn(false);
            playerView.setPlayer(null);
        }
        ExoPlayer previous = player;
        player = null;
        previous.release();
    }

    @Override
    public void onStart() {
        super.onStart();
        started = true;
        if (discussion != null) discussion.start();
        initializePlayer();
    }

    @Override
    public void onStop() {
        started = false;
        if (discussion != null) discussion.stop();
        releasePlayer();
        super.onStop();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle state) {
        super.onSaveInstanceState(state);
        state.putLong("videoPosition", player == null ? playbackPosition : player.getCurrentPosition());
        state.putBoolean("videoPlaying", player == null ? playWhenReady : player.getPlayWhenReady());
        state.putString("videoPath", videoPath);
    }

    @Override
    public void onDestroyView() {
        if (fullscreenDialog != null) fullscreenDialog.dismiss();
        if (discussion != null) discussion.stop();
        discussion = null;
        videoRequest++;
        resolvingVideo = false;
        releasePlayer();
        playerView = null;
        super.onDestroyView();
    }

    private void showError(View view, String message) {
        postLoaded = false;
        releasePlayer();
        // 로딩을 끝내고 실패 안내 표시
        view.findViewById(R.id.progressPostDetail)
                .setVisibility(View.GONE);
        view.findViewById(R.id.scrollPostDetail)
                .setVisibility(View.GONE);

        TextView messageView =
                view.findViewById(R.id.textDetailMessage);

        messageView.setText(message);
        messageView.setVisibility(View.VISIBLE);
    }

    private void setText(View view, int id, String value) {
        TextView textView = view.findViewById(id);
        textView.setText(value);
    }

    private String getText(DocumentSnapshot post, String field) {
        String value = post.getString(field);
        return value == null ? "" : value;
    }

    private String getLabels(Object value) {
        // 배열 필드를 읽어 표시 이름 목록으로 구성
        if (!(value instanceof List<?>)) {
            return "없음";
        }

        ArrayList<String> labels = new ArrayList<>();

        for (Object item : (List<?>) value) {
            if (item instanceof String) {
                labels.add(getLabel((String) item));
            }
        }

        return labels.isEmpty()
                ? "없음"
                : TextUtils.join(", ", labels);
    }

    private String getLabel(String id) {
        if ("bench".equals(id)) return "벤치"; // Legacy posts.
        return ExerciseFilters.label(id);
    }

    private void loadAuthor(View view, String authorId) {
        View authorButton = view.findViewById(R.id.btnPostAuthor);
        TextView authorName = view.findViewById(R.id.textDetailAuthor);
        android.widget.ImageView avatar = view.findViewById(R.id.imagePostAuthor);
        PostDetailUi.avatar(avatar, null);

        if (authorId == null || authorId.isEmpty()) {
            authorName.setText("작성자 정보 없음");
            return;
        }

        repository.profile(authorId)
                .get()
                .addOnCompleteListener(task -> {
                    if (!isAdded() || getView() != view) {
                        return;
                    }

                    if (!task.isSuccessful()) {
                        Log.e(TAG, "작성자 조회 실패", task.getException());
                        authorName.setText("작성자 정보 조회 실패");
                        return;
                    }

                    DocumentSnapshot profile = task.getResult();
                    String nickname = profile == null
                            ? null
                            : profile.getString("nickname");

                    authorName.setText(
                            nickname == null || nickname.trim().isEmpty()
                                    ? "닉네임 미설정 · 프로필 보기"
                                    : nickname
                    );

                    authorButton.setEnabled(true);
                    authorButton.setContentDescription(authorName.getText() + " 프로필 보기");
                    if (profile != null) PostDetailUi.avatar(avatar, profile.getString("profileImagePath"));
                    if (profile != null) ShopCatalog.showFrame(view.findViewById(R.id.imagePostAuthorFrame), profile);

                    // 공개 프로필 화면에 작성자 UID 전달
                    authorButton.setOnClickListener(v -> {
                        Bundle arguments = new Bundle();
                        arguments.putString("userId", authorId);

                        NavHostFragment.findNavController(this)
                                .navigate(
                                        R.id.authorProfileFragment,
                                        arguments
                                );
                    });
                });
    }
}
