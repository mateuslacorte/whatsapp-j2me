package com.whatsapp.ota;

import com.whatsapp.net.NetworkUtil;
import javax.microedition.io.HttpConnection;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Vector;

/**
 * Checks for WhatsApp updates published on the Orbit Store catalog.
 */
public class OTAManager {

    public static final String ORBIT_CATALOG_URL = "https://bridge.orbit.lacorte.dev/catalog?format=tsv&version=2";

    public interface UpdateCheckCallback {
        void onUpdateFound(UpdateInfo updateInfo);
        void onNoUpdate();
        void onCheckFailed(String error);
    }

    public static void checkForUpdate(final String currentVersion, final UpdateCheckCallback callback) {
        checkForUpdate(currentVersion, false, callback);
    }

    public static void checkForUpdate(final String currentVersion, final boolean delayed, final UpdateCheckCallback callback) {
        new Thread(new Runnable() {
            public void run() {
                if (delayed) {
                    try {
                        Thread.sleep(3000);
                    } catch (InterruptedException ignored) {}
                }
                try {
                    UpdateInfo update = fetchUpdateFromOrbit(currentVersion);
                    if (update != null) {
                        if (callback != null) callback.onUpdateFound(update);
                    } else {
                        if (callback != null) callback.onNoUpdate();
                    }
                } catch (Exception e) {
                    if (callback != null) callback.onCheckFailed(e.getMessage());
                }
            }
        }).start();
    }

    private static UpdateInfo fetchUpdateFromOrbit(String currentVersion) throws Exception {
        HttpConnection conn = null;
        InputStream is = null;
        try {
            conn = NetworkUtil.openAndConnect(ORBIT_CATALOG_URL, HttpConnection.GET, com.whatsapp.net.BaileysBridgeClient.BROWSER_UA);
            if (conn.getResponseCode() != HttpConnection.HTTP_OK) {
                return null;
            }
            is = conn.openInputStream();
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            byte[] buf = new byte[1024];
            int read;
            while ((read = is.read(buf)) != -1) {
                baos.write(buf, 0, read);
                if (baos.size() > 400 * 1024) break;
            }
            String tsv = new String(baos.toByteArray(), "UTF-8");
            return parseTsvForWhatsAppUpdate(tsv, currentVersion);
        } finally {
            if (is != null) { try { is.close(); } catch (Exception ignored) {} }
            if (conn != null) { try { conn.close(); } catch (Exception ignored) {} }
        }
    }

    private static UpdateInfo parseTsvForWhatsAppUpdate(String tsv, String currentVersion) {
        String[] rows = split(tsv, '\n');
        if (rows == null || rows.length < 2) return null;
        boolean multilingual = rows[0].trim().equals("ORBIT/2");

        for (int i = 1; i < rows.length; i++) {
            String line = rows[i].trim();
            if (line.length() == 0) continue;
            String[] cols = split(line, '\t');
            if (cols.length < 12) continue;

            String id = decode(cols[0]);
            String name = decode(cols[1]);

            // Check if this entry is WhatsApp
            if ("WhatsApp".equalsIgnoreCase(name) || id.indexOf("whatsapp") >= 0 || "240d7ada-9bd8-4d86-b711-d6ba120cf3c1".equals(id)) {
                String remoteVersion = decode(cols[11]);
                String defaultDownloadUrl = decode(cols[6]);
                String size = decode(cols[5]);
                String description = decode(cols[4]);

                // Check multilingual builds if available to prefer pt-BR or default JAD
                String chosenUrl = defaultDownloadUrl;
                if (multilingual && cols.length >= 13) {
                    String rawBuilds = decode(cols[12]);
                    String[] builds = split(rawBuilds, '|');
                    for (int b = 0; b < builds.length; b++) {
                        String[] parts = split(builds[b], '~');
                        if (parts.length == 4) {
                            String langCode = decode(parts[0]);
                            String bSize = decode(parts[2]);
                            String bUrl = decode(parts[3]);
                            if (langCode.toLowerCase().indexOf("pt") >= 0) {
                                chosenUrl = bUrl;
                                break;
                            }
                        }
                    }
                }

                if (isNewer(remoteVersion, currentVersion)) {
                    return new UpdateInfo(remoteVersion, chosenUrl, description, size);
                }
                return null;
            }
        }
        return null;
    }

    public static boolean isNewer(String remote, String current) {
        if (remote == null || current == null) return false;
        String[] r = split(remote.trim(), '.');
        String[] c = split(current.trim(), '.');
        int max = Math.max(r.length, c.length);
        for (int i = 0; i < max; i++) {
            int p = (i < r.length) ? parseNumber(r[i]) : 0;
            int q = (i < c.length) ? parseNumber(c[i]) : 0;
            if (p != q) {
                return p > q;
            }
        }
        return false;
    }

    private static int parseNumber(String s) {
        if (s == null) return 0;
        int n = 0;
        for (int i = 0; i < s.length() && i < 6; i++) {
            char ch = s.charAt(i);
            int digit = Character.digit(ch, 10);
            if (digit < 0) break;
            n = n * 10 + digit;
        }
        return n;
    }

    private static String[] split(String value, char delimiter) {
        if (value == null) return new String[0];
        Vector parts = new Vector();
        int start = 0;
        for (int i = 0; i < value.length(); i++) {
            if (value.charAt(i) == delimiter) {
                parts.addElement(value.substring(start, i));
                start = i + 1;
            }
        }
        parts.addElement(value.substring(start));
        String[] res = new String[parts.size()];
        parts.copyInto(res);
        return res;
    }

    private static String decode(String value) {
        if (value == null) return "";
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            for (int i = 0; i < value.length(); i++) {
                char c = value.charAt(i);
                if (c == '%') {
                    if (i + 2 < value.length()) {
                        int a = Character.digit(value.charAt(++i), 16);
                        int b = Character.digit(value.charAt(++i), 16);
                        if (a >= 0 && b >= 0) {
                            out.write(a * 16 + b);
                            continue;
                        }
                    }
                }
                if (c <= 127) {
                    out.write(c);
                }
            }
            return new String(out.toByteArray(), "UTF-8");
        } catch (Exception e) {
            return value;
        }
    }
}
