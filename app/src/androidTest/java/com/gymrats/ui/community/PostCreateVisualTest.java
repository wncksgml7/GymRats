package com.gymrats.ui.community;

import static org.junit.Assert.*;
import android.graphics.Bitmap;
import android.content.ContentValues;
import android.net.Uri;
import android.provider.MediaStore;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import com.gymrats.R;
import org.junit.Test;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import androidx.lifecycle.ViewModelProvider;

public class PostCreateVisualTest {
    private void capture(String name) throws Exception {
        android.app.Instrumentation instrumentation=InstrumentationRegistry.getInstrumentation();
        instrumentation.waitForIdleSync();
        Bitmap screenshot=instrumentation.getUiAutomation().takeScreenshot();
        File out=new File(instrumentation.getTargetContext().getExternalFilesDir(null),name+".png");
        try(FileOutputStream file=new FileOutputStream(out)){screenshot.compress(Bitmap.CompressFormat.PNG,100,file);}
        screenshot.recycle();
    }
    @Test public void emptyAndExpandedStates() throws Exception {
        try(ActivityScenario<PostDetailPreviewActivity> scenario=ActivityScenario.launch(PostDetailPreviewActivity.class)) {
            scenario.onActivity(activity -> activity.getSupportFragmentManager().beginTransaction()
                    .replace(R.id.fragmentContainer,new PostCreateFragment()).commitNow());
            capture("post-create-empty");
            scenario.onActivity(activity -> {
                assertFalse(activity.findViewById(R.id.btnSubmitPost).isEnabled());
                assertFalse(activity.findViewById(R.id.thumbnailPicker).isEnabled());
                assertEquals("0 / 1",((TextView)activity.findViewById(R.id.textVideoCount)).getText().toString());
                activity.findViewById(R.id.headerBodyChoice).performClick();
                assertEquals(View.VISIBLE,activity.findViewById(R.id.listBodyChoice).getVisibility());
                LinearLayout list=activity.findViewById(R.id.listBodyChoice);
                list.getChildAt(1).performClick();
                assertEquals("1개 선택됨",((TextView)activity.findViewById(R.id.textBodyCount)).getText().toString());
            });
            capture("post-create-expanded");
            scenario.onActivity(activity -> {
                activity.findViewById(R.id.headerEquipmentChoice).performClick();
                assertEquals(View.GONE,activity.findViewById(R.id.listBodyChoice).getVisibility());
                assertEquals(View.VISIBLE,activity.findViewById(R.id.listEquipmentChoice).getVisibility());
                activity.findViewById(R.id.listEquipmentChoice).getParent().requestLayout();
            });
            capture("post-create-equipment");
        }
    }

    @Test public void selectedVideoAndReadyStates() throws Exception {
        android.content.Context target = InstrumentationRegistry.getInstrumentation().getTargetContext();
        android.content.Context tests = InstrumentationRegistry.getInstrumentation().getContext();
        ContentValues values = new ContentValues();
        values.put(MediaStore.Video.Media.DISPLAY_NAME, "post-create-test.mp4");
        values.put(MediaStore.Video.Media.MIME_TYPE, "video/mp4");
        Uri uri = target.getContentResolver().insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values);
        assertNotNull(uri);
        try {
            try (InputStream input = tests.getAssets().open("post-test-video.mp4");
                 OutputStream output = target.getContentResolver().openOutputStream(uri)) {
                assertNotNull(output);
                byte[] buffer = new byte[8192];
                int read;
                while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
            }
            try (ActivityScenario<PostDetailPreviewActivity> scenario = ActivityScenario.launch(PostDetailPreviewActivity.class)) {
                scenario.onActivity(activity -> activity.getSupportFragmentManager().beginTransaction()
                        .replace(R.id.fragmentContainer, new PostCreateFragment()).commitNow());
                scenario.onActivity(activity -> {
                    PostCreateFragment fragment = (PostCreateFragment) activity.getSupportFragmentManager()
                            .findFragmentById(R.id.fragmentContainer);
                    assertNotNull(fragment);
                    new ViewModelProvider(fragment).get(PostUploadViewModel.class).selectVideo(uri);
                });
                boolean prepared = false;
                for (int attempt = 0; attempt < 60; attempt++) {
                    final boolean[] ready = {false};
                    scenario.onActivity(activity -> {
                        PostCreateFragment fragment = (PostCreateFragment) activity.getSupportFragmentManager()
                                .findFragmentById(R.id.fragmentContainer);
                        PostUploadViewModel model = new ViewModelProvider(fragment).get(PostUploadViewModel.class);
                        ready[0] = model.videoUri != null && model.thumbnail != null && !model.busy;
                    });
                    if (ready[0]) { prepared = true; break; }
                    Thread.sleep(500);
                }
                assertTrue("Test video should prepare", prepared);
                scenario.onActivity(activity -> {
                    assertEquals("1 / 1", ((TextView) activity.findViewById(R.id.textVideoCount)).getText().toString());
                    assertTrue(activity.findViewById(R.id.thumbnailPicker).isEnabled());
                    assertEquals(View.VISIBLE, activity.findViewById(R.id.videoSelectedArea).getVisibility());
                });
                capture("post-create-video-selected");
                scenario.onActivity(activity -> {
                    ((EditText) activity.findViewById(R.id.editPostTitle)).setText("덤벨 풀오버");
                    ((EditText) activity.findViewById(R.id.editPostDescription)).setText("덤벨을 천천히 내렸다가 올립니다.");
                    activity.findViewById(R.id.headerBodyChoice).performClick();
                    ((LinearLayout) activity.findViewById(R.id.listBodyChoice)).getChildAt(1).performClick();
                    activity.findViewById(R.id.headerBodyChoice).performClick();
                    activity.findViewById(R.id.headerEquipmentChoice).performClick();
                    ((LinearLayout) activity.findViewById(R.id.listEquipmentChoice)).getChildAt(1).performClick();
                    activity.findViewById(R.id.headerEquipmentChoice).performClick();
                    assertTrue(activity.findViewById(R.id.btnSubmitPost).isEnabled());
                });
                capture("post-create-ready");
                scenario.onActivity(activity -> {
                    activity.findViewById(R.id.btnRemoveVideo).performClick();
                    assertFalse(activity.findViewById(R.id.btnSubmitPost).isEnabled());
                    assertFalse(activity.findViewById(R.id.thumbnailPicker).isEnabled());
                    assertEquals("0 / 1", ((TextView) activity.findViewById(R.id.textVideoCount)).getText().toString());
                });
            }
        } finally {
            target.getContentResolver().delete(uri, null, null);
        }
    }
}
