package com.gymrats.ui.notification;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;
import com.gymrats.MainActivity;
import com.gymrats.R;
import java.util.Collections;

public final class GymPushService extends FirebaseMessagingService {
    private static final String CHANNEL = "gymrats_activity";

    private static final String FOLLOW_CHANNEL = "gymrats_follow";

    public static void createChannels(Context context) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(
                CHANNEL, "GymRats 활동", NotificationManager.IMPORTANCE_DEFAULT));
        manager.createNotificationChannel(new NotificationChannel(
                FOLLOW_CHANNEL, "새 팔로워", NotificationManager.IMPORTANCE_HIGH));
    }

    public static void registerDevice() {
        FirebaseMessaging.getInstance().getToken().addOnSuccessListener(GymPushService::saveToken)
                .addOnFailureListener(e -> Log.w("GymPush", "알림 토큰 조회 실패", e));
    }

    @Override public void onNewToken(@NonNull String token) { saveToken(token); }

    private static void saveToken(String token) {
        String uid = FirebaseAuth.getInstance().getUid();
        if (uid == null) return;
        FirebaseFirestore.getInstance().collection("users").document(uid)
                .collection("pushDevices").document(token)
                .set(Collections.singletonMap("enabled", true))
                .addOnSuccessListener(unused -> Log.i("GymPush", "알림 기기 등록 완료"))
                .addOnFailureListener(e -> Log.w("GymPush", "알림 기기 등록 실패", e));
    }

    @Override public void onMessageReceived(@NonNull RemoteMessage message) {
        String uid = message.getData().get("uid");
        String id = message.getData().get("notificationId");
        if (uid == null || id == null || !uid.equals(FirebaseAuth.getInstance().getUid())) return;
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) return;
        NotificationManager manager = getSystemService(NotificationManager.class);
        createChannels(this);
        boolean follow = "follow".equals(message.getData().get("type"));
        String channel = follow ? FOLLOW_CHANNEL : CHANNEL;
        if (!manager.areNotificationsEnabled()) return;
        Intent intent = new Intent(this, MainActivity.class).putExtra("notificationOwner", uid)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent open = PendingIntent.getActivity(this, uid.hashCode(), intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String text = follow
                ? "새 팔로워가 생겼어요." : "새 활동 알림이 도착했어요.";
        manager.notify(uid + "/" + id, 1, new NotificationCompat.Builder(this, channel)
                .setPriority(follow ? NotificationCompat.PRIORITY_HIGH : NotificationCompat.PRIORITY_DEFAULT)
                .setOnlyAlertOnce(true)
                .setSmallIcon(R.drawable.ic_notification_bell).setContentTitle("GymRats")
                .setContentText(text).setAutoCancel(true).setContentIntent(open).build());
    }
}
