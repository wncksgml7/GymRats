package com.gymrats.ui.shop;

import androidx.annotation.Nullable;

import com.gymrats.R;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import android.widget.ImageView;
import com.google.firebase.firestore.DocumentSnapshot;
import androidx.core.content.ContextCompat;

// 상점에서 파는 아이템 목록 (앱 코드에 고정)
public final class ShopCatalog {
    public static final String FRAME = "frame";

    // 탭에 보일 종류와 이름 (넣은 순서대로 탭이 생김)
    public static final Map<String, String> CATEGORIES = new LinkedHashMap<>();
    static {
        CATEGORIES.put(FRAME, "프로필 테두리");
    }

    // 조원이 만든 아이템을 여기에 한 줄씩 추가
    public static final List<ShopItem> ITEMS = Arrays.asList(
            new ShopItem("frame_sample_blue", FRAME, "파랑 테두리", 30, R.drawable.frame_sample_blue),
            new ShopItem("frame_flame", FRAME, "불꽃 테두리", 150, R.drawable.frame_flame),
            new ShopItem("frame_neon", FRAME, "네온 테두리", 100, R.drawable.frame_neon),
            new ShopItem("frame_laurel", FRAME, "월계관 테두리", 200, R.drawable.frame_laurel),
            new ShopItem("frame_starlight", FRAME, "별빛 테두리", 250, R.drawable.frame_starlight)
    );

    private ShopCatalog() { }

    public static List<ShopItem> inCategory(String category) {
        List<ShopItem> result = new ArrayList<>();
        for (ShopItem item : ITEMS) {
            if (item.category.equals(category)) result.add(item);
        }
        return result;
    }

    @Nullable
    public static ShopItem find(String id) {
        for (ShopItem item : ITEMS) {
            if (item.id.equals(id)) return item;
        }
        return null;
    }


    // 프로필 문서의 appliedItems.frame을 읽어서 테두리를 보여줌 (착용 안 했으면 비움)
    public static void showFrame(ImageView view, DocumentSnapshot profile) {
        Object id = profile.get("appliedItems." + FRAME);
        ShopItem item = id instanceof String ? find((String) id) : null;
        if (item == null) {
            view.setImageDrawable(null);
        } else {
            view.setImageResource(item.imageRes);
        }
    }


    // 작은 프로필 사진(댓글·후기·답글)은 테두리를 사진 위에 겹쳐 그림
    public static void showFrameOver(ImageView avatar, DocumentSnapshot profile) {
        Object id = profile.get("appliedItems." + FRAME);
        ShopItem item = id instanceof String ? find((String) id) : null;
        avatar.setForeground(item == null ? null
                : ContextCompat.getDrawable(avatar.getContext(), item.imageRes));
    }
}
