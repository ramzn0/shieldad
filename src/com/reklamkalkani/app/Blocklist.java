package com.reklamkalkani.app;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Engellenecek / izin verilecek alan adlarını tutar.
 * Bir alan adı, kendisi veya üst alan adlarından biri listede ise engellenir
 * (ör. "ads.x.doubleclick.net" -> "doubleclick.net" eşleşir).
 */
public final class Blocklist {
    public static final String REMOTE_FILE = "remote_blocklist.txt";
    private static final String PREFS = "blocklist_prefs";
    private static final String KEY_CUSTOM_BLOCK = "custom_block";
    private static final String KEY_WHITELIST = "whitelist";

    private static volatile Blocklist instance;

    private volatile Set<String> baseBlocked = Collections.emptySet();
    private volatile Set<String> customBlocked = Collections.emptySet();
    private volatile Set<String> whitelist = Collections.emptySet();
    private volatile int remoteCount = 0;

    private final Context appContext;

    private Blocklist(Context ctx) {
        appContext = ctx.getApplicationContext();
        reload();
    }

    public static Blocklist get(Context ctx) {
        if (instance == null) {
            synchronized (Blocklist.class) {
                if (instance == null) instance = new Blocklist(ctx);
            }
        }
        return instance;
    }

    /** Tüm listeleri diskten / ayarlardan yeniden yükler. */
    public synchronized void reload() {
        Set<String> base = new HashSet<>();
        try (InputStream in = appContext.getAssets().open("default_blocklist.txt")) {
            parseInto(in, base);
        } catch (Exception ignored) {
        }
        int before = base.size();
        File remote = new File(appContext.getFilesDir(), REMOTE_FILE);
        if (remote.exists()) {
            try (InputStream in = new FileInputStream(remote)) {
                parseInto(in, base);
            } catch (Exception ignored) {
            }
        }
        remoteCount = base.size() - before;
        baseBlocked = base;

        SharedPreferences p = prefs();
        customBlocked = new HashSet<>(p.getStringSet(KEY_CUSTOM_BLOCK, Collections.<String>emptySet()));
        whitelist = new HashSet<>(p.getStringSet(KEY_WHITELIST, Collections.<String>emptySet()));
    }

    /** hosts dosyası veya düz alan adı listesi biçimini ayrıştırır. */
    public static int parseInto(InputStream in, Set<String> out) throws Exception {
        int added = 0;
        BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"));
        String line;
        while ((line = r.readLine()) != null) {
            int hash = line.indexOf('#');
            if (hash >= 0) line = line.substring(0, hash);
            line = line.trim();
            if (line.isEmpty()) continue;
            String[] parts = line.split("\\s+");
            String domain;
            if (parts.length >= 2 && looksLikeIp(parts[0])) {
                domain = parts[1];
            } else if (parts.length == 1) {
                domain = parts[0];
            } else {
                continue;
            }
            domain = normalize(domain);
            if (domain == null) continue;
            if (domain.equals("localhost") || domain.equals("localhost.localdomain")
                    || domain.equals("local") || domain.equals("broadcasthost")
                    || domain.equals("0.0.0.0") || domain.equals("ip6-localhost")) continue;
            if (out.add(domain)) added++;
        }
        return added;
    }

    private static boolean looksLikeIp(String s) {
        return s.indexOf(':') >= 0 || s.matches("\\d{1,3}(\\.\\d{1,3}){3}");
    }

    public static String normalize(String d) {
        if (d == null) return null;
        d = d.trim().toLowerCase(Locale.ROOT);
        if (d.startsWith("http://")) d = d.substring(7);
        if (d.startsWith("https://")) d = d.substring(8);
        int slash = d.indexOf('/');
        if (slash >= 0) d = d.substring(0, slash);
        while (d.endsWith(".")) d = d.substring(0, d.length() - 1);
        if (d.startsWith("*.")) d = d.substring(2);
        if (d.isEmpty() || d.indexOf('.') < 0) return null;
        if (!d.matches("[a-z0-9._-]+")) return null;
        return d;
    }

    public boolean isBlocked(String domain) {
        if (domain == null) return false;
        domain = domain.toLowerCase(Locale.ROOT);
        if (matches(whitelist, domain)) return false;
        return matches(customBlocked, domain) || matches(baseBlocked, domain);
    }

    private static boolean matches(Set<String> set, String domain) {
        if (set.isEmpty()) return false;
        String d = domain;
        while (true) {
            if (set.contains(d)) return true;
            int dot = d.indexOf('.');
            if (dot < 0) return false;
            d = d.substring(dot + 1);
            if (d.indexOf('.') < 0) return set.contains(d);
        }
    }

    public synchronized void addCustomBlock(String domain) {
        Set<String> s = new HashSet<>(customBlocked);
        s.add(domain);
        Set<String> w = new HashSet<>(whitelist);
        w.remove(domain);
        save(s, w);
    }

    public synchronized void addWhitelist(String domain) {
        Set<String> w = new HashSet<>(whitelist);
        w.add(domain);
        Set<String> s = new HashSet<>(customBlocked);
        s.remove(domain);
        save(s, w);
    }

    public synchronized void clearCustom() {
        save(new HashSet<String>(), new HashSet<String>());
    }

    private void save(Set<String> block, Set<String> white) {
        prefs().edit()
                .putStringSet(KEY_CUSTOM_BLOCK, block)
                .putStringSet(KEY_WHITELIST, white)
                .apply();
        customBlocked = block;
        whitelist = white;
    }

    private SharedPreferences prefs() {
        return appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public int baseSize() { return baseBlocked.size(); }
    public int remoteCount() { return remoteCount; }
    public Set<String> customBlocked() { return customBlocked; }
    public Set<String> whitelist() { return whitelist; }
}
