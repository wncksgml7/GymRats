package com.gymrats.ui.shop;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.gms.tasks.Task;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.tabs.TabLayout;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.gymrats.R;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

// 포인트 상점: 종류별 탭 + 내 아이템 탭 + 아이템 카드
public class ShopFragment extends Fragment {

    public static final String OWNED_TAB = "owned"; // "내 아이템" 탭의 tag
    public static final String ARG_START_TAB = "startTab"; // 처음 열 탭 (없으면 첫 번째 탭)

    private ShopAdapter adapter;
    private ListenerRegistration userListener;
    private ListenerRegistration itemsListener;
    private String category = ShopCatalog.FRAME;

    private long points;                                  // 지금 내 포인트
    private Set<String> owned = new HashSet<>();          // 산 아이템 id
    private Map<String, String> applied = new HashMap<>(); // 종류 → 착용 중인 아이템 id
    private boolean busy;                                 // 구매·착용 중 중복 클릭 막기

    public ShopFragment() {
        super(R.layout.fragment_shop);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        view.findViewById(R.id.btnBackShop).setOnClickListener(v ->
                NavHostFragment.findNavController(this).popBackStack());

        adapter = new ShopAdapter(this::onItemClick);
        RecyclerView recycler = view.findViewById(R.id.rvShopItems);
        recycler.setLayoutManager(new GridLayoutManager(requireContext(), 2));
        recycler.setAdapter(adapter);

        // 종류마다 탭 하나 (tag에 종류 id를 넣어 둠) + 맨 끝에 "내 아이템" 탭
        TabLayout tabs = view.findViewById(R.id.tabShopCategory);
        for (Map.Entry<String, String> entry : ShopCatalog.CATEGORIES.entrySet()) {
            tabs.addTab(tabs.newTab().setText(entry.getValue()).setTag(entry.getKey()));
        }
        tabs.addTab(tabs.newTab().setText("내 아이템").setTag(OWNED_TAB));
        tabs.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override public void onTabSelected(TabLayout.Tab tab) {
                category = (String) tab.getTag();
                showCategory(view);
            }
            @Override public void onTabUnselected(TabLayout.Tab tab) { }
            @Override public void onTabReselected(TabLayout.Tab tab) { }
        });
        showCategory(view);

        // 프로필 꾸미기에서 왔으면 "내 아이템" 탭을 바로 선택
        Bundle args = getArguments();
        if (args != null && OWNED_TAB.equals(args.getString(ARG_START_TAB))) {
            tabs.selectTab(tabs.getTabAt(tabs.getTabCount() - 1));
        }

        String uid = FirebaseAuth.getInstance().getUid();
        if (uid == null) return;
        DocumentReference userRef = FirebaseFirestore.getInstance().collection("users").document(uid);
        TextView tvPoints = view.findViewById(R.id.tvShopPoints);

        // 내 포인트와 착용 중인 아이템 (바뀌면 바로 반영)
        userListener = userRef.addSnapshotListener((doc, error) -> {
            if (getView() != view || error != null || doc == null) return;
            Long value = doc.getLong("points");
            points = value == null ? 0 : value;
            tvPoints.setText("🪙 " + NumberFormat.getIntegerInstance(Locale.KOREA).format(points) + " P");

            applied = new HashMap<>();
            Object raw = doc.get("appliedItems");
            if (raw instanceof Map) {
                for (Map.Entry<?, ?> entry : ((Map<?, ?>) raw).entrySet()) {
                    if (entry.getValue() instanceof String) {
                        applied.put(String.valueOf(entry.getKey()), (String) entry.getValue());
                    }
                }
            }
            adapter.setState(owned, applied);
        });

        // 내가 산 아이템 목록 (문서 id = 아이템 id)
        itemsListener = userRef.collection("items").addSnapshotListener((snap, error) -> {
            if (getView() != view || error != null || snap == null) return;
            owned = new HashSet<>();
            for (DocumentSnapshot doc : snap.getDocuments()) owned.add(doc.getId());
            adapter.setState(owned, applied);
            // "내 아이템" 탭을 보고 있으면 목록도 다시 그림
            if (OWNED_TAB.equals(category)) showCategory(view);
        });
    }

    private void showCategory(View view) {
        List<ShopItem> list;
        if (OWNED_TAB.equals(category)) {
            list = new ArrayList<>();
            for (ShopItem item : ShopCatalog.ITEMS) {
                if (owned.contains(item.id)) list.add(item);
            }
        } else {
            list = ShopCatalog.inCategory(category);
        }
        adapter.submit(list);

        TextView empty = view.findViewById(R.id.tvShopEmpty);
        empty.setText(OWNED_TAB.equals(category) ? "아직 산 아이템이 없어요" : "아직 준비된 아이템이 없어요");
        empty.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);
    }

    // 안 산 아이템 → 구매, 산 아이템 → 착용, 착용 중 → 해제
    private void onItemClick(ShopItem item) {
        if (!owned.contains(item.id)) {
            confirmPurchase(item);
        } else if (item.id.equals(applied.get(item.category))) {
            wear(item, false);
        } else {
            wear(item, true);
        }
    }

    private void confirmPurchase(ShopItem item) {
        NumberFormat format = NumberFormat.getIntegerInstance(Locale.KOREA);
        if (points < item.price) {
            Toast.makeText(requireContext(),
                    "포인트가 " + format.format(item.price - points) + " P 부족해요", Toast.LENGTH_SHORT).show();
            return;
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(item.name + " 구매")
                .setMessage(format.format(item.price) + " P를 사용합니다.\n구매 후 남는 포인트: "
                        + format.format(points - item.price) + " P")
                .setPositiveButton("구매", (dialog, which) -> buy(item))
                .setNegativeButton("취소", null)
                .show();
    }

    private void buy(ShopItem item) {
        if (busy) return;
        busy = true;
        ShopRepository.purchase(item).addOnCompleteListener(task -> {
            busy = false;
            if (!isAdded()) return;
            if (task.isSuccessful()) {
                // 사자마자 착용할지 물어봄
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle("구매 완료!")
                        .setMessage(item.name + "을(를) 바로 착용할까요?")
                        .setPositiveButton("착용", (dialog, which) -> wear(item, true))
                        .setNegativeButton("나중에", null)
                        .show();
            } else {
                Exception e = task.getException();
                Toast.makeText(requireContext(), "구매하지 못했어요: "
                        + (e == null ? "" : e.getMessage()), Toast.LENGTH_LONG).show();
            }
        });
    }

    // on이 true면 착용, false면 해제
    private void wear(ShopItem item, boolean on) {
        if (busy) return;
        busy = true;
        Task<Void> task = on ? ShopRepository.equip(item) : ShopRepository.unequip(item);
        task.addOnCompleteListener(done -> {
            busy = false;
            if (!isAdded()) return;
            if (done.isSuccessful()) {
                // 버튼 글자는 userListener가 알아서 바꿈
                Toast.makeText(requireContext(),
                        item.name + (on ? "을(를) 착용했어요" : " 착용을 해제했어요"), Toast.LENGTH_SHORT).show();
            } else {
                Exception e = done.getException();
                Toast.makeText(requireContext(), (on ? "착용하지 못했어요: " : "해제하지 못했어요: ")
                        + (e == null ? "" : e.getMessage()), Toast.LENGTH_LONG).show();
            }
        });
    }

    @Override
    public void onDestroyView() {
        if (userListener != null) userListener.remove();
        if (itemsListener != null) itemsListener.remove();
        userListener = null;
        itemsListener = null;
        adapter = null;
        super.onDestroyView();
    }
}