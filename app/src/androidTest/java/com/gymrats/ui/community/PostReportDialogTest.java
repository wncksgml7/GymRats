package com.gymrats.ui.community;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.graphics.Bitmap;
import android.widget.EditText;
import android.widget.RadioGroup;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import com.gymrats.R;
import java.io.File;
import java.io.FileOutputStream;
import org.junit.Test;

public class PostReportDialogTest {
    @Test public void reasonAndDetailAreRequired() throws Exception {
        try (ActivityScenario<PostDetailPreviewActivity> scenario = ActivityScenario.launch(PostDetailPreviewActivity.class)) {
            scenario.onActivity(activity -> {
                new PostReportDialogFragment().show(activity.getSupportFragmentManager(), "report");
                activity.getSupportFragmentManager().executePendingTransactions();
                PostReportDialogFragment dialog = (PostReportDialogFragment) activity.getSupportFragmentManager()
                        .findFragmentByTag("report");
                assertNotNull(dialog);
                assertNotNull(dialog.requireDialog().findViewById(R.id.reportReasons));
                assertFalse(dialog.requireDialog().findViewById(R.id.btnSubmitReport).isEnabled());
            });
            android.app.Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
            instrumentation.waitForIdleSync();
            Bitmap screenshot = instrumentation.getUiAutomation().takeScreenshot();
            File output = new File(instrumentation.getTargetContext().getExternalFilesDir(null), "post-report-dialog.png");
            try (FileOutputStream stream = new FileOutputStream(output)) {
                screenshot.compress(Bitmap.CompressFormat.PNG, 100, stream);
            }
            screenshot.recycle();
            scenario.onActivity(activity -> {
                PostReportDialogFragment fragment = (PostReportDialogFragment) activity.getSupportFragmentManager()
                        .findFragmentByTag("report");
                android.app.Dialog dialog = fragment.requireDialog();
                ((RadioGroup) dialog.findViewById(R.id.reportReasons)).check(R.id.reportSpam);
                assertFalse(dialog.findViewById(R.id.btnSubmitReport).isEnabled());
                ((EditText) dialog.findViewById(R.id.editReportDetail)).setText("   ");
                assertFalse(dialog.findViewById(R.id.btnSubmitReport).isEnabled());
                ((EditText) dialog.findViewById(R.id.editReportDetail)).setText("게시글에 반복 광고가 포함되어 있습니다.");
                assertTrue(dialog.findViewById(R.id.btnSubmitReport).isEnabled());
                ((RadioGroup) dialog.findViewById(R.id.reportReasons)).clearCheck();
                assertFalse(dialog.findViewById(R.id.btnSubmitReport).isEnabled());
                assertEquals(activity.getColor(R.color.detail_like),
                        activity.getColorStateList(R.color.detail_like_reaction)
                                .getColorForState(new int[]{android.R.attr.state_selected}, 0));
                assertEquals(activity.getColor(R.color.detail_bookmark_selected),
                        activity.getColorStateList(R.color.detail_bookmark_reaction)
                                .getColorForState(new int[]{android.R.attr.state_selected}, 0));
            });
        }
    }
}
