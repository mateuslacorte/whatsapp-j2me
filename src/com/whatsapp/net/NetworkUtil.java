package com.whatsapp.net;

import javax.microedition.io.Connector;
import javax.microedition.io.HttpConnection;
import javax.microedition.io.SocketConnection;
import java.io.IOException;
import com.whatsapp.storage.AccountStore;
import com.whatsapp.util.Base64;

/**
 * Universal network connection utility for J2ME.
 * Automatically adapts URLs for BlackBerry devices (enabling Wi-Fi and direct TCP)
 * while maintaining pure standard MIDP 2.0 behavior for Symbian, Nokia, and other devices.
 */
public class NetworkUtil {

    private static Boolean isBb = null;
    // Preferred transport mode for BlackBerry:
    // 0 = Wi-Fi direct shorthand (;interface=wifi)
    // 1 = Wi-Fi direct full (;deviceside=true;interface=wifi)
    // 2 = Direct TCP / Cellular APN (;deviceside=true)
    // 3 = Standard / BIS (no suffix)
    private static int preferredMode = 0;
    private static final int TOTAL_MODES = 4;

    public static boolean isBlackBerry() {
        if (isBb != null) {
            return isBb.booleanValue();
        }
        boolean bb = false;
        try {
            String platform = System.getProperty("microedition.platform");
            if (platform != null) {
                String p = platform.toLowerCase();
                if (p.indexOf("blackberry") >= 0 || p.indexOf("rim") >= 0) {
                    bb = true;
                }
            }
            if (!bb && System.getProperty("blackberry.device") != null) {
                bb = true;
            }
        } catch (Throwable t) {}
        isBb = new Boolean(bb);
        return bb;
    }

    public static String getUrlForMode(String url, int mode) {
        if (!isBlackBerry()) {
            return url;
        }
        if (mode == 0) {
            return url + ";interface=wifi";
        } else if (mode == 1) {
            return url + ";deviceside=true;interface=wifi";
        } else if (mode == 2) {
            return url + ";deviceside=true";
        } else {
            return url;
        }
    }

    /** Authorize only requests inside the configured bridge URL and attach device key. */
    public static void authorize(HttpConnection conn, String url) throws IOException {
        String base = AccountStore.getInstance().getBaseUrl();
        while (base.endsWith("/")) base = base.substring(0, base.length() - 1);
        if (!(url.equals(base) || url.startsWith(base + "/") || url.startsWith(base + "?"))) return;

        // Dynamic Cryptography: Attach device's secret key for opening the encrypted chat store
        String deviceKey = AccountStore.getInstance().getDeviceKey();
        if (deviceKey != null && deviceKey.length() > 0) {
            conn.setRequestProperty("X-Device-Key", deviceKey);
        }

        String username = AccountStore.BRIDGE_USERNAME;
        String password = AccountStore.BRIDGE_PASSWORD;
        if (username.length() == 0 && password.length() == 0) return;
        if (username.length() == 0 || password.length() == 0 || username.indexOf(':') >= 0) {
            throw new IOException("Invalid bridge Basic Auth credentials");
        }
        byte[] userPassBytes;
        try {
            userPassBytes = (username + ":" + password).getBytes("UTF-8");
        } catch (Exception e) {
            userPassBytes = (username + ":" + password).getBytes();
        }
        conn.setRequestProperty("Authorization", "Basic " + Base64.encode(userPassBytes));
    }

    public static HttpConnection openHttp(String url) throws IOException {
        return openHttp(url, HttpConnection.GET, Connector.READ_WRITE);
    }

    public static HttpConnection openHttp(String url, int mode) throws IOException {
        return openHttp(url, HttpConnection.GET, mode);
    }

    public static HttpConnection openHttp(String url, String method) throws IOException {
        return openHttp(url, method, Connector.READ_WRITE);
    }

    public static HttpConnection openHttp(String url, String method, int mode) throws IOException {
        String m = method != null ? method : HttpConnection.GET;
        if (!isBlackBerry()) {
            HttpConnection conn = (HttpConnection) Connector.open(url, mode);
            try {
                conn.setRequestMethod(m);
                authorize(conn, url);
                return conn;
            } catch (IOException e) {
                try { conn.close(); } catch (Exception ignored) {}
                throw e;
            }
        }

        IOException lastEx = null;
        for (int i = 0; i < TOTAL_MODES; i++) {
            int attempt;
            synchronized (NetworkUtil.class) {
                attempt = (preferredMode + i) % TOTAL_MODES;
            }
            String fullUrl = getUrlForMode(url, attempt);
            HttpConnection conn = null;
            try {
                conn = (HttpConnection) Connector.open(fullUrl, mode);
                conn.setRequestMethod(m);
                authorize(conn, url);
                synchronized (NetworkUtil.class) {
                    preferredMode = attempt;
                }
                return conn;
            } catch (IOException e) {
                if (conn != null) {
                    try { conn.close(); } catch (Exception ignored) {}
                }
                lastEx = e;
            } catch (SecurityException se) {
                if (conn != null) {
                    try { conn.close(); } catch (Exception ignored) {}
                }
                throw se;
            } catch (Exception e) {
                if (conn != null) {
                    try { conn.close(); } catch (Exception ignored) {}
                }
                lastEx = new IOException(e.getMessage() != null ? e.getMessage() : e.getClass().getName());
            }
        }
        if (lastEx != null) {
            throw lastEx;
        }
        throw new IOException("Unable to open HTTP connection");
    }

    public static HttpConnection openAndConnect(String url, String method, String userAgent) throws IOException {
        String m = method != null ? method : HttpConnection.GET;
        if (!isBlackBerry()) {
            HttpConnection conn = (HttpConnection) Connector.open(url, Connector.READ_WRITE);
            try {
                conn.setRequestMethod(m);
                if (userAgent != null) {
                    conn.setRequestProperty("User-Agent", userAgent);
                }
                authorize(conn, url);
                return conn;
            } catch (IOException e) {
                try { conn.close(); } catch (Exception ignored) {}
                throw e;
            }
        }

        IOException lastEx = null;
        for (int i = 0; i < TOTAL_MODES; i++) {
            int attempt;
            synchronized (NetworkUtil.class) {
                attempt = (preferredMode + i) % TOTAL_MODES;
            }
            String fullUrl = getUrlForMode(url, attempt);
            HttpConnection conn = null;
            try {
                conn = (HttpConnection) Connector.open(fullUrl, Connector.READ_WRITE);
                conn.setRequestMethod(m);
                if (userAgent != null) {
                    conn.setRequestProperty("User-Agent", userAgent);
                }
                authorize(conn, url);
                if (HttpConnection.GET.equals(m) || "HEAD".equals(m)) {
                    // Triggers the actual socket connection to verify transport
                    conn.getResponseCode();
                }
                synchronized (NetworkUtil.class) {
                    preferredMode = attempt;
                }
                return conn;
            } catch (IOException e) {
                if (conn != null) {
                    try { conn.close(); } catch (Exception ignored) {}
                }
                lastEx = e;
            } catch (SecurityException se) {
                if (conn != null) {
                    try { conn.close(); } catch (Exception ignored) {}
                }
                throw se;
            } catch (Exception e) {
                if (conn != null) {
                    try { conn.close(); } catch (Exception ignored) {}
                }
                lastEx = new IOException(e.getMessage() != null ? e.getMessage() : e.getClass().getName());
            }
        }
        if (lastEx != null) {
            throw lastEx;
        }
        throw new IOException("Unable to connect");
    }

    public static SocketConnection openSocket(String host, int port) throws IOException {
        String base = "socket://" + host + ":" + port;
        if (!isBlackBerry()) {
            return (SocketConnection) Connector.open(base, Connector.READ_WRITE, true);
        }

        IOException lastEx = null;
        for (int i = 0; i < TOTAL_MODES; i++) {
            int attempt = (preferredMode + i) % TOTAL_MODES;
            String fullUrl = getUrlForMode(base, attempt);
            try {
                SocketConnection conn = (SocketConnection) Connector.open(fullUrl, Connector.READ_WRITE, true);
                preferredMode = attempt;
                return conn;
            } catch (IOException e) {
                lastEx = e;
            } catch (SecurityException se) {
                throw se;
            } catch (Exception e) {
                lastEx = new IOException(e.getMessage() != null ? e.getMessage() : e.getClass().getName());
            }
        }
        if (lastEx != null) {
            throw lastEx;
        }
        throw new IOException("Unable to open socket");
    }
}
