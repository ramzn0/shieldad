package com.reklamkalkani.app;

import android.app.Activity;
import android.content.Intent;
import android.net.VpnService;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashSet;
import java.util.Set;

public class MainActivity extends Activity {
    private static final int REQ_VPN = 1;
    /** StevenBlack birleşik hosts listesi (reklam + izleyici). */
    private static final String REMOTE_URL =
            "https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts";

    private TextView status, counter, listInfo, customInfo;
    private Button toggle, updateList;
    private EditText domainInput;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            refresh();
            handler.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        status = findViewById(R.id.status);
        counter = findViewById(R.id.counter);
        listInfo = findViewById(R.id.listInfo);
        customInfo = findViewById(R.id.customInfo);
        toggle = findViewById(R.id.toggle);
        updateList = findViewById(R.id.updateList);
        domainInput = findViewById(R.id.domainInput);

        if (!AdBlockVpnService.running) {
            AdBlockVpnService.blockedCount.set(
                    getSharedPreferences("stats", MODE_PRIVATE).getLong("blocked", 0));
        }

        toggle.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (AdBlockVpnService.running) {
                    startService(AdBlockVpnService.intent(MainActivity.this, AdBlockVpnService.ACTION_STOP));
                } else {
                    Intent prep = VpnService.prepare(MainActivity.this);
                    if (prep != null) startActivityForResult(prep, REQ_VPN);
                    else onActivityResult(REQ_VPN, RESULT_OK, null);
                }
                handler.postDelayed(new Runnable() {
                    @Override public void run() { refresh(); }
                }, 400);
            }
        });

        updateList.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { downloadList(); }
        });

        findViewById(R.id.addBlock).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String d = Blocklist.normalize(domainInput.getText().toString());
                if (d == null) { toast("Geçersiz alan adı"); return; }
                Blocklist.get(MainActivity.this).addCustomBlock(d);
                domainInput.setText("");
                toast(d + " engellendi");
                refresh();
            }
        });

        findViewById(R.id.addWhite).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String d = Blocklist.normalize(domainInput.getText().toString());
                if (d == null) { toast("Geçersiz alan adı"); return; }
                Blocklist.get(MainActivity.this).addWhitelist(d);
                domainInput.setText("");
                toast(d + " beyaz listeye eklendi");
                refresh();
            }
        });

        findViewById(R.id.clearCustom).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Blocklist.get(MainActivity.this).clearCustom();
                refresh();
            }
        });
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_VPN) {
            if (resultCode == RESULT_OK) {
                startService(AdBlockVpnService.intent(this, AdBlockVpnService.ACTION_START));
            } else {
                toast("VPN izni verilmedi");
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.post(ticker);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(ticker);
    }

    private void refresh() {
        boolean on = AdBlockVpnService.running;
        status.setText(on ? "🛡️ Koruma AÇIK" : "Koruma kapalı");
        status.setTextColor(on ? 0xFF2E7D32 : 0xFF888888);
        toggle.setText(on ? "KORUMAYI KAPAT" : "KORUMAYI AÇ");
        counter.setText("Engellenen istek: " + AdBlockVpnService.blockedCount.get());
        Blocklist bl = Blocklist.get(this);
        listInfo.setText("Toplam " + bl.baseSize() + " alan adı"
                + (bl.remoteCount() > 0 ? " (internetten: " + bl.remoteCount() + ")" : " (sadece yerleşik liste)"));
        customInfo.setText("Özel engel: " + join(bl.customBlocked())
                + "\nBeyaz liste: " + join(bl.whitelist()));
    }

    private static String join(Set<String> s) {
        if (s.isEmpty()) return "-";
        StringBuilder sb = new StringBuilder();
        for (String x : s) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(x);
        }
        return sb.toString();
    }

    private void downloadList() {
        updateList.setEnabled(false);
        updateList.setText("İndiriliyor...");
        new Thread(new Runnable() {
            @Override
            public void run() {
                String msg;
                try {
                    HttpURLConnection c = (HttpURLConnection) new URL(REMOTE_URL).openConnection();
                    c.setConnectTimeout(15000);
                    c.setReadTimeout(30000);
                    File tmp = new File(getFilesDir(), Blocklist.REMOTE_FILE + ".tmp");
                    try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(tmp)) {
                        byte[] b = new byte[16384];
                        int n;
                        while ((n = in.read(b)) > 0) out.write(b, 0, n);
                    }
                    // Geçerli mi kontrol et
                    Set<String> check = new HashSet<>();
                    try (InputStream in = new java.io.FileInputStream(tmp)) {
                        Blocklist.parseInto(in, check);
                    }
                    if (check.size() < 100) throw new Exception("Liste boş görünüyor");
                    File dst = new File(getFilesDir(), Blocklist.REMOTE_FILE);
                    if (!tmp.renameTo(dst)) throw new Exception("Dosya kaydedilemedi");
                    Blocklist.get(MainActivity.this).reload();
                    msg = "Liste güncellendi: " + check.size() + " alan adı";
                } catch (Exception e) {
                    msg = "Güncelleme başarısız: " + e.getMessage();
                }
                final String m = msg;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        updateList.setEnabled(true);
                        updateList.setText("Listeyi internetten güncelle");
                        toast(m);
                        refresh();
                    }
                });
            }
        }).start();
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }
}
