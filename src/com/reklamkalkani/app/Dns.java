package com.reklamkalkani.app;

import java.util.Arrays;

/** Minimal DNS yardımcıları. */
final class Dns {
    private Dns() {}

    /** İlk sorunun alan adını okur; qEnd[0] = soru bölümünün bitiş ofseti. */
    static String readQuestionName(byte[] q, int[] qEnd) {
        int qd = ((q[4] & 0xFF) << 8) | (q[5] & 0xFF);
        if (qd < 1) return null;
        int i = 12;
        StringBuilder sb = new StringBuilder();
        while (i < q.length) {
            int l = q[i] & 0xFF;
            if (l == 0) { i++; break; }
            if ((l & 0xC0) != 0) return null; // sorguda sıkıştırma beklenmez
            i++;
            if (i + l > q.length) return null;
            if (sb.length() > 0) sb.append('.');
            for (int k = 0; k < l; k++) sb.append((char) q[i + k]);
            i += l;
        }
        i += 4; // QTYPE + QCLASS
        if (i > q.length) return null;
        qEnd[0] = i;
        return sb.toString();
    }

    /** Sorguyu NXDOMAIN cevabına dönüştürür. */
    static byte[] buildNxDomain(byte[] q, int qEnd) {
        byte[] r = Arrays.copyOf(q, qEnd);
        r[2] = (byte) (0x80 | (q[2] & 0x79)); // QR=1, opcode+RD korunur
        r[3] = (byte) 0x83;                    // RA=1, RCODE=3
        r[4] = 0; r[5] = 1;                    // QDCOUNT=1
        r[6] = r[7] = r[8] = r[9] = r[10] = r[11] = 0;
        return r;
    }
}
