package com.astragram.core.net;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Deterministic proxy selection for Telegram traffic.
 *
 * <p>Rules, in order:</p>
 * <ol>
 *   <li>no network ({@code state.wifi == false && state.mobile == false}) -&gt; {@code -1};</li>
 *   <li>only enabled proxies that are allowed on the current network and support the target DC;</li>
 *   <li>media traffic prefers proxies marked media (or with a {@code media} type tag);</li>
 *   <li>the current proxy is sticky until {@link #FAILOVER_THRESHOLD} failures, then the next best
 *       proxy wins;</li>
 *   <li>ties are broken by priority (higher first), DC specificity (specific first) and list index.
 *   </li>
 * </ol>
 */
public final class ProxyRuleEngine {

    /** After this many consecutive failures the active proxy is rotated. */
    public static final int FAILOVER_THRESHOLD = 2;

    /** A proxy endpoint. Extra optional fields cover per-DC/network/media routing. */
    public static final class Proxy {
        public String id;
        public String type;
        public String host;
        public String secret;
        public int port;
        public int priority;
        public boolean enabled;

        /** DC this proxy is dedicated to; {@code 0} means any DC. */
        public int dcId;
        /** Only used for media traffic (photos, video, documents). */
        public boolean mediaOnly;
        public boolean wifiOnly;
        public boolean mobileOnly;

        public Proxy() {
            this.enabled = true;
        }

        public Proxy(String id, String type, String host, int port, String secret) {
            this.id = id;
            this.type = type;
            this.host = host;
            this.port = port;
            this.secret = secret;
            this.enabled = true;
        }

        public Proxy(String id, String type, String host, String secret, int port, int priority,
                     boolean enabled) {
            this.id = id;
            this.type = type;
            this.host = host;
            this.secret = secret;
            this.port = port;
            this.priority = priority;
            this.enabled = enabled;
        }

        /** Lower-cased type for tag checks. */
        public String normalizedType() {
            return type == null ? "" : type.trim().toLowerCase(Locale.ROOT);
        }
    }

    /** Runtime state: which proxy is active and how many failures it has accumulated. */
    public static final class State {
        public int activeProxyIndex;
        public int failCount;
        public boolean wifi;
        public boolean mobile;

        public State() {
        }

        public State(int activeProxyIndex, int failCount, boolean wifi, boolean mobile) {
            this.activeProxyIndex = activeProxyIndex;
            this.failCount = failCount;
            this.wifi = wifi;
            this.mobile = mobile;
        }

        public static State online() {
            return new State(-1, 0, true, true);
        }
    }

    private static final Pattern DC_TAG = Pattern.compile("(?<![A-Za-z0-9])dc[\\s_-]?(\\d{1,4})(?![0-9])");

    private ProxyRuleEngine() {
    }

    /**
     * Chooses the index of a proxy in {@code proxies}, or {@code -1} when nothing is usable.
     * Pure and deterministic for a given input.
     */
    public static int choose(List<Proxy> proxies, State state, int dcId, boolean media) {
        if (proxies == null || proxies.isEmpty()) {
            return -1;
        }
        State current = state == null ? new State() : state;
        if (!current.wifi && !current.mobile) {
            return -1;
        }

        List<Integer> candidates = new ArrayList<>();
        for (int i = 0; i < proxies.size(); i++) {
            Proxy proxy = proxies.get(i);
            if (proxy == null || !proxy.enabled) {
                continue;
            }
            if (!networkAllowed(proxy, current)) {
                continue;
            }
            if (!dcAllowed(proxy, dcId)) {
                continue;
            }
            if (!media && proxy.mediaOnly) {
                continue;
            }
            candidates.add(i);
        }
        if (candidates.isEmpty()) {
            return -1;
        }

        if (media) {
            List<Integer> specialized = new ArrayList<>();
            for (Integer index : candidates) {
                if (isMediaProxy(proxies.get(index))) {
                    specialized.add(index);
                }
            }
            if (!specialized.isEmpty()) {
                candidates = specialized;
            }
        }

        sortCandidates(proxies, candidates, dcId);

        int active = current.activeProxyIndex;
        boolean activePresent = candidates.contains(active);
        if (activePresent && current.failCount < FAILOVER_THRESHOLD) {
            return active;
        }
        if (activePresent && current.failCount >= FAILOVER_THRESHOLD && candidates.size() > 1) {
            for (Integer index : candidates) {
                if (index != active) {
                    return index;
                }
            }
        }
        return candidates.get(0);
    }

    /** Convenience helper: is the given proxy allowed by network/DC/media constraints? */
    public static boolean isUsable(Proxy proxy, State state, int dcId, boolean media) {
        if (proxy == null || !proxy.enabled) {
            return false;
        }
        State current = state == null ? new State() : state;
        if (!current.wifi && !current.mobile) {
            return false;
        }
        return networkAllowed(proxy, current) && dcAllowed(proxy, dcId)
                && (media || !proxy.mediaOnly);
    }

    private static boolean networkAllowed(Proxy proxy, State state) {
        if (proxy.wifiOnly && !state.wifi) {
            return false;
        }
        if (proxy.mobileOnly && !state.mobile) {
            return false;
        }
        String type = proxy.normalizedType();
        if (type.contains("wifi-only") && !state.wifi) {
            return false;
        }
        if (type.contains("mobile-only") && !state.mobile) {
            return false;
        }
        return true;
    }

    private static boolean dcAllowed(Proxy proxy, int dcId) {
        if (proxy.dcId != 0 && dcId > 0 && proxy.dcId != dcId) {
            return false;
        }
        List<Integer> tagged = dcTags(proxy);
        if (!tagged.isEmpty() && dcId > 0 && !tagged.contains(dcId)) {
            return false;
        }
        return true;
    }

    private static boolean isMediaProxy(Proxy proxy) {
        return proxy.mediaOnly || proxy.normalizedType().contains("media");
    }

    private static List<Integer> dcTags(Proxy proxy) {
        String type = proxy.normalizedType();
        if (type.isEmpty()) {
            return Collections.emptyList();
        }
        List<Integer> result = new ArrayList<>();
        Matcher matcher = DC_TAG.matcher(type);
        while (matcher.find()) {
            try {
                result.add(Integer.parseInt(matcher.group(1)));
            } catch (NumberFormatException ignored) {
                // ignore malformed tag
            }
        }
        return result;
    }

    private static void sortCandidates(final List<Proxy> proxies, List<Integer> candidates,
                                       final int dcId) {
        final int target = dcId;
        Collections.sort(candidates, new Comparator<Integer>() {
            @Override
            public int compare(Integer left, Integer right) {
                Proxy a = proxies.get(left);
                Proxy b = proxies.get(right);
                int byPriority = Integer.compare(b.priority, a.priority);
                if (byPriority != 0) {
                    return byPriority;
                }
                int bySpecificity = Boolean.compare(isDcSpecific(b, target), isDcSpecific(a, target));
                if (bySpecificity != 0) {
                    return bySpecificity;
                }
                return Integer.compare(left, right);
            }
        });
    }

    private static boolean isDcSpecific(Proxy proxy, int dcId) {
        if (proxy.dcId != 0 && (dcId <= 0 || proxy.dcId == dcId)) {
            return true;
        }
        List<Integer> tags = dcTags(proxy);
        return !tags.isEmpty() && (dcId <= 0 || tags.contains(dcId));
    }
}
