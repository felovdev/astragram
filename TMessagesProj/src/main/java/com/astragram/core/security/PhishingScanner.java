package com.astragram.core.security;

import com.astragram.core.util.Strings;

import java.io.UnsupportedEncodingException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Offline phishing URL scanner for astraGram.
 *
 * <p>The scanner never resolves or opens a link. It performs a manual RFC-3986-ish split of the
 * URL (scheme, userinfo, host, port, path, query), decodes punycode/percent escapes, and applies a
 * set of weighted heuristics: IDN homoglyphs, mixed scripts, raw IP literals, {@code @} userinfo,
 * odd ports, deep subdomains, link shorteners, risky TLDs, brand typosquatting and social
 * engineering keywords in the path. Every hit produces a {@link Finding} with a stable Latin
 * {@code code}, a Russian user-facing message and a positive weight.</p>
 *
 * <p>Scoring: the weights are summed and capped at 100; {@code SAFE < 35 <= SUSPICIOUS < 70 <=
 * DANGEROUS}. Empty or structurally invalid input is reported as {@code SAFE} with the single
 * finding {@code invalid} so that callers can distinguish "nothing to scan" from "clean link".</p>
 */
public final class PhishingScanner {

    public enum Risk {
        SAFE,
        SUSPICIOUS,
        DANGEROUS
    }

    /** One detected phishing signal. */
    public static final class Finding {
        public final String code;
        public final String message;
        public final int weight;

        public Finding(String code, String message, int weight) {
            this.code = code == null ? "" : code;
            this.message = message == null ? "" : message;
            this.weight = Math.max(0, weight);
        }

        public String code() {
            return code;
        }

        public String message() {
            return message;
        }

        public int weight() {
            return weight;
        }

        @Override
        public String toString() {
            return code + "(+" + weight + "): " + message;
        }
    }

    /** Result of scanning a single URL. Immutable. */
    public static final class Verdict {
        public final Risk risk;
        public final int score;
        public final List<Finding> findings;
        public final String url;
        public final String host;
        public final String registrableDomain;
        public final boolean punycode;

        public Verdict(Risk risk, int score, List<Finding> findings, String url, String host,
                String registrableDomain, boolean punycode) {
            this.risk = risk == null ? Risk.SAFE : risk;
            this.score = Math.max(0, Math.min(100, score));
            this.findings = Collections.unmodifiableList(
                    new ArrayList<Finding>(findings == null ? Collections.<Finding>emptyList() : findings));
            this.url = url == null ? "" : url;
            this.host = host == null ? "" : host;
            this.registrableDomain = registrableDomain == null ? "" : registrableDomain;
            this.punycode = punycode;
        }

        public Risk risk() {
            return risk;
        }

        public int score() {
            return score;
        }

        public List<Finding> findings() {
            return findings;
        }

        public String url() {
            return url;
        }

        public String host() {
            return host;
        }

        public String registrableDomain() {
            return registrableDomain;
        }

        public boolean punycode() {
            return punycode;
        }

        public boolean hasCode(String code) {
            if (code == null) {
                return false;
            }
            for (int i = 0; i < findings.size(); i++) {
                if (code.equals(findings.get(i).code)) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public String toString() {
            return risk + " " + score + "/100 host=" + host + " findings=" + findings;
        }
    }

    private static final Set<String> SHORTENERS = new HashSet<String>(Arrays.asList(
            "bit.ly", "bitly.com", "t.co", "tinyurl.com", "goo.gl", "ow.ly", "is.gd", "buff.ly",
            "cutt.ly", "rb.gy", "shorturl.at", "clck.ru", "vk.cc", "u.to", "t.ly", "rebrand.ly",
            "tiny.one", "s.id", "lnkd.in", "amzn.to", "dik.su", "qps.ru", "v.gd", "soo.gd",
            "shorte.st", "adf.ly", "bl.ink", "trib.al", "x.co", "po.st", "mcaf.ee", "tr.im"));

    private static final Set<String> RISKY_TLDS = new HashSet<String>(Arrays.asList(
            "tk", "ml", "ga", "cf", "gq", "top", "xyz", "click", "link", "work", "loan", "zip",
            "mov", "rest", "country", "stream", "download", "racing", "win", "bid", "date",
            "review", "party", "trade", "webcam", "science", "su", "icu", "buzz", "monster",
            "cyou", "sbs", "cam", "quest", "bar", "best", "life", "support", "money", "gift",
            "deals", "pw", "cc", "to"));

    /** Second-level suffixes that must be treated as one public suffix. */
    private static final Set<String> MULTI_SUFFIX = new HashSet<String>(Arrays.asList(
            "co.uk", "org.uk", "me.uk", "ac.uk", "gov.uk", "ltd.uk", "plc.uk",
            "com.ru", "net.ru", "org.ru", "gov.ru", "msk.ru", "spb.ru", "co.ru",
            "co.jp", "ne.jp", "or.jp", "ac.jp", "go.jp",
            "com.au", "net.au", "org.au", "edu.au", "gov.au",
            "co.nz", "net.nz", "org.nz", "govt.nz",
            "com.br", "net.br", "org.br", "gov.br",
            "co.in", "net.in", "org.in", "gov.in",
            "com.cn", "net.cn", "org.cn", "gov.cn",
            "com.tr", "net.tr", "org.tr", "gov.tr",
            "com.ua", "net.ua", "org.ua", "gov.ua", "in.ua",
            "co.kr", "or.kr", "go.kr",
            "com.mx", "com.sg", "com.hk", "com.tw", "com.my", "com.vn", "com.ph",
            "com.pk", "com.eg", "com.sa", "com.ar", "com.pl", "com.es", "com.co",
            "co.il", "org.il", "co.za", "co.id", "com.az", "com.by", "com.kz",
            "com.ge", "com.md", "com.uz", "com.kg", "com.tj", "com.am"));

    /** Brand names frequently imitated by phishing kits. */
    private static final String[] BRANDS = {
            "telegram", "whatsapp", "instagram", "google", "apple", "sberbank", "tinkoff",
            "gosuslugi", "vk", "ok", "wildberries", "ozon", "steam", "binance", "metamask",
            "paypal"
    };

    /** Official domains of the protected brands (never treated as typosquats/lures). */
    private static final Set<String> OFFICIAL_DOMAINS = new HashSet<String>(Arrays.asList(
            "telegram.org", "telegram.com", "telegram.me", "telegram.dog", "telegra.ph", "t.me",
            "whatsapp.com", "whatsapp.net", "instagram.com",
            "google.com", "google.ru", "google.co.uk", "apple.com", "icloud.com",
            "sberbank.ru", "sberbank.com", "sber.ru",
            "tinkoff.ru", "tbank.ru", "gosuslugi.ru",
            "vk.com", "vk.me", "vk.cc", "ok.ru", "odnoklassniki.ru",
            "wildberries.ru", "ozon.ru",
            "steamcommunity.com", "steampowered.com", "steam.com",
            "binance.com", "metamask.io", "paypal.com"));

    /** Latin look-alikes for characters from other scripts. */
    private static final String[][] HOMOGLYPHS = {
            {"\u0430", "a"}, {"\u0435", "e"}, {"\u043e", "o"}, {"\u0440", "p"}, {"\u0441", "c"},
            {"\u0443", "y"}, {"\u0445", "x"}, {"\u0456", "i"}, {"\u0457", "i"}, {"\u0458", "j"},
            {"\u0455", "s"}, {"\u04bb", "h"}, {"\u0501", "d"}, {"\u04cf", "l"}, {"\u0261", "g"},
            {"\u0432", "b"}, {"\u043d", "h"}, {"\u043a", "k"}, {"\u043c", "m"}, {"\u0442", "t"},
            {"\u03b1", "a"}, {"\u03bf", "o"}, {"\u03c1", "p"}, {"\u03b5", "e"}, {"\u03b9", "i"},
            {"\u03ba", "k"}, {"\u03bd", "v"}, {"\u03c4", "t"}, {"\u03c5", "u"}, {"\u03c7", "x"},
            {"\u03c2", "c"}, {"\u2010", "-"}, {"\u2011", "-"}, {"\uff0e", "."}, {"\u3002", "."},
            {"\uff20", "@"}, {"\uff0f", "/"}, {"\uff1a", ":"}, {"\u2215", "/"}, {"\u2044", "/"},
            {"\u2024", "."}, {"\u2027", "."}
    };

    private static final String[] SUSPICIOUS_PATH_WORDS = {
            "login", "log-in", "signin", "sign-in", "verify", "verification", "secure", "security",
            "account", "update", "confirm", "bonus", "prize", "seed", "wallet", "password",
            "passwd", "reset", "recover", "unlock", "support", "gift", "promo", "claim",
            "airdrop", "air-drop", "token", "connect", "authorize", "auth", "payment", "card",
            "cvv", "pin", "sms", "code", "refund", "invoice", "tracking", "delivery", "parcel",
            "\u0432\u043e\u0439\u0442\u0438", "\u0432\u0445\u043e\u0434", "\u043f\u043e\u0434\u0442\u0432\u0435\u0440\u0434\u0438\u0442\u044c",
            "\u043f\u043e\u0434\u0442\u0432\u0435\u0440\u0436\u0434\u0435\u043d\u0438\u0435", "\u0432\u0435\u0440\u0438\u0444\u0438\u043a\u0430\u0446",
            "\u043f\u0430\u0440\u043e\u043b\u044c", "\u043a\u043e\u0448\u0435\u043b", "\u0431\u043e\u043d\u0443\u0441", "\u043f\u0440\u0438\u0437",
            "\u0440\u043e\u0437\u044b\u0433\u0440\u044b\u0448", "\u043f\u043e\u0434\u0430\u0440\u043e\u043a", "\u0430\u043a\u0446\u0438\u044f",
            "\u0441\u043a\u0438\u0434\u043a\u0430", "\u0432\u043e\u0441\u0441\u0442\u0430\u043d\u043e\u0432", "\u0440\u0430\u0437\u0431\u043b\u043e\u043a\u0438\u0440",
            "\u0431\u0435\u0437\u043e\u043f\u0430\u0441\u043d", "\u043e\u043f\u043b\u0430\u0442", "\u043a\u0430\u0440\u0442\u0430",
            "\u0440\u0435\u043a\u0432\u0438\u0437\u0438\u0442", "\u0441\u0431\u0440\u043e\u0441", "\u0430\u043a\u043a\u0430\u0443\u043d\u0442",
            "\u043f\u043e\u0434\u0434\u0435\u0440\u0436\u043a", "\u0432\u044b\u0438\u0433\u0440\u044b\u0448", "\u0433\u043e\u043b\u043e\u0441\u043e\u0432\u0430\u043d",
            "\u0441\u0438\u0434-\u0444\u0440\u0430\u0437", "\u0441\u0435\u0435\u0434-\u0444\u0440\u0430\u0437", "\u043f\u0440\u0438\u0432\u0430\u0442\u043d",
            "\u0434\u0435\u043d\u044c\u0433\u0438", "\u043f\u0435\u0440\u0435\u0432\u043e\u0434"
    };

    private static final String[] BRAND_KEYWORDS = {
            "login", "signin", "verify", "secure", "account", "wallet", "bonus", "gift", "prize",
            "support", "update", "confirm", "auth"
    };

    private PhishingScanner() {
    }

    // ------------------------------------------------------------------ public API

    public static Verdict scan(String url) {
        String raw = url == null ? "" : url.trim();
        if (raw.isEmpty()) {
            return invalid(raw);
        }

        List<Finding> findings = new ArrayList<Finding>();
        boolean punycode = false;

        String work = raw;
        if (hasWhitespace(work)) {
            add(findings, "whitespace", "В URL есть пробелы или переносы строк", 10);
            work = stripWhitespace(work);
        }
        if (work.isEmpty()) {
            return invalid(raw);
        }

        if (hasControlChars(work)) {
            add(findings, "control_chars", "В URL найдены управляющие символы", 25);
        }
        if (hasBidiControls(work)) {
            add(findings, "bidi_override", "В URL найдены bidi-символы, скрывающие реальный адрес", 65);
        }
        if (hasZeroWidth(work)) {
            add(findings, "zero_width", "В URL найдены невидимые символы нулевой ширины", 20);
        }
        if (work.indexOf('\\') >= 0) {
            add(findings, "backslash", "В URL используется обратный слэш — адрес может быть замаскирован", 10);
        }
        String lowered = work.toLowerCase(Locale.ROOT);
        if (countOccurrences(lowered, "://") > 1) {
            add(findings, "double_scheme", "URL содержит несколько схем — вероятна маскировка", 45);
        }

        int colon = schemeEnd(work);
        String scheme = colon > 0 ? work.substring(0, colon).toLowerCase(Locale.ROOT) : null;
        String rest = colon > 0 ? work.substring(colon + 1) : work;

        if (scheme != null) {
            if ("javascript".equals(scheme) || "data".equals(scheme) || "vbscript".equals(scheme)) {
                add(findings, "active_content", "Ссылка содержит исполняемый контент (" + scheme
                        + ":), открывать её небезопасно", 100);
                return build(findings, raw, "", "", punycode);
            }
            if ("file".equals(scheme)) {
                add(findings, "file_scheme", "Ссылка указывает на локальный файл", 40);
            }
            if ("mailto".equals(scheme) || "tel".equals(scheme) || "tg".equals(scheme)) {
                // Not a web URL: nothing to score, and no "userinfo" false positive.
                return invalid(raw);
            }
            if ("http".equals(scheme)) {
                add(findings, "http_scheme", "Соединение без шифрования (http://), трафик можно перехватить", 35);
            } else if (!"https".equals(scheme) && !"tg".equals(scheme) && !"mailto".equals(scheme)
                    && !"tel".equals(scheme)) {
                add(findings, "unusual_scheme", "Необычная схема URL: " + scheme, 10);
            }
        }

        boolean authorityForm = rest.startsWith("//");
        if (authorityForm) {
            rest = rest.substring(2);
        } else if (rest.startsWith("/")) {
            add(findings, "malformed_slashes", "Некорректное количество слэшей после схемы", 10);
            while (rest.startsWith("/")) {
                rest = rest.substring(1);
            }
        }

        int end = indexOfAny(rest, "/?#");
        String authority = end < 0 ? rest : rest.substring(0, end);
        String tail = end < 0 ? "" : rest.substring(end);

        if (authority.isEmpty()) {
            return invalid(raw);
        }

        String userInfo = null;
        int atCount = countOccurrences(authority, "@");
        int at = authority.lastIndexOf('@');
        if (at >= 0) {
            userInfo = authority.substring(0, at);
            authority = authority.substring(at + 1);
            add(findings, "userinfo", "URL содержит символ @: настоящий адрес находится после него", 35);
            if (atCount > 1) {
                add(findings, "multi_userinfo", "Несколько символов @ в адресе — типичная маскировка", 10);
            }
            if (containsBrandToken(userInfo)) {
                add(findings, "userinfo_spoof", "В части до @ указан известный бренд — попытка выдать себя за него", 30);
            }
            if (userInfo.indexOf(':') >= 0) {
                add(findings, "embedded_credentials", "В ссылке передаются логин или пароль", 10);
            }
        }

        String host;
        int port = -1;
        if (authority.startsWith("[")) {
            int close = authority.indexOf(']');
            if (close < 0) {
                return invalid(raw);
            }
            host = authority.substring(1, close);
            String after = authority.substring(close + 1);
            if (after.startsWith(":")) {
                port = parsePort(after.substring(1), findings);
            } else if (!after.isEmpty()) {
                add(findings, "bad_host", "Некорректный IPv6-адрес в URL", 20);
            }
        } else {
            int lastColon = authority.lastIndexOf(':');
            if (lastColon > 0) {
                String portText = authority.substring(lastColon + 1);
                if (isDigits(portText)) {
                    port = parsePort(portText, findings);
                    host = authority.substring(0, lastColon);
                } else if (portText.isEmpty()) {
                    host = authority.substring(0, lastColon);
                    add(findings, "bad_port", "Пустой порт в URL", 10);
                } else {
                    host = authority;
                }
            } else {
                host = authority;
            }
        }

        if (host.endsWith(".")) {
            add(findings, "trailing_dot", "Адрес заканчивается точкой — обход фильтров", 5);
            while (host.endsWith(".")) {
                host = host.substring(0, host.length() - 1);
            }
        }
        if (host.isEmpty()) {
            return invalid(raw);
        }

        if (host.indexOf('%') >= 0) {
            String decodedHost = percentDecode(host);
            if (!decodedHost.equalsIgnoreCase(host)) {
                add(findings, "percent_host", "Хост закодирован через %-последовательности", 20);
                host = decodedHost;
            }
            if (host.toLowerCase(Locale.ROOT).contains("%25")) {
                add(findings, "double_encoding", "Двойное %-кодирование — обход проверок", 15);
            }
        }

        host = host.toLowerCase(Locale.ROOT);
        if (host.indexOf("..") >= 0) {
            add(findings, "empty_label", "Пустая метка в домене", 15);
        }

        // Punycode / IDN.
        String decodedHost = host;
        if (host.indexOf("xn--") >= 0) {
            punycode = true;
            add(findings, "punycode", "Домен в punycode (IDN): визуально может совпадать с известным сайтом", 25);
            String[] labels = host.split("\\.", -1);
            StringBuilder decoded = new StringBuilder(host.length());
            boolean failed = false;
            for (int i = 0; i < labels.length; i++) {
                if (i > 0) {
                    decoded.append('.');
                }
                String label = labels[i];
                if (label.startsWith("xn--")) {
                    try {
                        decoded.append(punycodeDecode(label.substring(4)));
                    } catch (RuntimeException e) {
                        failed = true;
                        decoded.append(label);
                    }
                } else {
                    decoded.append(label);
                }
            }
            if (failed) {
                add(findings, "bad_punycode", "Некорректная punycode-последовательность в домене", 20);
            } else {
                decodedHost = decoded.toString();
            }
        }

        if (hasNonAscii(decodedHost)) {
            String normalized = Normalizer.normalize(decodedHost, Normalizer.Form.NFKC);
            if (!normalized.equals(decodedHost)) {
                add(findings, "unicode_confusable", "В домене есть визуально похожие Unicode-символы", 20);
                decodedHost = normalized;
            }
        }

        String skeleton = skeleton(decodedHost);
        int scriptMask = scriptMask(decodedHost);
        boolean hasLatin = (scriptMask & 1) != 0;
        boolean hasCyrillic = (scriptMask & 2) != 0;
        boolean hasGreek = (scriptMask & 4) != 0;
        if ((hasLatin ? 1 : 0) + (hasCyrillic ? 1 : 0) + (hasGreek ? 1 : 0) >= 2) {
            add(findings, "mixed_script", "Домен смешивает алфавиты (латиница + кириллица/греческий) — подделка", 45);
        } else if (hasCyrillic || hasGreek) {
            add(findings, "non_ascii_host", "Домен содержит нелатинские символы", 10);
        }

        // IP literals.
        boolean ipLiteral = isIpLiteral(decodedHost);
        if (ipLiteral) {
            add(findings, "ip_literal", "Вместо домена указан IP-адрес — скрывает владельца сайта", 45);
            if (!tail.isEmpty()) {
                add(findings, "ip_with_path", "IP-адрес используется вместе с путём или параметрами", 10);
            }
        }

        // Ports.
        if (port >= 0) {
            if (port == 0 || port > 65535) {
                add(findings, "bad_port", "Некорректный порт в URL", 20);
            } else if (port != 80 && port != 443 && port != 8080 && port != 8443) {
                add(findings, "odd_port", "Нестандартный порт " + port + " — нетипично для настоящего сервиса", 15);
            }
            if ("http".equals(scheme) && port == 443) {
                add(findings, "port_scheme_mismatch", "Порт 443 используется вместе с http://", 10);
            }
            if ("https".equals(scheme) && port == 80) {
                add(findings, "port_scheme_mismatch", "Порт 80 используется вместе с https://", 10);
            }
        }

        if (!ipLiteral) {
            if (decodedHost.indexOf('.') < 0 && !"localhost".equals(decodedHost)) {
                if (scheme == null) {
                    return invalid(raw);
                }
                add(findings, "no_tld", "В домене нет доменной зоны верхнего уровня", 10);
            }

            String registrable = registrableDomain(decodedHost);
            boolean official = OFFICIAL_DOMAINS.contains(decodedHost)
                    || OFFICIAL_DOMAINS.contains(registrable);
            String tld = tldOf(decodedHost);
            if (RISKY_TLDS.contains(tld)) {
                add(findings, "risky_tld", "Домен в зоне ." + tld + ", часто используемой мошенниками", 35);
            }
            if (SHORTENERS.contains(decodedHost) || SHORTENERS.contains(registrable)) {
                add(findings, "url_shortener", "Сокращённая ссылка: реальный адрес скрыт перенаправлением", 35);
            }

            int labels = countLabels(decodedHost);
            int regLabels = countLabels(registrable);
            int subDepth = labels - regLabels;
            if (subDepth >= 3) {
                add(findings, "many_subdomains", "Слишком много поддоменов (" + subDepth
                        + ") — адрес замаскирован", Math.min(45, 15 + (subDepth - 3) * 10));
            }
            int len = decodedHost.length();
            if (len > 45) {
                add(findings, "long_host", "Очень длинный домен (" + len + " символов)", 20);
            } else if (len > 30) {
                add(findings, "long_host", "Длинный домен (" + len + " символов)", 10);
            }

            int hyphens = countChar(decodedHost, '-');
            if (hyphens >= 4) {
                add(findings, "many_hyphens", "Много дефисов в домене (" + hyphens + ")", 20);
            } else if (hyphens >= 2) {
                add(findings, "hyphens", "Дефисы в домене — частый приём фишеров", 10);
            }
            String[] hostLabels = decodedHost.split("\\.", -1);
            for (int i = 0; i < hostLabels.length; i++) {
                if (hostLabels[i].startsWith("-") || hostLabels[i].endsWith("-")) {
                    add(findings, "hyphen_edge", "Метка домена начинается или заканчивается дефисом", 5);
                    break;
                }
            }

            if (countDigits(decodedHost) >= 4 && !ipLiteral) {
                add(findings, "digits_in_host", "Много цифр в домене — похоже на одноразовый адрес", 10);
            }

            // Brand typosquatting and lures (official brand domains are exempt).
            String regCore = registrable.length() > 0 ? registrable.split("\\.", -1)[0] : decodedHost;
            boolean homoglyphBrand = false;
            boolean lure = false;
            boolean brandInSubdomain = false;
            for (int b = 0; b < BRANDS.length && !official; b++) {
                String brand = BRANDS[b];
                if (regCore.equals(brand)) {
                    add(findings, "brand_foreign_domain", "Домен использует бренд «" + brand
                            + "» в чужой зоне вместо официального сайта", 55);
                    break;
                }
                if (distanceWithin(regCore, brand)) {
                    add(findings, "brand_typosquat", "Домен «" + regCore + "» похож на бренд «" + brand
                            + "» (опечатка или подмена)", 75);
                    break;
                }
                if (!homoglyphBrand && !skeleton.equals(decodedHost) && labelSkeletonEquals(decodedHost, brand)) {
                    add(findings, "homoglyph_brand", "Подменённые символы в домене имитируют бренд «" + brand + "»", 50);
                    homoglyphBrand = true;
                }
                if (!brandInSubdomain && decodedHost.contains(".") && decodedHost.startsWith(brand + ".")
                        && !regCore.equals(brand)) {
                    add(findings, "brand_in_subdomain", "Бренд «" + brand + "» стоит только в поддомене, а домен чужой", 45);
                    brandInSubdomain = true;
                }
                if (!lure && hasBrandWord(decodedHost, brand) && !regCore.equals(brand)) {
                    add(findings, "brand_lure", "В домене есть бренд «" + brand + "» вместе с дополнительными словами", 25);
                    lure = true;
                }
            }

            if (!ipLiteral) {
                int hostKeywordHits = 0;
                for (int i = 0; i < BRAND_KEYWORDS.length && hostKeywordHits < 2; i++) {
                    if (decodedHost.contains(BRAND_KEYWORDS[i])) {
                        add(findings, "host_keyword", "Слово «" + BRAND_KEYWORDS[i] + "» в домене — приманка", 12);
                        hostKeywordHits++;
                    }
                }
            }
        }

        // Path / query.
        String decodedTail = percentDecode(tail);
        if (tailLowerContains(tail, "%25")) {
            add(findings, "double_encoding", "Двойное %-кодирование в пути — обход проверок", 15);
        }
        if (lowered.indexOf('%') >= 0) {
            add(findings, "percent_encoding", "URL содержит %-кодирование — может скрывать адрес или команды", 10);
        }
        if (decodedTail.indexOf('\0') >= 0) {
            add(findings, "null_byte", "В URL найден нулевой байт (%00)", 30);
        }
        String tailLower = decodedTail.toLowerCase(Locale.ROOT);
        if (tailLower.contains("://") || tailLower.contains("http:/") || tailLower.contains("https:/")) {
            add(findings, "scheme_in_path", "В пути URL спрятана вторая схема — подмена адреса", 40);
        }
        int pathWeight = 0;
        int matchedWords = 0;
        for (int i = 0; i < SUSPICIOUS_PATH_WORDS.length && pathWeight < 30; i++) {
            String word = SUSPICIOUS_PATH_WORDS[i];
            if (tailLower.contains(word)) {
                int add = Math.min(10, 30 - pathWeight);
                add(findings, "path_keyword", "В ссылке есть слово «" + word + "» — типичная приманка", add);
                pathWeight += add;
                matchedWords++;
            }
        }
        if (matchedWords >= 3) {
            add(findings, "path_lure", "Path содержит набор фишинговых слов", 10);
        }

        return build(findings, raw, decodedHost, registrableDomain(decodedHost), punycode);
    }

    public static List<Verdict> scanBatch(List<String> urls) {
        if (urls == null || urls.isEmpty()) {
            return Collections.emptyList();
        }
        List<Verdict> result = new ArrayList<Verdict>(urls.size());
        for (int i = 0; i < urls.size(); i++) {
            result.add(scan(urls.get(i)));
        }
        return Collections.unmodifiableList(result);
    }

    // ------------------------------------------------------------------ scoring

    private static Verdict build(List<Finding> findings, String url, String host,
            String registrableDomain, boolean punycode) {
        int score = 0;
        for (int i = 0; i < findings.size(); i++) {
            score += findings.get(i).weight;
        }
        if (score > 100) {
            score = 100;
        }
        Risk risk = score >= 70 ? Risk.DANGEROUS : (score >= 35 ? Risk.SUSPICIOUS : Risk.SAFE);
        return new Verdict(risk, score, findings, url, host, registrableDomain, punycode);
    }

    private static Verdict invalid(String url) {
        List<Finding> findings = new ArrayList<Finding>(1);
        findings.add(new Finding("invalid", "Пустой или некорректный URL — проверять нечего", 0));
        return new Verdict(Risk.SAFE, 0, findings, url, "", "", false);
    }

    private static void add(List<Finding> findings, String code, String message, int weight) {
        if (weight <= 0) {
            return;
        }
        findings.add(new Finding(code, message, weight));
    }

    // ------------------------------------------------------------------ parsing helpers

    private static int schemeEnd(String s) {
        int colon = s.indexOf(':');
        if (colon <= 0 || colon > 32) {
            return -1;
        }
        char first = s.charAt(0);
        if (!((first >= 'a' && first <= 'z') || (first >= 'A' && first <= 'Z'))) {
            return -1;
        }
        for (int i = 1; i < colon; i++) {
            char c = s.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9') || c == '+' || c == '-' || c == '.';
            if (!ok) {
                return -1;
            }
        }
        // Do not treat "host:8080/path" as a scheme.
        String before = s.substring(0, colon);
        if (before.indexOf('.') >= 0 || before.indexOf('@') >= 0) {
            return -1;
        }
        return colon;
    }

    private static int parsePort(String text, List<Finding> findings) {
        if (text.isEmpty()) {
            return -1;
        }
        if (!isDigits(text) || text.length() > 5) {
            add(findings, "bad_port", "Некорректный порт в URL", 15);
            return -1;
        }
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            add(findings, "bad_port", "Некорректный порт в URL", 15);
            return -1;
        }
    }

    private static String tldOf(String host) {
        int dot = host.lastIndexOf('.');
        return dot >= 0 && dot + 1 < host.length() ? host.substring(dot + 1) : "";
    }

    private static int countLabels(String host) {
        if (host == null || host.isEmpty()) {
            return 0;
        }
        int count = 1;
        for (int i = 0; i < host.length(); i++) {
            if (host.charAt(i) == '.') {
                count++;
            }
        }
        return count;
    }

    /** Registrable domain using a compact public-suffix heuristic (co.uk, com.ru, ...). */
    public static String registrableDomain(String host) {
        if (host == null) {
            return "";
        }
        String h = host.trim().toLowerCase(Locale.ROOT);
        if (h.isEmpty() || isIpLiteral(h)) {
            return h;
        }
        String[] labels = h.split("\\.", -1);
        if (labels.length <= 2) {
            return h;
        }
        int n = labels.length;
        String lastTwo = labels[n - 2] + "." + labels[n - 1];
        if (MULTI_SUFFIX.contains(lastTwo) && n >= 3) {
            return labels[n - 3] + "." + lastTwo;
        }
        return lastTwo;
    }

    private static boolean isIpLiteral(String host) {
        if (host == null || host.isEmpty()) {
            return false;
        }
        String h = host;
        if (h.startsWith("[") && h.endsWith("]")) {
            h = h.substring(1, h.length() - 1);
        }
        if (h.indexOf(':') >= 0 && h.indexOf('.') < 0) {
            return isIpv6(h);
        }
        String[] parts = h.split("\\.", -1);
        if (parts.length == 4) {
            boolean any = false;
            for (int i = 0; i < 4; i++) {
                String p = parts[i];
                if (p.isEmpty()) {
                    return false;
                }
                if (isDigits(p)) {
                    any = true;
                    try {
                        if (Integer.parseInt(p) > 255) {
                            return false;
                        }
                    } catch (NumberFormatException e) {
                        return false;
                    }
                } else if (isHexNumber(p) || isOctalNumber(p)) {
                    any = true;
                } else {
                    return false;
                }
            }
            return any;
        }
        if (parts.length == 1 && isDigits(h) && h.length() >= 8) {
            // Decimal 32-bit form, e.g. 2130706433 == 127.0.0.1
            try {
                long value = Long.parseLong(h);
                return value >= 0 && value <= 0xFFFFFFFFL;
            } catch (NumberFormatException e) {
                return false;
            }
        }
        if (parts.length >= 2 && parts.length <= 4) {
            boolean any = false;
            for (int i = 0; i < parts.length; i++) {
                String p = parts[i];
                if (p.isEmpty()) {
                    return false;
                }
                if (!isDigits(p) && !isHexNumber(p) && !isOctalNumber(p)) {
                    return false;
                }
                any = true;
            }
            return any;
        }
        return false;
    }

    private static boolean isIpv6(String h) {
        if (h.indexOf(':') < 0) {
            return false;
        }
        boolean group = false;
        for (int i = 0; i < h.length(); i++) {
            char c = h.charAt(i);
            if (c == ':') {
                group = false;
            } else if ((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F')) {
                group = true;
            } else {
                return false;
            }
        }
        return group;
    }

    private static boolean isHexNumber(String s) {
        if (s.length() < 3 || s.charAt(0) != '0' || (s.charAt(1) != 'x' && s.charAt(1) != 'X')) {
            return false;
        }
        for (int i = 2; i < s.length(); i++) {
            if (Character.digit(s.charAt(i), 16) < 0) {
                return false;
            }
        }
        return true;
    }

    private static boolean isOctalNumber(String s) {
        if (s.length() < 2 || s.charAt(0) != '0') {
            return false;
        }
        for (int i = 1; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '7') {
                return false;
            }
        }
        return true;
    }

    private static boolean isDigits(String s) {
        if (s == null || s.isEmpty()) {
            return false;
        }
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) < '0' || s.charAt(i) > '9') {
                return false;
            }
        }
        return true;
    }

    private static int indexOfAny(String s, String chars) {
        for (int i = 0; i < s.length(); i++) {
            if (chars.indexOf(s.charAt(i)) >= 0) {
                return i;
            }
        }
        return -1;
    }

    private static int countOccurrences(String haystack, String needle) {
        int count = 0;
        int from = 0;
        while (from <= haystack.length() - needle.length()) {
            int idx = haystack.indexOf(needle, from);
            if (idx < 0) {
                break;
            }
            count++;
            from = idx + needle.length();
        }
        return count;
    }

    private static int countChar(String s, char c) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) == c) {
                n++;
            }
        }
        return n;
    }

    private static int countDigits(String s) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '0' && c <= '9') {
                n++;
            }
        }
        return n;
    }

    private static boolean tailLowerContains(String tail, String needle) {
        return tail != null && tail.toLowerCase(Locale.ROOT).contains(needle);
    }

    private static boolean hasWhitespace(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (Character.isWhitespace(s.charAt(i))) {
                return true;
            }
        }
        return false;
    }

    private static String stripWhitespace(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (!Character.isWhitespace(c)) {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static boolean hasControlChars(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ((c < 0x20 && c != '\t' && c != '\n' && c != '\r') || c == 0x7F) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasBidiControls(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ((c >= 0x202A && c <= 0x202E) || (c >= 0x2066 && c <= 0x2069)
                    || c == 0x200E || c == 0x200F || c == 0x061C) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasZeroWidth(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == 0x200B || c == 0x200C || c == 0x200D || c == 0xFEFF || c == 0x180E) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasNonAscii(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) > 0x7F) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ scripts / homoglyphs

    private static int scriptMask(String host) {
        int mask = 0;
        for (int i = 0; i < host.length(); i++) {
            char c = host.charAt(i);
            if (!Character.isLetter(c)) {
                continue;
            }
            Character.UnicodeScript script = Character.UnicodeScript.of(c);
            if (script == Character.UnicodeScript.LATIN) {
                mask |= 1;
            } else if (script == Character.UnicodeScript.CYRILLIC) {
                mask |= 2;
            } else if (script == Character.UnicodeScript.GREEK) {
                mask |= 4;
            }
        }
        return mask;
    }

    private static String skeleton(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            char mapped = c;
            for (int j = 0; j < HOMOGLYPHS.length; j++) {
                if (HOMOGLYPHS[j][0].charAt(0) == c) {
                    mapped = HOMOGLYPHS[j][1].charAt(0);
                    break;
                }
            }
            sb.append(mapped);
        }
        return sb.toString();
    }

    private static String skeletonOf(String s) {
        return skeleton(s.toLowerCase(Locale.ROOT));
    }

    private static boolean labelSkeletonEquals(String host, String brand) {
        String[] labels = host.split("\\.", -1);
        for (int i = 0; i < labels.length; i++) {
            String sk = skeleton(labels[i]);
            if (sk.equals(brand) && !labels[i].equals(brand)) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasBrandWord(String host, String brand) {
        String[] labels = host.split("\\.");
        for (int i = 0; i < labels.length; i++) {
            String[] tokens = labels[i].split("[^a-z0-9]+");
            for (int j = 0; j < tokens.length; j++) {
                if (tokens[j].equals(brand)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean containsBrandToken(String value) {
        if (value == null || value.isEmpty()) {
            return false;
        }
        String lower = value.toLowerCase(Locale.ROOT);
        String normalized = skeleton(lower);
        String[] tokens = lower.split("[^a-z0-9]+");
        for (int i = 0; i < tokens.length; i++) {
            if (tokens[i].isEmpty()) {
                continue;
            }
            for (int b = 0; b < BRANDS.length; b++) {
                if (tokens[i].equals(BRANDS[b])) {
                    return true;
                }
            }
        }
        return normalized.contains("telegram") || normalized.contains("sberbank")
                || normalized.contains("gosuslugi") || normalized.contains("whatsapp");
    }

    private static boolean distanceWithin(String candidate, String brand) {
        if (candidate == null || brand == null || candidate.isEmpty()) {
            return false;
        }
        if (candidate.equals(brand)) {
            return false;
        }
        if (brand.length() <= 3) {
            // Very short brands (vk, ok) would otherwise match each other: only allow a
            // longer token that starts with the brand and has at most one insertion/replacement.
            if (candidate.length() <= brand.length() || candidate.length() > brand.length() + 2) {
                return false;
            }
            return candidate.startsWith(brand) && Strings.levenshtein(candidate, brand) <= 1;
        }
        if (Math.abs(candidate.length() - brand.length()) > 2) {
            return false;
        }
        return Strings.levenshtein(candidate, brand) <= 2;
    }

    // ------------------------------------------------------------------ punycode (RFC 3492)

    static String punycodeDecode(String input) {
        if (input == null || input.isEmpty()) {
            return input == null ? "" : input;
        }
        StringBuilder output = new StringBuilder(input.length());
        int pos = 0;
        int delim = input.lastIndexOf('-');
        if (delim > 0) {
            for (int i = 0; i < delim; i++) {
                char c = input.charAt(i);
                if (c >= 0x80) {
                    throw new IllegalArgumentException("Bad punycode basic code point");
                }
                output.append(c);
            }
            pos = delim + 1;
        }
        long n = 0x80;
        long i = 0;
        int bias = 72;
        while (pos < input.length()) {
            long oldi = i;
            long w = 1;
            for (int k = 36; ; k += 36) {
                if (pos >= input.length()) {
                    throw new IllegalArgumentException("Truncated punycode");
                }
                int digit = punycodeDigit(input.charAt(pos++));
                if (digit < 0) {
                    throw new IllegalArgumentException("Bad punycode digit");
                }
                i += digit * w;
                if (i > 0x7FFFFFFFL) {
                    throw new IllegalArgumentException("Punycode overflow");
                }
                int t = k <= bias ? 1 : (k >= bias + 26 ? 26 : k - bias);
                if (digit < t) {
                    break;
                }
                w *= (36L - t);
                if (w > 0x7FFFFFFFL) {
                    throw new IllegalArgumentException("Punycode overflow");
                }
            }
            int outLen = output.length() + 1;
            bias = punycodeAdapt(i - oldi, outLen, oldi == 0);
            n += i / outLen;
            i = i % outLen;
            if (n > 0x10FFFFL || n < 0) {
                throw new IllegalArgumentException("Punycode code point out of range");
            }
            output.insert((int) i, new String(Character.toChars((int) n)));
            i++;
        }
        return output.toString();
    }

    private static int punycodeDigit(char c) {
        if (c >= 'a' && c <= 'z') {
            return c - 'a';
        }
        if (c >= 'A' && c <= 'Z') {
            return c - 'A';
        }
        if (c >= '0' && c <= '9') {
            return c - '0' + 26;
        }
        return -1;
    }

    private static int punycodeAdapt(long delta, int numPoints, boolean firstTime) {
        int k = 0;
        delta = firstTime ? delta / 700 : delta / 2;
        delta += delta / numPoints;
        while (delta > ((36 - 1) * 26) / 2) {
            delta /= (36 - 1);
            k += 36;
        }
        long result = k + (36L * (long) (int) delta) / (delta + 38);
        return (int) result;
    }

    // ------------------------------------------------------------------ percent decoding

    private static String percentDecode(String s) {
        if (s == null || s.isEmpty() || s.indexOf('%') < 0) {
            return s == null ? "" : s;
        }
        byte[] buffer = new byte[s.length() * 4 + 8];
        int n = 0;
        for (int i = 0; i < s.length(); ) {
            char c = s.charAt(i);
            if (c == '%' && i + 2 < s.length()) {
                int hi = Character.digit(s.charAt(i + 1), 16);
                int lo = Character.digit(s.charAt(i + 2), 16);
                if (hi >= 0 && lo >= 0) {
                    buffer[n++] = (byte) ((hi << 4) | lo);
                    i += 3;
                    continue;
                }
            }
            if (c < 0x80) {
                buffer[n++] = (byte) c;
                i++;
            } else {
                String chunk;
                if (Character.isHighSurrogate(c) && i + 1 < s.length()) {
                    chunk = s.substring(i, i + 2);
                    i += 2;
                } else {
                    chunk = String.valueOf(c);
                    i++;
                }
                byte[] utf8 = Strings.utf8(chunk);
                if (n + utf8.length > buffer.length) {
                    byte[] bigger = new byte[Math.max(buffer.length * 2, n + utf8.length)];
                    System.arraycopy(buffer, 0, bigger, 0, n);
                    buffer = bigger;
                }
                System.arraycopy(utf8, 0, buffer, n, utf8.length);
                n += utf8.length;
            }
        }
        try {
            return new String(buffer, 0, n, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            return s;
        }
    }
}
