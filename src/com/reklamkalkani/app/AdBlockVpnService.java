package com.reklamkalkani.app;

import android.content.Context;
import android.content.Intent;
import android.net.VpnService;
import android.os.ParcelFileDescriptor;
import android.util.Log;

import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Yerel VPN: Sadece sahte DNS sunucusuna giden trafik tünele alınır.
 * DNS sorgusu reklam alan adıysa NXDOMAIN döner, değilse gerçek DNS'e iletilir.
 * Diğer tüm internet trafiği VPN'e hiç girmez (hız kaybı olmaz).
 */
public class AdBlockVpnService extends VpnService {
    public static final String ACTION_START = "com.reklamkalkani.START";
    public static final String ACTION_STOP = "com.reklamkalkani.STOP";
    private static final String TAG = "ReklamKalkani";

    private static final String VPN_ADDRESS = "10.111.222.1";
    private static final String FAKE_DNS = "10.111.222.2";
    private static final String[] UPSTREAM_DNS = {"1.1.1.1", "8.8.8.8"};

    public static volatile boolean running = false;
    public static final AtomicLong blockedCount = new AtomicLong();

    private ParcelFileDescriptor tun;
    private Thread readerThread;
    private ExecutorService pool;
    private FileOutputStream tunOut;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopVpn();
            stopSelf();
            return START_NOT_STICKY;
        }
        startVpn();
        return START_STICKY;
    }

    private synchronized void startVpn() {
        if (tun != null) return;
        blockedCount.set(getSharedPreferences("stats", MODE_PRIVATE).getLong("blocked", 0));
        Blocklist.get(this);
        try {
            Builder b = new Builder()
                    .setSession("Reklam Kalkanı")
                    .addAddress(VPN_ADDRESS, 32)
                    .addDnsServer(FAKE_DNS)
                    .addRoute(FAKE_DNS, 32)
                    .setBlocking(true);
            try {
                b.addDisallowedApplication(getPackageName());
            } catch (Exception ignored) {
            }
            tun = b.establish();
        } catch (Exception e) {
            Log.e(TAG, "VPN kurulamadı", e);
            tun = null;
        }
        if (tun == null) {
            running = false;
            stopSelf();
            return;
        }
        running = true;
        tunOut = new FileOutputStream(tun.getFileDescriptor());
        pool = Executors.newFixedThreadPool(8);
        final FileInputStream in = new FileInputStream(tun.getFileDescriptor());
        readerThread = new Thread(new Runnable() {
            @Override
            public void run() {
                readLoop(in);
            }
        }, "vpn-reader");
        readerThread.start();
    }

    private void readLoop(FileInputStream in) {
        byte[] buf = new byte[32767];
        try {
            while (running && !Thread.interrupted()) {
                int len = in.read(buf);
                if (len <= 0) continue;
                final byte[] pkt = Arrays.copyOf(buf, len);
                pool.execute(new Runnable() {
                    @Override
                    public void run() {
                        handlePacket(pkt);
                    }
                });
            }
        } catch (Exception e) {
            if (running) Log.e(TAG, "okuma hatası", e);
        }
    }

    /** IPv4/UDP/53 paketini işler. */
    private void handlePacket(byte[] p) {
        try {
            if (p.length < 28 || (p[0] >> 4) != 4) return;
            int ihl = (p[0] & 0x0F) * 4;
            if (p[9] != 17) return; // UDP değil
            int dstPort = ((p[ihl + 2] & 0xFF) << 8) | (p[ihl + 3] & 0xFF);
            if (dstPort != 53) return;
            int udpLen = ((p[ihl + 4] & 0xFF) << 8) | (p[ihl + 5] & 0xFF);
            int dnsOff = ihl + 8;
            int dnsLen = Math.min(udpLen - 8, p.length - dnsOff);
            if (dnsLen < 12) return;
            byte[] query = Arrays.copyOfRange(p, dnsOff, dnsOff + dnsLen);

            int[] qEnd = new int[1];
            String name = Dns.readQuestionName(query, qEnd);
            byte[] response;
            if (name != null && Blocklist.get(this).isBlocked(name)) {
                response = Dns.buildNxDomain(query, qEnd[0]);
                long c = blockedCount.incrementAndGet();
                if (c % 20 == 0) saveCount();
            } else {
                response = forward(query);
            }
            if (response == null) return;
            writeResponse(p, ihl, response);
        } catch (Exception e) {
            Log.w(TAG, "paket hatası", e);
        }
    }

    private byte[] forward(byte[] query) {
        for (String server : UPSTREAM_DNS) {
            DatagramSocket s = null;
            try {
                s = new DatagramSocket();
                protect(s); // bu soket VPN'e geri dönmesin
                s.setSoTimeout(4000);
                InetAddress addr = InetAddress.getByName(server);
                s.send(new DatagramPacket(query, query.length, addr, 53));
                byte[] rbuf = new byte[4096];
                DatagramPacket resp = new DatagramPacket(rbuf, rbuf.length);
                s.receive(resp);
                return Arrays.copyOf(rbuf, resp.getLength());
            } catch (IOException e) {
                // sıradaki sunucuyu dene
            } finally {
                if (s != null) s.close();
            }
        }
        return null;
    }

    /** Gelen paketin kaynak/hedefini ters çevirerek cevap paketi yazar. */
    private void writeResponse(byte[] req, int ihl, byte[] dns) throws IOException {
        int total = 20 + 8 + dns.length;
        byte[] out = new byte[total];
        out[0] = 0x45;
        out[2] = (byte) (total >> 8);
        out[3] = (byte) total;
        out[6] = 0x40; // DF
        out[8] = 64;   // TTL
        out[9] = 17;   // UDP
        System.arraycopy(req, 16, out, 12, 4); // src = eski dst
        System.arraycopy(req, 12, out, 16, 4); // dst = eski src
        int cs = ipChecksum(out, 0, 20);
        out[10] = (byte) (cs >> 8);
        out[11] = (byte) cs;
        // UDP başlığı
        out[20] = req[ihl + 2];
        out[21] = req[ihl + 3];
        out[22] = req[ihl];
        out[23] = req[ihl + 1];
        int udpLen = 8 + dns.length;
        out[24] = (byte) (udpLen >> 8);
        out[25] = (byte) udpLen;
        // UDP checksum 0 = IPv4'te opsiyonel
        System.arraycopy(dns, 0, out, 28, dns.length);
        synchronized (this) {
            if (tunOut != null) tunOut.write(out);
        }
    }

    private static int ipChecksum(byte[] b, int off, int len) {
        int sum = 0;
        for (int i = off; i < off + len; i += 2) {
            sum += ((b[i] & 0xFF) << 8) | (b[i + 1] & 0xFF);
        }
        while ((sum >> 16) != 0) sum = (sum & 0xFFFF) + (sum >> 16);
        return ~sum & 0xFFFF;
    }

    private void saveCount() {
        getSharedPreferences("stats", MODE_PRIVATE).edit()
                .putLong("blocked", blockedCount.get()).apply();
    }

    private synchronized void stopVpn() {
        running = false;
        saveCount();
        if (readerThread != null) readerThread.interrupt();
        if (pool != null) pool.shutdownNow();
        try {
            if (tun != null) tun.close();
        } catch (IOException ignored) {
        }
        tun = null;
        tunOut = null;
    }

    @Override
    public void onRevoke() {
        stopVpn();
        stopSelf();
    }

    @Override
    public void onDestroy() {
        stopVpn();
        super.onDestroy();
    }

    public static Intent intent(Context c, String action) {
        return new Intent(c, AdBlockVpnService.class).setAction(action);
    }
}
