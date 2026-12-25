package com.power.powerarena;

import java.net.URI;

/** Only explicitly entered, local IPv4 server addresses are accepted. */
final class Endpoint {
    static String normalize(String input) {
        String s = input.trim();
        if (!s.contains("://")) s = "http://" + s;
        try {
            URI u = new URI(s);
            String h = u.getHost();
            if (!"http".equalsIgnoreCase(u.getScheme()) || h == null ||
                    u.getUserInfo() != null || u.getQuery() != null || u.getFragment() != null ||
                    !(u.getPath().isEmpty() || "/".equals(u.getPath()))) throw new Exception();
            String[] bits = h.split("\\.", -1);
            if (bits.length != 4) throw new Exception();
            int[] a = new int[4];
            for (int i=0;i<4;i++) {
                if (!bits[i].matches("0|[1-9][0-9]{0,2}")) throw new Exception();
                a[i] = Integer.parseInt(bits[i]);
                if (a[i]>255) throw new Exception();
            }
            boolean lan = a[0]==10 || (a[0]==192 && a[1]==168) ||
                    (a[0]==172 && a[1]>=16 && a[1]<=31);
            if (!lan || a[3]==255) throw new Exception();
            int port = u.getPort() == -1 ? 8787 : u.getPort();
            if (port < 1 || port > 65535) throw new Exception();
            return "http://" + h + ":" + port;
        } catch (Exception e) {
            throw new IllegalArgumentException("Enter a private LAN IPv4 address, e.g. 192.168.1.10:8787.");
        }
    }
}
