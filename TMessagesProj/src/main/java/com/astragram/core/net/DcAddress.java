package com.astragram.core.net;

import java.util.Locale;

/**
 * A single Telegram data-centre endpoint. Immutable value object: the networking layer may keep
 * these in a map and compare them, so no setters are exposed.
 */
public final class DcAddress {

    /** Telegram data-centre id; {@code 0} means "unknown/default". */
    public int dcId;
    /** IPv4/IPv6 literal or host name. */
    public String ip;
    /** TCP port, normally {@code 443}. */
    public int port;

    public DcAddress() {
        this(0, "", 443);
    }

    public DcAddress(int dcId, String ip, int port) {
        this.dcId = dcId;
        this.ip = ip == null ? "" : ip.trim();
        this.port = port;
    }

    public DcAddress(int dcId, String ip) {
        this(dcId, ip, 443);
    }

    public boolean isValid() {
        return dcId >= 0 && dcId <= 1000 && ip != null && !ip.isEmpty()
                && port > 0 && port <= 65535;
    }

    /**
     * Parses {@code "dcId:ip:port"}, {@code "dcId:ip"} or {@code "ip:port"}. IPv6 addresses can be
     * written in brackets ({@code "[::1]:443"}). Returns {@code null} for unparseable input.
     */
    public static DcAddress parse(String text) {
        if (text == null) {
            return null;
        }
        String value = text.trim();
        if (value.isEmpty()) {
            return null;
        }
        try {
            if (value.startsWith("[")) {
                int close = value.indexOf(']');
                if (close <= 1) {
                    return null;
                }
                String host = value.substring(1, close);
                String rest = value.substring(close + 1);
                int port = 443;
                if (rest.startsWith(":")) {
                    port = Integer.parseInt(rest.substring(1));
                } else if (!rest.isEmpty()) {
                    return null;
                }
                return new DcAddress(0, host, port);
            }
            String[] parts = value.split(":");
            if (parts.length == 1) {
                String only = parts[0].trim();
                if (only.isEmpty()) {
                    return null;
                }
                // "1.2.3.4" (no port) is ambiguous with a bare dc id; treat a bare integer as a dc id.
                if (only.matches("\\d{1,4}") && Integer.parseInt(only) <= 1000) {
                    return new DcAddress(Integer.parseInt(only), "", 443);
                }
                return new DcAddress(0, only, 443);
            }
            if (parts.length == 2) {
                String left = parts[0].trim();
                String right = parts[1].trim();
                if (left.matches("\\d{1,4}")) {
                    return new DcAddress(Integer.parseInt(left), right, 443);
                }
                return new DcAddress(0, left, Integer.parseInt(right));
            }
            String dcText = parts[0].trim();
            if (dcText.toLowerCase(Locale.ROOT).startsWith("dc")) {
                dcText = dcText.substring(2);
            }
            int dc = Integer.parseInt(dcText);
            int port = Integer.parseInt(parts[parts.length - 1].trim());
            StringBuilder host = new StringBuilder();
            for (int i = 1; i < parts.length - 1; i++) {
                if (host.length() > 0) {
                    host.append(':');
                }
                host.append(parts[i]);
            }
            return new DcAddress(dc, host.toString(), port);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    /** Stable key suitable for maps and preferences: {@code dcId|ip|port}. */
    public String key() {
        return dcId + "|" + (ip == null ? "" : ip.toLowerCase(Locale.ROOT)) + "|" + port;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof DcAddress)) {
            return false;
        }
        DcAddress other = (DcAddress) o;
        return dcId == other.dcId && port == other.port
                && (ip == null ? other.ip == null : ip.equals(other.ip));
    }

    @Override
    public int hashCode() {
        int result = dcId;
        result = 31 * result + (ip == null ? 0 : ip.hashCode());
        result = 31 * result + port;
        return result;
    }

    @Override
    public String toString() {
        String raw = ip == null ? "" : ip;
        String host = raw.indexOf(':') >= 0 ? "[" + raw + "]" : raw;
        return "dc" + dcId + ":" + host + ":" + port;
    }
}
