package com.gymrats.ui.community;

import static org.junit.Assert.*;
import android.app.Instrumentation;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.media3.ui.PlayerView;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreSettings;
import com.gymrats.R;
import org.junit.Test;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/** Local Firestore fixtures and screenshots; never writes to the production project. */
@androidx.annotation.OptIn(markerClass = androidx.media3.common.util.UnstableApi.class)
public class PostDetailVisualTest {
    static PostInteractions repo;
    static Uri video;
    public static class Detail extends PostDetailFragment {
        @Override protected PostInteractions createRepository() { return repo; }
        @Override protected Task<Uri> resolveVideoUri(String path) { return Tasks.forResult(video); }
    }
    private static <T> T await(Task<T> task) throws Exception { return Tasks.await(task, 20, TimeUnit.SECONDS); }
    private static Map<String,Object> data(Object... args) {
        Map<String,Object> result = new HashMap<>();
        for (int i=0;i<args.length;i+=2) result.put((String) args[i],args[i+1]);
        return result;
    }
    private static Timestamp ago(int minutes) { return new Timestamp(new Date(System.currentTimeMillis()-minutes*60000L)); }
    private void shot(String name) throws Exception {
        Instrumentation i=InstrumentationRegistry.getInstrumentation();
        i.waitForIdleSync(); Thread.sleep(500);
        Bitmap image=i.getUiAutomation().takeScreenshot();
        File file=new File(i.getTargetContext().getExternalFilesDir(null),name+".png");
        try(FileOutputStream out=new FileOutputStream(file)) { image.compress(Bitmap.CompressFormat.PNG,100,out); }
        image.recycle();
    }
    @Test public void compareScreensAndExerciseInteractions() throws Exception {
        org.junit.Assume.assumeTrue("true".equals(InstrumentationRegistry.getArguments().getString("localFirebase")));
        Instrumentation i=InstrumentationRegistry.getInstrumentation();
        FirebaseApp app=FirebaseApp.initializeApp(i.getTargetContext(),new FirebaseOptions.Builder()
                .setProjectId("demo-post-detail").setApplicationId("1:123:android:detail")
                .setApiKey("fake-api-key").build(),"detail-"+UUID.randomUUID());
        FirebaseFirestore db=FirebaseFirestore.getInstance(app);
        db.setFirestoreSettings(new FirebaseFirestoreSettings.Builder().setPersistenceEnabled(false).build());
        db.useEmulator("127.0.0.1",8188);
        repo=new PostInteractions(db,"viewer");
        String id="visual-"+UUID.randomUUID();
        File movie=new File(i.getTargetContext().getCacheDir(),"post-test-video.mp4");
        try(InputStream input=i.getContext().getAssets().open("post-test-video.mp4"); FileOutputStream output=new FileOutputStream(movie)) {
            byte[] bytes=new byte[8192];int n;while((n=input.read(bytes))!=-1) output.write(bytes,0,n);
        }
        File shortMovie = new File(i.getTargetContext().getExternalFilesDir(null), "post-test-short.mp4");
        android.media.MediaExtractor extractor = new android.media.MediaExtractor();
        extractor.setDataSource(movie.getAbsolutePath());
        android.media.MediaMuxer muxer = new android.media.MediaMuxer(shortMovie.getAbsolutePath(), android.media.MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        int track = -1;
        for (int t = 0; t < extractor.getTrackCount(); t++) {
            android.media.MediaFormat format = extractor.getTrackFormat(t);
            if (format.getString(android.media.MediaFormat.KEY_MIME).startsWith("video/")) {
                extractor.selectTrack(t); track = muxer.addTrack(format); break;
            }
        }
        muxer.start();
        java.nio.ByteBuffer buffer = java.nio.ByteBuffer.allocate(2 * 1024 * 1024);
        android.media.MediaCodec.BufferInfo info = new android.media.MediaCodec.BufferInfo();
        while (extractor.getSampleTime() >= 0 && extractor.getSampleTime() < 5000000) {
            info.offset = 0; info.size = extractor.readSampleData(buffer, 0);
            if (info.size < 0) break;
            info.presentationTimeUs = extractor.getSampleTime(); info.flags = extractor.getSampleFlags();
            muxer.writeSampleData(track, buffer, info); extractor.advance();
        }
        muxer.stop(); muxer.release(); extractor.release();
        video=Uri.fromFile(shortMovie);
        await(repo.post(id).set(data("status","published","title","덤벨 풀오버","authorId","author",
            "createdAt",ago(1440),"description","랫풀다운 기구가 없을 때 덤벨을 이용해 등 근육을 자극할 수 있는 운동입니다.\n\n1. 벤치에 누워 양손으로 덤벨을 잡아주세요.\n\n2. 팔꿈치를 살짝 구부린 상태에서 덤벨을 머리 뒤로 천천히 내려주세요.\n\n3. 무리하지 않는 범위에서 시작 자세로 돌아와 주세요.",
            "primaryBodyPartId","back","secondaryBodyPartId",Arrays.asList("chest"),"equipmentIds",Arrays.asList("dumbbell","bench"),
            "videoPath","test-only","viewCount",128L,"likeCount",24L,"reviewCount",2L,"ratingSum",9L,"ratingAverage",4.5,"commentCount",3L)));
        String[] names={"헬스하는사람","운동하는고양이","헬린이탈출","오늘도득근","오운완","덤벨마스터"};
        String[] ids={"author","cat","new","today","done","master"};
        for(int n=0;n<names.length;n++) await(repo.profile(ids[n]).set(data("nickname",names[n])));
        await(repo.profile("viewer").set(data("nickname","테스트 회원")));
        String[] bodies={"랫풀다운 대신 이 운동을 해도 괜찮을까요?","집에서도 할 수 있겠네요! 좋은 정보 감사합니다","덤벨 무게는 어느 정도로 시작하면 좋을까요?"};
        for(int n=0;n<3;n++) await(repo.post(id).collection("comments").document("c"+n).set(data("authorId",ids[n+1],"content",bodies[n],"createdAt",ago(10+n*22),"replyCount",n==0?2L:0L,"likeCount",(long)(2-n))));
        await(repo.post(id).collection("comments").document("c0").collection("replies").document("a").set(data("authorId","author","content","네, 가동 범위에 맞춰 천천히 진행해보세요.","createdAt",ago(5))));
        await(repo.post(id).collection("comments").document("c0").collection("replies").document("b").set(data("authorId","cat","content","감사합니다. 오늘 해볼게요!","createdAt",ago(2))));
        await(repo.post(id).collection("reviews").document("r0").set(data("authorId","done","content","헬스장에 사람이 너무 많아서 대신 해봤는데 광배근 자극이 꽤 좋았어요. 다음에도 해보려고요.","rating",5L,"createdAt",ago(120),"replyCount",1L,"likeCount",4L)));
        await(repo.post(id).collection("reviews").document("r1").set(data("authorId","master","content","직접 해보니까 무게보다는 자세가 중요한 것 같아요. 가벼운 덤벨로 시작하는 걸 추천합니다.","rating",4L,"createdAt",ago(180),"replyCount",0L,"likeCount",2L)));
        await(repo.post(id).collection("reviews").document("r0").collection("replies").document("a").set(data("authorId","author","content","도움이 되었다니 다행이네요! 자세에 집중해서 해보세요.","createdAt",ago(60))));
        try(ActivityScenario<PostDetailPreviewActivity> scenario=ActivityScenario.launch(PostDetailPreviewActivity.class)) {
            scenario.onActivity(activity->{
                Detail detail=new Detail();Bundle args=new Bundle();args.putString("postId",id);detail.setArguments(args);
                activity.getSupportFragmentManager().beginTransaction().replace(R.id.fragmentContainer,detail).commitNow();
            });
            Thread.sleep(3500);i.waitForIdleSync();
            scenario.onActivity(activity->{
                assertEquals(View.VISIBLE,activity.findViewById(R.id.scrollPostDetail).getVisibility());
                assertTrue(activity.findViewById(R.id.btnCommentsTab).isSelected());
                PlayerView player=activity.findViewById(R.id.postVideoPlayer);
                assertEquals(16f/9f,(float)player.getWidth()/player.getHeight(),0.02f);
                assertNotNull(player.getPlayer());
                assertTrue(player.getPlayer().getDuration()>0);
                player.getPlayer().seekTo(1500);
            });
            Thread.sleep(1000);shot("post-detail-top");
            scenario.onActivity(activity->{
                ScrollView scroll=activity.findViewById(R.id.scrollPostDetail);
                View card=activity.findViewById(R.id.postDiscussionCard);
                scroll.scrollTo(0,card.getTop()-80);
            });
            shot("post-detail-comments");
            scenario.onActivity(activity -> {
                View thumb = activity.findViewById(R.id.discussionList).findViewWithTag("entryLike:posts/" + id + "/comments/c0");
                assertNotNull(thumb); thumb.performClick();
            });
            for (int attempt = 0; attempt < 50; attempt++) {
                if (PostInteractions.count(await(repo.post(id).collection("comments").document("c0").get()), "likeCount") == 3) break;
                Thread.sleep(200);
            }
            assertEquals(3, PostInteractions.count(await(repo.post(id).collection("comments").document("c0").get()), "likeCount"));
            scenario.onActivity(activity->{
                View toggle=findText(activity.findViewById(R.id.discussionList),"답글 2개 보기 ⌄");
                assertNotNull(toggle);toggle.performClick();
            });
            Thread.sleep(350);
            scenario.onActivity(activity -> {
                View thumb = activity.findViewById(R.id.discussionList).findViewWithTag("entryLike:posts/" + id + "/comments/c0/replies/a");
                assertNotNull(thumb); thumb.performClick();
            });
            for (int attempt = 0; attempt < 50; attempt++) {
                if (PostInteractions.count(await(repo.post(id).collection("comments").document("c0")
                        .collection("replies").document("a").get()), "likeCount") == 1) break;
                Thread.sleep(200);
            }
            assertEquals(1, PostInteractions.count(await(repo.post(id).collection("comments").document("c0")
                    .collection("replies").document("a").get()), "likeCount"));
            Thread.sleep(700);shot("post-detail-replies");
            scenario.onActivity(activity->{
                View toggle=findText(activity.findViewById(R.id.discussionList),"답글 2개 접기 ⌃");
                assertNotNull(toggle);toggle.performClick();
                activity.findViewById(R.id.btnReviewsTab).performClick();
            });
            Thread.sleep(900);
            scenario.onActivity(activity->{
                assertEquals(View.GONE,activity.findViewById(R.id.commentComposerSection).getVisibility());
                View toggle=findText(activity.findViewById(R.id.discussionList),"답글 1개 보기 ⌄");
                assertNotNull(toggle);toggle.performClick();
                View thumb = activity.findViewById(R.id.discussionList).findViewWithTag("entryLike:posts/" + id + "/reviews/r0");
                assertNotNull(thumb); thumb.performClick();
            });
            for (int attempt = 0; attempt < 50; attempt++) {
                if (PostInteractions.count(await(repo.post(id).collection("reviews").document("r0").get()), "likeCount") == 5) break;
                Thread.sleep(200);
            }
            assertEquals(5, PostInteractions.count(await(repo.post(id).collection("reviews").document("r0").get()), "likeCount"));
            Thread.sleep(500);
            scenario.onActivity(activity -> ((ScrollView) activity.findViewById(R.id.scrollPostDetail)).scrollTo(0,
                    activity.findViewById(R.id.postDiscussionCard).getTop() - 60));
            shot("post-detail-reviews");
            scenario.onActivity(activity->{
                View reply=findText(activity.findViewById(R.id.discussionList),"답글 달기");reply.performClick();
                EditText input=activity.findViewById(R.id.discussionList).findViewWithTag("replyInput");
                assertNotNull(input);input.setText("후기 답글 입력 유지 테스트");
                View cancel=findText(activity.findViewById(R.id.discussionList),"취소");cancel.performClick();
                assertNull(activity.findViewById(R.id.discussionList).findViewWithTag("replyInput"));
                reply.performClick();
                EditText restored=activity.findViewById(R.id.discussionList).findViewWithTag("replyInput");
                assertEquals("후기 답글 입력 유지 테스트",restored.getText().toString());
                activity.findViewById(R.id.discussionList).findViewWithTag("replySend").performClick();
            });
            for (int attempt = 0; attempt < 50; attempt++) {
                if (PostInteractions.count(await(repo.post(id).collection("reviews").document("r0").get()), "replyCount") == 2) break;
                Thread.sleep(200);
            }
            assertEquals(2,PostInteractions.count(await(repo.post(id).collection("reviews").document("r0").get()),"replyCount"));
            scenario.onActivity(activity->{
                activity.findViewById(R.id.btnCommentsTab).performClick();
                EditText input=activity.findViewById(R.id.commentComposer).findViewWithTag("commentInput");
                View send=activity.findViewById(R.id.commentComposer).findViewWithTag("commentSend");
                assertFalse(send.isEnabled());input.setText("에뮬레이터 댓글 등록 검증");assertTrue(send.isEnabled());send.performClick();
                activity.findViewById(R.id.textDetailLikes).performClick();
                activity.findViewById(R.id.btnBookmark).performClick();
            });
            for (int attempt = 0; attempt < 50; attempt++) {
                if (PostInteractions.count(await(repo.post(id).get()), "likeCount") == 25
                        && PostInteractions.count(await(repo.post(id).get()), "commentCount") == 4
                        && await(repo.bookmark(id).get()).exists()) break;
                Thread.sleep(200);
            }
            assertEquals(4,PostInteractions.count(await(repo.post(id).get()),"commentCount"));
            assertEquals(25,PostInteractions.count(await(repo.post(id).get()),"likeCount"));
            assertTrue(await(repo.bookmark(id).get()).exists());
            scenario.onActivity(activity->{
                assertTrue(activity.findViewById(R.id.textDetailLikes).isSelected());
                assertTrue(activity.findViewById(R.id.btnBookmark).isSelected());
                PlayerView player=activity.findViewById(R.id.postVideoPlayer);
                activity.findViewById(R.id.btnVideoVolume).performClick();
                assertEquals(0,player.getPlayer().getVolume(),0);
                activity.findViewById(R.id.btnVideoFullscreen).performClick();
            });
            shot("post-detail-fullscreen");
            scenario.onActivity(activity -> {
                try {
                    java.lang.reflect.Field field = PostDetailFragment.class.getDeclaredField("fullscreenDialog");
                    field.setAccessible(true);
                    PostDetailFragment detail = (PostDetailFragment) activity.getSupportFragmentManager()
                            .findFragmentById(R.id.fragmentContainer);
                    android.app.Dialog dialog = (android.app.Dialog) field.get(detail);
                    assertNotNull(dialog);
                    dialog.dismiss();
                } catch (ReflectiveOperationException error) {
                    throw new AssertionError(error);
                }
            });
            scenario.onActivity(activity->{
                assertNotNull(activity.findViewById(R.id.postVideoPlayer));
                activity.findViewById(R.id.textDetailLikes).performClick();
                activity.findViewById(R.id.btnBookmark).performClick();
            });
            for (int attempt = 0; attempt < 50; attempt++) {
                if (PostInteractions.count(await(repo.post(id).get()), "likeCount") == 24
                        && !await(repo.bookmark(id).get()).exists()) break;
                Thread.sleep(200);
            }
            assertEquals(24,PostInteractions.count(await(repo.post(id).get()),"likeCount"));
            assertFalse(await(repo.bookmark(id).get()).exists());
        } finally { await(db.terminate());app.delete(); }
    }
    @Test public void mainActivityHidesOnlyTheDuplicateHeader() {
        org.junit.Assume.assumeTrue(com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser() != null);
        try (ActivityScenario<com.gymrats.MainActivity> scenario = ActivityScenario.launch(com.gymrats.MainActivity.class)) {
            scenario.onActivity(activity -> {
                androidx.navigation.fragment.NavHostFragment host = (androidx.navigation.fragment.NavHostFragment)
                        activity.getSupportFragmentManager().findFragmentById(R.id.fragmentContainer);
                Bundle args = new Bundle(); args.putString("postId", "ui-header-verification-missing-post");
                host.getNavController().navigate(R.id.communityGraph);
                host.getNavController().navigate(R.id.postDetailFragment, args);
                assertEquals(View.GONE, activity.findViewById(R.id.appTitle).getVisibility());
                assertEquals(View.GONE, activity.findViewById(R.id.bottomNavigation).getVisibility());
                host.getNavController().popBackStack();
                assertEquals(View.VISIBLE, activity.findViewById(R.id.appTitle).getVisibility());
            });
        }
    }

    private static View findText(View view,String text) {
        if(view instanceof TextView && text.contentEquals(((TextView)view).getText())) return view;
        if(view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group=(android.view.ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++){View found=findText(group.getChildAt(i),text);if(found!=null)return found;}
        }
        return null;
    }
}
