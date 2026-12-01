package com.ssy2901.hao;

import android.content.Intent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.KeyEvent;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** 动态：广场 / 关注 */
class MomentsPage extends MainActivity.Page {
    private final ScrollView scroll;
    private final LinearLayout holder;
    private final Ui.Segments tabs;
    private final MomentList all, following;
    private int which;

    MomentsPage(final MainActivity a) {
        super(a);
        all = new MomentList(a, App.json("feed", "all"));
        following = new MomentList(a, App.json("feed", "following"));
        LinearLayout box = Ui.col(a);
        final EditText search = Ui.search(a, "搜索动态");
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        search.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override public boolean onEditorAction(TextView v, int id, KeyEvent e) {
                String q = v.getText().toString().trim();
                if (q.length() > 0 && (e == null || e.getAction() == KeyEvent.ACTION_DOWN)) a.startActivity(new Intent(a, MomentsActivity.class).putExtra("q", q));
                return true;
            }
        });
        box.addView(search, Ui.margin(a, Ui.fill(), 12, 10, 12, 6));
        LinearLayout bar = Ui.row(a);
        tabs = new Ui.Segments(a, new String[]{"广场", "关注"}, 0, new Ui.Pick() {
            @Override public void pick(int n) { which = n; refresh(); }
        });
        bar.addView(tabs.view, Ui.grow());
        bar.addView(Ui.iconButton(a, R.drawable.i_refresh, Ui.soft(a), "刷新", new View.OnClickListener() {
            @Override public void onClick(View v) { refresh(); }
        }));
        box.addView(bar, Ui.margin(a, Ui.fill(), 9, 0, 6, 2));
        holder = Ui.col(a);
        box.addView(holder, Ui.fill());
        scroll = Ui.scroll(a, box);
    }

    @Override View view() { return scroll; }

    @Override void refresh() {
        tabs.select(which);
        MomentList l = which == 0 ? all : following;
        holder.removeAllViews();
        holder.addView(l.view, Ui.fill());
        l.reload();
    }
}
