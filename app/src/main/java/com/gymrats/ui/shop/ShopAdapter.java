package com.gymrats.ui.shop;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.gymrats.R;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

// 상점 아이템 카드 목록 (2열)
class ShopAdapter extends RecyclerView.Adapter<ShopAdapter.Holder> {

    interface OnItemClick {
        void onClick(ShopItem item);
    }

    private final OnItemClick listener;
    private final List<ShopItem> items = new ArrayList<>();
    private Set<String> owned = Collections.emptySet();          // 산 아이템 id
    private Map<String, String> applied = Collections.emptyMap(); // 종류 → 착용 중인 아이템 id

    ShopAdapter(OnItemClick listener) {
        this.listener = listener;
    }

    void submit(List<ShopItem> list) {
        items.clear();
        items.addAll(list);
        notifyDataSetChanged();
    }

    // 보유·착용 상태가 바뀌면 버튼 글자만 다시 그림
    void setState(Set<String> owned, Map<String, String> applied) {
        this.owned = owned;
        this.applied = applied;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_shop, parent, false);
        return new Holder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder h, int position) {
        ShopItem item = items.get(position);
        h.image.setImageResource(item.imageRes);
        h.name.setText(item.name);

        boolean have = owned.contains(item.id);
        boolean wearing = item.id.equals(applied.get(item.category));
        if (wearing) {
            h.button.setText("착용 중");
        } else if (have) {
            h.button.setText("착용하기");
        } else {
            h.button.setText("🪙 " + NumberFormat.getIntegerInstance(Locale.KOREA).format(item.price) + " P");
        }
        h.button.setOnClickListener(v -> listener.onClick(item));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class Holder extends RecyclerView.ViewHolder {
        final ImageView image;
        final TextView name;
        final MaterialButton button;

        Holder(View view) {
            super(view);
            image = view.findViewById(R.id.ivShopItem);
            name = view.findViewById(R.id.tvShopItemName);
            button = view.findViewById(R.id.btnShopItem);
        }
    }
}