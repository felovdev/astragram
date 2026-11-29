package com.astragram.core.util;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Offline postal tracking helper: recognises the common carrier number formats, validates them and
 * builds public tracking URLs. It performs no HTTP requests.
 */
public final class ParcelTracker {

    /** A supported carrier. */
    public static final class Carrier {
        public String id;
        public String name;
        public String urlTemplate;

        public Carrier() {
            this("", "", "");
        }

        public Carrier(String id, String name, String urlTemplate) {
            this.id = id == null ? "" : id;
            this.name = name == null ? "" : name;
            this.urlTemplate = urlTemplate == null ? "" : urlTemplate;
        }

        @Override
        public String toString() {
            return name + " (" + id + ")";
        }
    }

    private static final Carrier RUSSIAN_POST = new Carrier("russian-post",
            "\u041f\u043e\u0447\u0442\u0430 \u0420\u043e\u0441\u0441\u0438\u0438",
            "https://www.pochta.ru/tracking#%s");
    private static final Carrier CDEK = new Carrier("sdek",
            "\u0421\u0414\u042d\u041a",
            "https://www.cdek.ru/ru/tracking/?order_id=%s");
    private static final Carrier BOXBERRY = new Carrier("boxberry", "Boxberry",
            "https://boxberry.ru/tracking-page?id=%s");
    private static final Carrier DHL = new Carrier("dhl", "DHL Express",
            "https://www.dhl.com/global-en/home/tracking.html?tracking-id=%s");
    private static final Carrier UPS = new Carrier("ups", "UPS",
            "https://www.ups.com/track?loc=en_US&tracknum=%s");
    private static final Carrier FEDEX = new Carrier("fedex", "FedEx",
            "https://www.fedex.com/fedextrack/?trknbr=%s");
    private static final Carrier CHINA_POST = new Carrier("china-post", "China Post",
            "https://www.17track.net/en/track?nums=%s");
    private static final Carrier CAINIAO = new Carrier("cainiao", "Cainiao",
            "https://global.cainiao.com/detail.htm?mailNoList=%s");
    private static final Carrier AMAZON = new Carrier("amazon", "Amazon",
            "https://track.amazon.com/tracking/%s");

    private static final List<Carrier> CARRIERS;

    static {
        List<Carrier> all = new ArrayList<>();
        all.add(RUSSIAN_POST);
        all.add(CDEK);
        all.add(BOXBERRY);
        all.add(DHL);
        all.add(UPS);
        all.add(FEDEX);
        all.add(CHINA_POST);
        all.add(CAINIAO);
        all.add(AMAZON);
        CARRIERS = Collections.unmodifiableList(all);
    }

    private static final Pattern UPS_PATTERN = Pattern.compile("^1Z[0-9A-Z]{16}$");
    private static final Pattern AMAZON_PATTERN = Pattern.compile("^TB[A-Z]\\d{9,14}$");
    private static final Pattern DHL_PREFIX_PATTERN = Pattern.compile("^(JJD|JVGL|GM|JD)\\d{8,}$");
    private static final Pattern DHL_ZERO_PATTERN = Pattern.compile("^00\\d{8}$");
    private static final Pattern CHINA_POST_PATTERN = Pattern.compile("^[A-Z]{2}\\d{9}CN$");
    private static final Pattern RUSSIAN_POST_PATTERN = Pattern.compile("^[A-Z]{2}\\d{9}RU$");
    private static final Pattern CAINIAO_PATTERN = Pattern.compile("^(CNA|CAINIAO|CN)\\d{8,}$");
    private static final Pattern CAINIAO_LP_PATTERN = Pattern.compile("^LP\\d{12,}$");
    private static final Pattern FEDEX_PATTERN = Pattern.compile("^\\d{12}$|^\\d{15}$");
    private static final Pattern BOXBERRY_PATTERN = Pattern.compile("^(BB|BXB)\\d{8,}$|^\\d{11}$");
    private static final Pattern CDEK_PATTERN = Pattern.compile("^SDEK\\d{7,}$|^\\d{10}$");
    private static final Pattern RUSSIAN_POST_DIGITS = Pattern.compile("^\\d{14}$");
    private static final Pattern GENERIC_POST = Pattern.compile("^[A-Z]{2}\\d{9}[A-Z]{2}$");

    private ParcelTracker() {
    }

    public static List<Carrier> carriers() {
        return CARRIERS;
    }

    public static Carrier byId(String id) {
        if (id == null) {
            return null;
        }
        String needle = id.trim().toLowerCase(Locale.ROOT);
        for (Carrier carrier : CARRIERS) {
            if (carrier.id.equals(needle)) {
                return carrier;
            }
        }
        return null;
    }

    /** Detects the carrier by number format, or returns {@code null}. */
    public static Carrier detect(String number) {
        String normalized = normalize(number);
        if (normalized.isEmpty()) {
            return null;
        }
        try {
            if (UPS_PATTERN.matcher(normalized).matches()) {
                return UPS;
            }
            if (AMAZON_PATTERN.matcher(normalized).matches()) {
                return AMAZON;
            }
            if (DHL_PREFIX_PATTERN.matcher(normalized).matches()) {
                return DHL;
            }
            if (CHINA_POST_PATTERN.matcher(normalized).matches()) {
                return CHINA_POST;
            }
            if (RUSSIAN_POST_PATTERN.matcher(normalized).matches()
                    || RUSSIAN_POST_DIGITS.matcher(normalized).matches()) {
                return RUSSIAN_POST;
            }
            if (CAINIAO_PATTERN.matcher(normalized).matches()
                    || CAINIAO_LP_PATTERN.matcher(normalized).matches()) {
                return CAINIAO;
            }
            if (FEDEX_PATTERN.matcher(normalized).matches()) {
                return FEDEX;
            }
            if (BOXBERRY_PATTERN.matcher(normalized).matches()) {
                return BOXBERRY;
            }
            if (DHL_ZERO_PATTERN.matcher(normalized).matches()) {
                return DHL;
            }
            if (CDEK_PATTERN.matcher(normalized).matches()) {
                return CDEK;
            }
            if (GENERIC_POST.matcher(normalized).matches()) {
                return RUSSIAN_POST;
            }
        } catch (RuntimeException ignored) {
            return null;
        }
        return null;
    }

    /** Builds the public tracking URL; returns an empty string for missing input. */
    public static String trackingUrl(Carrier carrier, String number) {
        if (carrier == null || carrier.urlTemplate.isEmpty()) {
            return "";
        }
        String normalized = normalize(number);
        // normalize() keeps only [A-Z0-9], which is already URL-safe.
        return carrier.urlTemplate.replace("%s", normalized);
    }

    /** True when the number is a plausible tracking number. */
    public static boolean looksValid(String number) {
        String normalized = normalize(number);
        if (normalized.length() < 8 || normalized.length() > 40) {
            return false;
        }
        if (!normalized.matches("[A-Z0-9]+")) {
            return false;
        }
        return detect(normalized) != null;
    }

    private static String normalize(String number) {
        if (number == null) {
            return "";
        }
        return number.replaceAll("[^A-Za-z0-9]", "").toUpperCase(Locale.ROOT);
    }
}
