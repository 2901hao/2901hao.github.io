package com.ssy2901.hao;

import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * 后端自动选择（纯 Java，不依赖 Android，可以在电脑上单独测试）。
 *
 * 规则和网页版一致，按列表顺序当优先级：
 *  1. 排第一的地址通且够快（1.5 秒内），直接用它，不去打扰备用线路（备用中转有免费额度限制）；
 *  2. 否则同时探测全部，选“能通且不比最快的慢太多”的里面排最前的；
 *  3. 使用中连不上就换线路；用着备用线路时每 5 分钟看看前面的通了没有。
 * 用户也可以手动固定某一条线路。
 */
public final class ServerSelector {
    public static final String[] DEFAULTS = {
            "https://api.ssy2901.us.ci",
            "https://api.ssy2901.abrdns.com",
            "https://eepipyczkikjerjtmnki.supabase.co/functions/v1/api-proxy"
    };
    static final long FAST_MS = 1500;
    static final long RECHECK_MS = 5 * 60 * 1000;

    /** 返回延迟毫秒数；连不上返回 -1 */
    public interface Pinger { long ping(String base); }

    /** 记住选择（Android 上用 SharedPreferences） */
    public interface Memory { String get(String key); void put(String key, String value); }

    private final Pinger pinger;
    private final Memory memory;
    private final ExecutorService pool = Executors.newCachedThreadPool();
    private List<String> bases = new ArrayList<String>();
    private String current;
    private long checkedAt;

    public ServerSelector(Memory memory, Pinger pinger) {
        this.memory = memory;
        this.pinger = pinger;
        List<String> saved = parseList(memory.get("bases"));
        if (saved.isEmpty()) for (String s : DEFAULTS) bases.add(s);
        else bases = saved;
        String last = memory.get("current");
        if (bases.contains(last)) current = last;
    }

    private static List<String> parseList(String s) {
        List<String> out = new ArrayList<String>();
        if (s != null) for (String line : s.split("\n")) { String c = clean(line); if (c != null && !out.contains(c)) out.add(c); }
        return out;
    }

    /** 只接受 https 地址（可以带路径），去掉结尾的 / */
    public static String clean(String u) {
        if (u == null) return null;
        u = u.trim().replaceAll("/+$", "");
        return u.matches("https://[^\\s/?#@]+(/[^\\s?#]*)?") ? u : null;
    }

    /** 用远程配置里的地址列表替换当前列表（列表为空或全部无效则忽略） */
    public synchronized void setBases(List<String> list) {
        LinkedHashSet<String> set = new LinkedHashSet<String>();
        for (String u : list) { String c = clean(u); if (c != null) set.add(c); }
        if (set.isEmpty()) return;
        bases = new ArrayList<String>(set);
        StringBuilder sb = new StringBuilder();
        for (String u : bases) sb.append(u).append('\n');
        memory.put("bases", sb.toString());
        if (current != null && !bases.contains(current)) current = null;
    }

    public synchronized List<String> bases() { return new ArrayList<String>(bases); }

    /** 手动固定的线路；null 表示自动 */
    public synchronized String manual() {
        String m = memory.get("manual");
        return m != null && bases.contains(m) ? m : null;
    }

    public synchronized void setManual(String base) {
        memory.put("manual", base == null ? "" : base);
        if (base != null && bases.contains(base)) use(base); else current = null;
    }

    private synchronized void use(String base) {
        current = base;
        checkedAt = System.currentTimeMillis();
        memory.put("current", base);
    }

    /** 当前应该用的地址。第一次调用会探测（阻塞，不能在主线程调用）。 */
    public String get() {
        String m = manual();
        if (m != null) return m;
        String c;
        boolean recheck = false;
        synchronized (this) {
            c = current;
            if (c != null && bases.indexOf(c) > 0 && System.currentTimeMillis() - checkedAt > RECHECK_MS) {
                recheck = true;
                checkedAt = System.currentTimeMillis();
            }
        }
        if (c == null) {
            String picked = pick(bases());
            if (picked == null) return bases().get(0);   // 全都不通：先用第一个，下次再探测
            use(picked);
            return picked;
        }
        if (recheck) {
            final List<String> earlier = bases().subList(0, bases().indexOf(c));
            pool.execute(new Runnable() {
                @Override public void run() { String better = pick(earlier); if (better != null && manual() == null) use(better); }
            });
        }
        return c;
    }

    /** 当前记录的地址（不探测，给界面显示用） */
    public synchronized String peek() { String m = manual(); return m != null ? m : current; }

    /** failed 连不上了：换一个能通的。返回新地址；手动模式或没有别的能通则返回 null */
    public String failover(String failed) {
        if (manual() != null) return null;
        synchronized (this) {
            if (current != null && !current.equals(failed)) return current;   // 别的请求已经换过了
        }
        List<String> others = bases();
        others.remove(failed);
        String picked = pick(others);
        if (picked != null) use(picked);
        return picked;
    }

    /** 重新自动选择一次（阻塞） */
    public String reselect() {
        synchronized (this) { current = null; }
        return get();
    }

    private String pick(List<String> cands) {
        if (cands.isEmpty()) return null;
        Future<Long> first = ping(cands.get(0));
        long t0 = await(first, FAST_MS);
        if (t0 >= 0 && t0 <= FAST_MS) return cands.get(0);
        List<Future<Long>> all = new ArrayList<Future<Long>>();
        all.add(first);
        for (int i = 1; i < cands.size(); i++) all.add(ping(cands.get(i)));
        long[] ms = new long[cands.size()];
        long fastest = Long.MAX_VALUE;
        for (int i = 0; i < cands.size(); i++) {
            ms[i] = await(all.get(i), 6000);
            if (ms[i] >= 0) fastest = Math.min(fastest, ms[i]);
        }
        for (int i = 0; i < cands.size(); i++)
            if (ms[i] >= 0 && ms[i] <= Math.max(FAST_MS, fastest * 3)) return cands.get(i);
        return null;
    }

    private Future<Long> ping(final String base) {
        return pool.submit(new Callable<Long>() {
            @Override public Long call() { return pinger.ping(base); }
        });
    }

    private static long await(Future<Long> f, long ms) {
        try { return f.get(ms, TimeUnit.MILLISECONDS); } catch (Exception e) { return -1; }
    }

    /** 默认的探测方式：请求 /api/ping */
    public static final Pinger HTTP = new Pinger() {
        @Override public long ping(String base) {
            HttpURLConnection c = null;
            try {
                long t0 = System.nanoTime();
                c = (HttpURLConnection) new URL(base + "/api/ping").openConnection();
                c.setConnectTimeout(4000);
                c.setReadTimeout(4000);
                c.setUseCaches(false);
                if (c.getResponseCode() != 200) return -1;
                c.getInputStream().close();
                return (System.nanoTime() - t0) / 1000000;
            } catch (Exception e) {
                return -1;
            } finally {
                if (c != null) c.disconnect();
            }
        }
    };
}
