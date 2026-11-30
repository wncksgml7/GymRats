package com.gymrats.ui.profile;

import android.annotation.SuppressLint;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputLayout;
import com.gymrats.R;

// 북마크 컬렉션 목록: 전체 저장 + 내가 만든 컬렉션, 새 컬렉션 만들기
public class BookmarkCollectionsFragment extends Fragment {

    private final BookmarkCollections collections = new BookmarkCollections();
    private BookmarkCollectionAdapter adapter;
    private int loadRequest;

    public BookmarkCollectionsFragment() {
        super(R.layout.fragment_bookmark_collections);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        view.findViewById(R.id.btnBackCollections).setOnClickListener(v ->
                NavHostFragment.findNavController(this).popBackStack());
        view.findViewById(R.id.btnNewCollection).setOnClickListener(v -> showNewCollectionDialog());
        view.findViewById(R.id.btnRetryCollections).setOnClickListener(v -> load());

        adapter = new BookmarkCollectionAdapter(this::openCollection);
        RecyclerView recycler = view.findViewById(R.id.rvCollectionsAll);
        recycler.setLayoutManager(new GridLayoutManager(requireContext(), 2));
        recycler.setAdapter(adapter);
    }

    @Override
    public void onResume() {
        super.onResume();
        load();
    }

    private void load() {
        View view = getView();
        if (view == null) return;
        int request = ++loadRequest;
        if (adapter.getItemCount() == 0) showState(view, "컬렉션 불러오는 중…", true, false);

        collections.load().addOnCompleteListener(task -> {
            if (getView() != view || request != loadRequest) return;
            if (!task.isSuccessful()) {
                Log.w("Collections", "컬렉션을 불러오지 못했습니다", task.getException());
                showState(view, "컬렉션을 불러오지 못했습니다.", false, true);
                return;
            }
            adapter.submitCards(BookmarkCollectionAdapter.cardsFrom(task.getResult()));
            view.findViewById(R.id.collectionsState).setVisibility(View.GONE);
        });
    }

    // 카드를 누르면 상세 화면으로 ("전체 저장"은 빈 ID로 전달)
    private void openCollection(BookmarkCollectionAdapter.Card card) {
        Bundle args = new Bundle();
        args.putString(CollectionDetailFragment.ARG_COLLECTION_ID,
                card.collectionId == null ? "" : card.collectionId);
        NavHostFragment.findNavController(this).navigate(R.id.collectionDetailFragment, args);
    }

    @SuppressLint("InflateParams")
    private void showNewCollectionDialog() {
        View form = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_new_collection, null);
        TextInputLayout nameLayout = form.findViewById(R.id.inputCollectionName);
        EditText nameInput = form.findViewById(R.id.editCollectionName);
        MaterialSwitch privateSwitch = form.findViewById(R.id.switchCollectionPrivate);

        AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle("새 컬렉션")
                .setView(form)
                .setNegativeButton("취소", null)
                // 입력이 잘못됐을 때 창이 닫히지 않도록 버튼 동작은 아래에서 직접 연결
                .setPositiveButton("만들기", null)
                .create();

        dialog.setOnShowListener(shown -> {
            Button createButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            createButton.setOnClickListener(v -> {
                String name = nameInput.getText() == null ? "" : nameInput.getText().toString().trim();
                if (name.isEmpty()) {
                    nameLayout.setError("이름을 입력해 주세요.");
                    return;
                }
                nameLayout.setError(null);
                createButton.setEnabled(false);
                collections.create(name, privateSwitch.isChecked()).addOnCompleteListener(task -> {
                    if (!isAdded()) return;
                    if (task.isSuccessful()) {
                        dialog.dismiss();
                        load();
                    } else {
                        Log.w("Collections", "컬렉션을 만들지 못했습니다", task.getException());
                        createButton.setEnabled(true);
                        nameLayout.setError("만들지 못했습니다. 다시 시도해 주세요.");
                    }
                });
            });
        });
        dialog.show();
    }

    private void showState(View view, String text, boolean loading, boolean retry) {
        view.findViewById(R.id.collectionsState).setVisibility(View.VISIBLE);
        view.findViewById(R.id.progressCollections).setVisibility(loading ? View.VISIBLE : View.GONE);
        view.findViewById(R.id.btnRetryCollections).setVisibility(retry ? View.VISIBLE : View.GONE);
        ((TextView) view.findViewById(R.id.textCollectionsState)).setText(text);
    }

    @Override
    public void onDestroyView() {
        loadRequest++;
        ((RecyclerView) requireView().findViewById(R.id.rvCollectionsAll)).setAdapter(null);
        adapter = null;
        super.onDestroyView();
    }
}