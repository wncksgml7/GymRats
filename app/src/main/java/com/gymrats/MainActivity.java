package com.gymrats;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.Manifest;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import com.gymrats.ui.notification.GymPushService;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.graphics.Typeface;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import androidx.navigation.NavController;
import androidx.navigation.NavOptions;
import androidx.navigation.fragment.NavHostFragment;
import androidx.navigation.ui.NavigationUI;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.firebase.auth.FirebaseAuth;


import com.gymrats.ui.auth.LoginActivity;
import com.gymrats.ui.home.HomeFragment;
import com.gymrats.ui.community.CommunityFragment;
import com.gymrats.ui.profile.MyPageFragment;



public class MainActivity extends AppCompatActivity {

    private final ActivityResultLauncher<String> pushPermission =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) GymPushService.registerDevice();
            });

    private void preparePush() {
        GymPushService.createChannels(this);
        if (Build.VERSION.SDK_INT < 33 ||
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            GymPushService.registerDevice();
            return;
        }
        // Permission is per installation. Do not prompt again after denial or rotation.
        android.content.SharedPreferences prefs = getSharedPreferences("push_permission", MODE_PRIVATE);
        if (!prefs.getBoolean("asked", false) &&
                !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) {
            prefs.edit().putBoolean("asked", true).apply();
            pushPermission.launch(Manifest.permission.POST_NOTIFICATIONS);
        }
    }

    private NavController navController;
    private boolean worldCupFullscreen;
    private boolean previousLightStatusBar, previousLightNavigationBar;
    private int previousBarsBehavior;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // 로그인되지 않은 상태면 로그인 화면으로 이동
        if (FirebaseAuth.getInstance().getCurrentUser() == null) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }

        setContentView(R.layout.activity_main);

        // 1. NavHostFragment 가져오기
        NavHostFragment navHostFragment =
                (NavHostFragment) getSupportFragmentManager()
                        .findFragmentById(R.id.fragmentContainer);

        if (navHostFragment == null) {
            throw new IllegalStateException("NavHostFragment not found");
        }

        // NavController 가져오기
        navController = navHostFragment.getNavController();

        // 하단 네비게이션 연결
        BottomNavigationView bottomNavigation =
                findViewById(R.id.bottomNavigation);

        NavigationUI.setupWithNavController(
                bottomNavigation,
                navController
        );
        // Home always opens Home, even if a shortcut left a saved nested stack.
        bottomNavigation.setOnItemSelectedListener(item -> {
            if (item.getItemId() == R.id.homeFragment) {
                openHome();
                return true;
            }
            return NavigationUI.onNavDestinationSelected(item, navController);
        });
        bottomNavigation.setOnItemReselectedListener(item -> {
            if (item.getItemId() == R.id.homeFragment) openHome();
        });

        preparePush();
        String notificationOwner = getIntent().getStringExtra("notificationOwner");
        if (savedInstanceState == null && notificationOwner != null && notificationOwner.equals(FirebaseAuth.getInstance().getUid())) {
            navController.navigate(R.id.notificationFragment);
        }

        // Community 상단 탭
        View communityTabs = findViewById(R.id.communityTabs);

        TextView btnExerciseFeed =
                findViewById(R.id.btnExerciseFeed);

        TextView btnWorldCup =
                findViewById(R.id.btnWorldCup);

        // 현재 화면에 따라 상단 탭 표시 여부 결정
        navController.addOnDestinationChangedListener(
                (controller, destination, arguments) -> {

                    int currentId = destination.getId();
                    boolean cupFullscreen = currentId == R.id.worldCupMatchFragment
                            || currentId == R.id.worldCupResultFragment;
                    setWorldCupFullscreen(cupFullscreen);
                    // These screens supply their own centered, fixed headers.
                    findViewById(R.id.appTitle).setVisibility(
                            cupFullscreen || currentId == R.id.postDetailFragment
                                    || currentId == R.id.postCreateFragment
                                    || currentId == R.id.postReportManagementFragment
                                    || currentId == R.id.announcementListFragment
                                    || currentId == R.id.announcementDetailFragment
                                    || currentId == R.id.announcementCreateFragment
                                    || currentId == R.id.worldCupArchiveFragment
                                    || currentId == R.id.worldCupRankingFragment ? View.GONE : View.VISIBLE);

                    boolean isCommunityScreen =
                            currentId == R.id.communityFragment ||
                                    currentId == R.id.worldCupFragment;

                    communityTabs.setVisibility(
                            isCommunityScreen ? View.VISIBLE : View.GONE
                    );

                    // 현재 화면에 해당하는 탭은 비활성화
                    btnExerciseFeed.setEnabled(
                            currentId != R.id.communityFragment
                    );

                    btnWorldCup.setEnabled(
                            currentId != R.id.worldCupFragment
                    );
                    boolean exerciseSelected = currentId == R.id.communityFragment;
                    boolean cupSelected = currentId == R.id.worldCupFragment;
                    btnExerciseFeed.setTextColor(exerciseSelected ? 0xFF4169E1 : 0xFF9299A6);
                    btnWorldCup.setTextColor(cupSelected ? 0xFF4169E1 : 0xFF9299A6);
                    btnExerciseFeed.setTypeface(null, exerciseSelected ? Typeface.BOLD : Typeface.NORMAL);
                    btnWorldCup.setTypeface(null, cupSelected ? Typeface.BOLD : Typeface.NORMAL);
                    findViewById(R.id.indicatorExerciseFeed).setBackgroundColor(exerciseSelected ? 0xFF4169E1 : 0xFFE7EAF0);
                    findViewById(R.id.indicatorWorldCup).setBackgroundColor(cupSelected ? 0xFF4169E1 : 0xFFE7EAF0);
                    boolean hideBottomNavigation =
                            currentId == R.id.postCreateFragment ||
                                    currentId == R.id.reviewCreateFragment ||
                                    currentId == R.id.postDetailFragment ||
                                    currentId == R.id.postReportManagementFragment ||
                                    currentId == R.id.authorProfileFragment ||
                                    currentId == R.id.notificationFragment ||
                                    currentId == R.id.worldCupMatchFragment ||
                                    currentId == R.id.worldCupResultFragment ||
                                    currentId == R.id.worldCupRankingFragment ||
                                    currentId == R.id.worldCupCreateFragment ||
                                    currentId == R.id.announcementCreateFragment;

                    bottomNavigation.setVisibility(
                            hideBottomNavigation ? View.GONE : View.VISIBLE
                    );
                }
        );

        // 이상형 월드컵 탭
        btnWorldCup.setOnClickListener(v -> {
            navController.navigate(R.id.worldCupFragment);
        });

        // 대체 운동법 탭
        btnExerciseFeed.setOnClickListener(v -> {
            if (!navController.popBackStack(R.id.communityFragment, false)) {
                navController.navigate(R.id.communityGraph);
            }
        });
    }

    private void setWorldCupFullscreen(boolean fullscreen) {
        androidx.core.view.WindowInsetsControllerCompat bars =
                androidx.core.view.WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        if (fullscreen && !worldCupFullscreen) {
            previousLightStatusBar = bars.isAppearanceLightStatusBars();
            previousLightNavigationBar = bars.isAppearanceLightNavigationBars();
            previousBarsBehavior = bars.getSystemBarsBehavior();
            bars.setAppearanceLightStatusBars(false);
            bars.setAppearanceLightNavigationBars(false);
            bars.setSystemBarsBehavior(androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            bars.hide(WindowInsetsCompat.Type.systemBars());
        } else if (!fullscreen && worldCupFullscreen) {
            bars.show(WindowInsetsCompat.Type.systemBars());
            bars.setAppearanceLightStatusBars(previousLightStatusBar);
            bars.setAppearanceLightNavigationBars(previousLightNavigationBar);
            bars.setSystemBarsBehavior(previousBarsBehavior);
        }
        worldCupFullscreen = fullscreen;
    }
    private void openHome() {
        if (navController.getCurrentDestination() != null
                && navController.getCurrentDestination().getId() == R.id.homeFragment) return;
        if (!navController.popBackStack(R.id.homeFragment, false)) {
            navController.navigate(R.id.homeFragment, null, new NavOptions.Builder()
                    .setPopUpTo(navController.getGraph().getId(), false)
                    .setLaunchSingleTop(true).build());
        }
    }

    public void openWorldCupFromHome() {
        navController.navigate(R.id.communityGraph, null, new NavOptions.Builder()
                .setPopUpTo(R.id.homeFragment, false).setLaunchSingleTop(true).build());
        navController.navigate(R.id.worldCupFragment);
    }
}
