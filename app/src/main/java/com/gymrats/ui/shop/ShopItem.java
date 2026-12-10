package com.gymrats.ui.shop;

import androidx.annotation.DrawableRes;

// 상점 아이템 하나. 조원이 만든 아이템은 ShopCatalog에 이 모양으로 추가
public final class ShopItem {
    public final String id;        // 구매 기록의 문서 id로 쓰므로 한 번 정하면 바꾸지 않기
    public final String category;  // ShopCatalog.FRAME 같은 종류
    public final String name;
    public final long price;
    @DrawableRes public final int imageRes;

    public ShopItem(String id, String category, String name, long price, @DrawableRes int imageRes) {
        this.id = id;
        this.category = category;
        this.name = name;
        this.price = price;
        this.imageRes = imageRes;
    }
}