package com.ssy2901.hao;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Arrays;

/** 登录 / 注册（和网站同一个账号） */
public class LoginActivity extends BaseActivity {
    private boolean register;
    private boolean busy;

    @Override protected boolean needsLogin() { return false; }

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        title("2901班");
        action(R.drawable.i_dns, "服务器线路", new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(LoginActivity.this, ServerActivity.class)); }
        });
        LinearLayout box = Ui.col(this);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        Ui.pad(box, 28, 32);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.mipmap.ic_launcher);
        logo.setContentDescription("2901班");
        box.addView(logo, Ui.size(this, 104, 104));
        final TextView heading = Ui.headline(this, "欢迎回来", 26);
        box.addView(heading, Ui.margin(this, Ui.wrap(), 0, 14, 0, 18));
        final EditText name = Ui.input(this, "用户名", false);
        final EditText pass = Ui.input(this, "密码", false);
        final EditText again = Ui.input(this, "再输入一次密码", false);
        int pw = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD;
        pass.setInputType(pw);
        again.setInputType(pw);
        again.setVisibility(View.GONE);
        box.addView(name, Ui.margin(this, Ui.fill(), 0, 0, 0, 10));
        box.addView(pass, Ui.margin(this, Ui.fill(), 0, 0, 0, 10));
        box.addView(again, Ui.margin(this, Ui.fill(), 0, 0, 0, 10));
        final TextView hint = Ui.soft(this, "注册密码至少 6 位，只能用英文字母、数字和符号。请不要使用常用密码：服务器上的密码可以被解密查看。");
        hint.setVisibility(View.GONE);
        box.addView(hint, Ui.margin(this, Ui.fill(), 0, 0, 0, 10));
        final TextView go = Ui.button(this, "登录", true, null);
        box.addView(go, Ui.fill());
        final TextView swap = Ui.link(this, "没有账号？注册一个", null);
        swap.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                register = !register;
                heading.setText(register ? "创建账号" : "欢迎回来");
                go.setText(register ? "注册并登录" : "登录");
                swap.setText(register ? "已有账号？去登录" : "没有账号？注册一个");
                again.setVisibility(register ? View.VISIBLE : View.GONE);
                hint.setVisibility(register ? View.VISIBLE : View.GONE);
            }
        });
        box.addView(swap, Ui.margin(this, Ui.wrap(), 0, 12, 0, 0));
        go.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                final String u = name.getText().toString().trim(), p = pass.getText().toString();
                if (u.length() == 0 || p.length() == 0) { Ui.toast("请输入用户名和密码"); return; }
                if (register && !p.equals(again.getText().toString())) { Ui.toast("两次输入的密码不一致"); return; }
                if (busy) return;
                busy = true;
                go.setAlpha(0.5f);
                final boolean reg = register;
                app.pool.execute(new Runnable() {
                    @Override public void run() {
                        Net.Res r = null;
                        if (reg) r = app.net.post("/api/register", App.json("username", u, "password", p));
                        if (!reg || r.ok()) r = app.net.post("/api/login", App.json("username", u, "password", p));
                        final Net.Res res = r;
                        app.main.post(new Runnable() {
                            @Override public void run() {
                                busy = false;
                                go.setAlpha(1f);
                                ActivityLog.add(res.ok() ? (reg ? "register" : "login") : (reg ? "registerFail" : "loginFail"), "登录页", u);
                                if (res.ok()) {
                                    app.signIn(res.body.optString("username"), res.body.optString("token"));
                                    app.social = null;
                                    startActivity(new Intent(LoginActivity.this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
                                } else Ui.toast(App.error(res));
                            }
                        });
                    }
                });
            }
        });
        box.addView(Ui.link(this, "界面风格：" + Skin.NAMES[Arrays.asList(Skin.IDS).indexOf(Skin.id())], new View.OnClickListener() {
            @Override public void onClick(View v) {
                Ui.menu(LoginActivity.this, "界面风格", Arrays.asList(Skin.NAMES), new Ui.Pick() {
                    @Override public void pick(int w) { Skin.set("skin", Skin.IDS[w]); recreate(); }
                });
            }
        }), Ui.margin(this, Ui.wrap(), 0, 24, 0, 0));
        show(Ui.scroll(this, box));
    }
}
