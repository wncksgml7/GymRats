package com.gymrats.ui.community;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.gymrats.R;
import java.util.ArrayList;

/** Inline multi-select shared by body parts and equipment. */
final class PostCreateChoice {
    private final View root;
    private final LinearLayout outer, list;
    private final View header;
    private final ImageView chevron;
    private final TextView value, count;
    private final String[] names;
    private final boolean[] selected;
    private final String hint;
    private PostCreateChoice other;
    private boolean expanded;
    private final Runnable changed;

    PostCreateChoice(View root, int containerId, int headerId, int listId, int chevronId,
                     int valueId, int countId, String hint, String[] names, boolean[] selected, Runnable changed) {
        this.root=root; outer=root.findViewById(containerId); header=root.findViewById(headerId);
        list=root.findViewById(listId); chevron=root.findViewById(chevronId);
        value=root.findViewById(valueId); count=root.findViewById(countId);
        this.hint=hint;this.names=names;this.selected=selected;this.changed=changed;
        header.setOnClickListener(v -> expand(!expanded));
        render();
    }
    void other(PostCreateChoice other) { this.other=other; }
    void expand(boolean show) {
        if (show && other!=null) other.expand(false);
        expanded=show;
        outer.setBackgroundResource(show ? R.drawable.create_expanded : R.drawable.create_field);
        outer.setClipToOutline(true);
        chevron.setImageResource(show ? R.drawable.create_ic_chevron_up : R.drawable.create_ic_chevron_down);
        chevron.setImageTintList(ColorStateList.valueOf(color(show ? R.color.detail_primary : R.color.detail_secondary)));
        header.setBackgroundColor(show ? color(R.color.create_upload_bg) : Color.TRANSPARENT);
        list.setVisibility(show ? View.VISIBLE : View.GONE);
        if (show) renderRows();
    }
    private void renderRows() {
        list.removeAllViews();
        View border=new View(root.getContext()); border.setBackgroundColor(color(R.color.detail_line));
        list.addView(border,new LinearLayout.LayoutParams(-1,dp(1)));
        for(int i=0;i<names.length;i++) {
            final int index=i;
            LinearLayout row=new LinearLayout(root.getContext());row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12),0,dp(12),0);row.setMinimumHeight(dp(48));
            row.setBackgroundColor(selected[i]?color(R.color.detail_blue_background):Color.WHITE);
            TextView label=new TextView(root.getContext());label.setText(names[i]);label.setTextSize(14);
            PostDetailUi.font(label,R.font.pretendard_regular);
            label.setTextColor(color(selected[i]?R.color.detail_primary:R.color.detail_title));
            row.addView(label,new LinearLayout.LayoutParams(0,-2,1));
            CheckBox check=new CheckBox(root.getContext());check.setButtonDrawable(R.drawable.create_checkbox_selector);check.setChecked(selected[i]);
            check.setContentDescription(names[i]+(selected[i]?" 선택됨":" 선택 안 됨"));
            row.addView(check,new LinearLayout.LayoutParams(dp(20),dp(20)));
            row.setOnClickListener(v->{selected[index]=!selected[index];render();renderRows();changed.run();});
            check.setOnClickListener(v->{selected[index]=check.isChecked();render();renderRows();changed.run();});
            list.addView(row,new LinearLayout.LayoutParams(-1,dp(48)));
        }
        View border2=new View(root.getContext());border2.setBackgroundColor(color(R.color.detail_line));
        list.addView(border2,new LinearLayout.LayoutParams(-1,dp(1)));
        TextView done=new TextView(root.getContext());done.setText("선택 완료");done.setTextSize(14);
        done.setTextColor(color(R.color.detail_primary));PostDetailUi.font(done,R.font.pretendard_semibold);
        done.setGravity(Gravity.CENTER);done.setOnClickListener(v->expand(false));
        list.addView(done,new LinearLayout.LayoutParams(-1,dp(44)));
    }
    void render() {
        ArrayList<String> labels=new ArrayList<>();
        for(int i=0;i<selected.length;i++)if(selected[i])labels.add(names[i]);
        value.setText(labels.isEmpty()?hint:android.text.TextUtils.join(", ",labels));
        value.setTextColor(color(labels.isEmpty()?R.color.detail_secondary:R.color.detail_primary));
        count.setVisibility(labels.isEmpty() ? View.GONE : View.VISIBLE);
        count.setText(labels.size()+"개 선택됨");
        count.setTextColor(color(labels.isEmpty()?R.color.detail_secondary:R.color.detail_primary));
    }
    private int dp(int n){return PostDetailUi.dp(root.getContext(),n);}
    private int color(int id){return root.getContext().getColor(id);}
}
