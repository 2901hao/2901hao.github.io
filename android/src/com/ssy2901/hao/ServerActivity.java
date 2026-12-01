package com.ssy2901.hao;

import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/** 服务器线路：默认自动选择，也可以手动固定一条。不用登录也能打开 */
public class ServerActivity extends BaseActivity {
    private LinearLayout list;
    private int seq;
    private long[] delay = new long[0];

    @Override protected boolean needsLogin() { return false; }

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        title("服务器线路");
        action(R.drawable.i_refresh, "重新测速", new View.OnClickListener() {
            @Override public void onClick(View v) { measure(true); }
        });
        list = Ui.col(this);
        show(Ui.scroll(this, list));
        measure(false);
    }

    /** 逐条测延迟；reselect 为 true 时同时重新自动选择 */
    private void measure(final boolean reselect) {
        final int n = ++seq;
        final List<String> bases = app.net.servers().bases();
        delay = new long[bases.size()];
        for (int i = 0; i < delay.length; i++) delay[i] = -2;   // -2 = 正在测
        draw(bases);
        for (int i = 0; i < bases.size(); i++) {
            final int k = i;
            app.pool.execute(new Runnable() {
                @Override public void run() {
                    final long ms = ServerSelector.HTTP.ping(bases.get(k));
                    app.main.post(new Runnable() {
                        @Override public void run() {
                            if (n != seq || !alive()) return;
                            delay[k] = ms;
                            draw(bases);
                        }
                    });
                }
            });
        }
        app.pool.execute(new Runnable() {
            @Override public void run() {
                if (reselect) app.net.servers().reselect();
                else app.net.servers().get();
                app.main.post(new Runnable() {
                    @Override public void run() { if (n == seq && alive()) draw(bases); }
                });
            }
        });
    }

    private void draw(final List<String> bases) {
        list.removeAllViews();
        final ServerSelector s = app.net.servers();
        final String manual = s.manual(), current = s.peek();
        Ui.add(list, Ui.cell(this, mark(manual == null), "自动选择（推荐）",
                "按顺序优先使用又通又快的线路，连不上时自动切换", null, new View.OnClickListener() {
                    @Override public void onClick(View v) { s.setManual(null); measure(true); }
                }));
        for (int i = 0; i < bases.size(); i++) {
            final String base = bases.get(i);
            String host = base.replaceFirst("^https://", "").replaceFirst("/.*$", "");
            String name = "线路 " + (i + 1) + (base.contains("/functions/") ? "（备用中转）" : "");
            long ms = delay[i];
            TextView t = Ui.text(this, ms == -2 ? "测速中…" : ms < 0 ? "连不上" : ms + " ms", 13,
                    ms == -2 ? Ui.soft(this) : ms < 0 ? Ui.red(this) : Ui.blue(this));
            Ui.add(list, Ui.cell(this, mark(base.equals(manual)), name + (base.equals(current) ? "  · 使用中" : ""), host, t, new View.OnClickListener() {
                @Override public void onClick(View v) { s.setManual(base); draw(bases); }
            }));
        }
        TextView tip = Ui.soft(this, "地址列表从网站自动更新。手动固定某条线路后，它连不上时不会自动切换。");
        Ui.pad(tip, 14, 12);
        list.addView(tip);
    }

    private View mark(boolean on) {
        return Ui.glyph(this, on ? R.drawable.i_check_circle : R.drawable.i_radio_button_unchecked, on ? Ui.blue(this) : Ui.soft(this), 24);
    }
}
