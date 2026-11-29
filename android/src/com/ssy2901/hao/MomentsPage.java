package com.ssy2901.hao;

import android.content.Intent;
import android.view.Gravity;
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
    private final TextView[] tabs = new TextView[2];
    private final MomentList all, following;
    private int which;

    MomentsPage(final MainActivity a) {
        super(a);
        all = new MomentList(a, App.json("feed", "all"));
        following = new MomentList(a, App.json("feed", "following"));
        LinearLayout box = Ui.col(a);
        final EditText search = Ui.input(a, "搜索动态", false);
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        search.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override public boolean onEditorAction(TextView v, int id, KeyEvent e) {
                String q = v.getText().toString().trim();
                if (q.length() > 0 && (e == null || e.getAction() == KeyEvent.ACTION_DOWN)) a.startActivity(new Intent(a, MomentsActivity.class).putExtra("q", q));
                return true;
            }
        });
        box.addView(search, Ui.margin(a, Ui.fill(), 12, 8, 12, 2));
        LinearLayout bar = Ui.row(a);
        String[] names = {"广场", "关注", "刷新"};
        for (int i = 0; i < 3; i++) {
            final int n = i;
            TextView t = Ui.link(a, names[i], new View.OnClickListener() {
                @Override public void onClick(View v) { if (n < 2) which = n; refresh(); }
            });
            t.setGravity(Gravity.CENTER);
            t.setTextSize(15);
            if (i < 2) tabs[i] = t;
            bar.addView(t, Ui.grow());
        }
        box.addView(bar, Ui.fill());
        holder = Ui.col(a);
        box.addView(holder, Ui.fill());
        scroll = Ui.scroll(a, box);
    }

    @Override View view() { return scroll; }

    @Override void refresh() {
        for (int i = 0; i < 2; i++) {
            tabs[i].setTextColor(i == which ? Ui.blue(a) : Ui.soft(a));
            tabs[i].getPaint().setFakeBoldText(i == which);
        }
        MomentList l = which == 0 ? all : following;
        holder.removeAllViews();
        holder.addView(l.view, Ui.fill());
        l.reload();
    }
}
