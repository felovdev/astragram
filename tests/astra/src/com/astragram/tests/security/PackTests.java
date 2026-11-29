package com.astragram.tests.security;

import com.astragram.core.security.FileThreatScanner;
import com.astragram.core.security.PasswordGenerator;
import com.astragram.core.security.PhishingScanner;
import com.astragram.core.security.SecureVault;
import com.astragram.core.security.TotpEngine;

import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Standalone test pack for com.astragram.core.security. No JUnit, no Android, Java 8 only.
 *
 * <p>Run: {@code java -cp <classes> com.astragram.tests.security.PackTests}. Exit code 0 means
 * every check passed.</p>
 */
public final class PackTests {

    private static int passed;
    private static int failed;

    private static final String RFC_SECRET_SHA1 = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ";

    /** Symbol alphabet left after the default ambiguous-character filter. */
    private static final String SYMBOLS = "!@#$%^&*-_=+;:,.?~";

    /** Full symbol alphabet (used when the ambiguous filter is disabled). */
    private static final String FULL_SYMBOLS = "!@#$%^&*()-_=+[]{};:,.?/|~";

    private interface Block {
        void run() throws Exception;
    }

    public static void main(String[] args) {
        System.out.println("== astraGram security pack tests ==");
        try {
            phishingTests();
            fileTests();
            totpTests();
            vaultTests();
            passwordTests();
        } catch (Throwable t) {
            failed++;
            System.out.println("FAIL: unexpected exception: " + t);
            t.printStackTrace(System.out);
        }
        System.out.println("-----------------------------------");
        System.out.println("PASS=" + passed + " FAIL=" + failed);
        System.exit(failed == 0 ? 0 : 1);
    }

    // ------------------------------------------------------------------ helpers

    private static void check(boolean condition, String message) {
        if (condition) {
            passed++;
        } else {
            failed++;
            System.out.println("FAIL: " + message);
        }
    }

    private static void eq(Object expected, Object actual, String message) {
        boolean ok = expected == null ? actual == null : expected.equals(actual);
        check(ok, message + " (expected=" + expected + ", actual=" + actual + ")");
    }

    private static void eq(long expected, long actual, String message) {
        check(expected == actual, message + " (expected=" + expected + ", actual=" + actual + ")");
    }

    private static void near(double expected, double actual, double epsilon, String message) {
        check(Math.abs(expected - actual) <= epsilon,
                message + " (expected=" + expected + ", actual=" + actual + ")");
    }

    private static void checkThrows(String message, Block block) {
        try {
            block.run();
            failed++;
            System.out.println("FAIL: " + message + " (no exception thrown)");
        } catch (Exception expected) {
            passed++;
        }
    }

    private static byte[] ascii(String s) {
        try {
            return s.getBytes("UTF-8");
        } catch (java.io.UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String utf8(byte[] data) {
        try {
            return new String(data, "UTF-8");
        } catch (java.io.UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static boolean containsAny(String haystack, String chars) {
        for (int i = 0; i < haystack.length(); i++) {
            if (chars.indexOf(haystack.charAt(i)) >= 0) {
                return true;
            }
        }
        return false;
    }

    private static String base32(byte[] data) {
        String alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
        StringBuilder sb = new StringBuilder((data.length * 8 + 4) / 5);
        int buffer = 0;
        int bits = 0;
        for (int i = 0; i < data.length; i++) {
            buffer = (buffer << 8) | (data[i] & 0xFF);
            bits += 8;
            while (bits >= 5) {
                sb.append(alphabet.charAt((buffer >> (bits - 5)) & 0x1F));
                bits -= 5;
            }
        }
        if (bits > 0) {
            sb.append(alphabet.charAt((buffer << (5 - bits)) & 0x1F));
        }
        return sb.toString();
    }

    private static boolean has(PhishingScanner.Verdict v, String code) {
        return v != null && v.hasCode(code);
    }

    private static boolean has(FileThreatScanner.Verdict v, String code) {
        return v != null && v.hasCode(code);
    }

    // ------------------------------------------------------------------ phishing

    private static void phishingTests() {
        System.out.println("[phishing]");
        PhishingScanner.Verdict safe = PhishingScanner.scan("https://telegram.org");
        eq(PhishingScanner.Risk.SAFE, safe.risk, "normal URL is SAFE");
        eq(0, safe.score, "normal URL score is 0");
        eq("telegram.org", safe.host, "normal host parsed");
        eq("telegram.org", safe.registrableDomain, "normal registrable domain");
        check(!safe.punycode, "normal URL is not punycode");
        check(safe.findings.isEmpty(), "normal URL has no findings");
        check(safe.score < 35, "normal URL below suspicious threshold");

        PhishingScanner.Verdict www = PhishingScanner.scan("https://www.telegram.org/");
        eq(PhishingScanner.Risk.SAFE, www.risk, "www subdomain is SAFE");
        eq("telegram.org", www.registrableDomain, "www registrable domain");

        eq(PhishingScanner.Risk.SAFE, PhishingScanner.scan("").risk, "empty URL is SAFE");
        check(has(PhishingScanner.scan(null), "invalid"), "null URL has invalid finding");
        check(has(PhishingScanner.scan("not a url"), "invalid"), "garbage URL has invalid finding");
        eq("", PhishingScanner.scan("not a url").host, "invalid URL has empty host");

        PhishingScanner.Verdict plain = PhishingScanner.scan("http://telegram.org");
        eq(PhishingScanner.Risk.SUSPICIOUS, plain.risk, "http:// is SUSPICIOUS");
        check(has(plain, "http_scheme"), "http scheme finding present");
        check(plain.score >= 35 && plain.score < 70, "http scheme score in suspicious band");

        PhishingScanner.Verdict ip = PhishingScanner.scan("http://192.168.1.1/login");
        eq(PhishingScanner.Risk.DANGEROUS, ip.risk, "IP + login is DANGEROUS");
        check(has(ip, "ip_literal"), "IP literal finding");
        eq("192.168.1.1", ip.host, "IP host parsed");

        PhishingScanner.Verdict ipOnly = PhishingScanner.scan("https://1.1.1.1");
        eq(PhishingScanner.Risk.SUSPICIOUS, ipOnly.risk, "bare IP is SUSPICIOUS");
        check(has(ipOnly, "ip_literal"), "bare IP finding");

        PhishingScanner.Verdict puny = PhishingScanner.scan("https://xn--80ak6aa92e.com");
        eq(PhishingScanner.Risk.DANGEROUS, puny.risk, "punycode homograph is DANGEROUS");
        check(puny.punycode, "punycode flag set");
        check(has(puny, "punycode"), "punycode finding");
        check(puny.host.indexOf("xn--") < 0, "punycode host is decoded for display");
        check(has(puny, "homoglyph_brand") || has(puny, "mixed_script"),
                "punycode homograph explained");

        PhishingScanner.Verdict homoglyph = PhishingScanner.scan("https://\u0430pple.com");
        eq(PhishingScanner.Risk.DANGEROUS, homoglyph.risk, "Cyrillic homoglyph is DANGEROUS");
        check(has(homoglyph, "mixed_script"), "mixed script finding for Cyrillic a");
        check(homoglyph.host.startsWith("\u0430"), "homoglyph host keeps unicode");

        PhishingScanner.Verdict shortener = PhishingScanner.scan("https://bit.ly/abc");
        eq(PhishingScanner.Risk.SUSPICIOUS, shortener.risk, "shortener is SUSPICIOUS");
        check(has(shortener, "url_shortener"), "shortener finding");

        PhishingScanner.Verdict userinfo = PhishingScanner.scan("https://telegram.org@evil.tk/login");
        eq(PhishingScanner.Risk.DANGEROUS, userinfo.risk, "userinfo spoof is DANGEROUS");
        eq("evil.tk", userinfo.host, "host after @ is used");
        eq("evil.tk", userinfo.registrableDomain, "registrable after @");
        check(has(userinfo, "userinfo"), "userinfo finding");
        check(has(userinfo, "userinfo_spoof"), "brand inside userinfo finding");

        eq(PhishingScanner.Risk.DANGEROUS, PhishingScanner.scan("javascript:alert(1)").risk,
                "javascript: is DANGEROUS");
        eq(PhishingScanner.Risk.DANGEROUS, PhishingScanner.scan("data:text/html,<script>").risk,
                "data: is DANGEROUS");
        check(has(PhishingScanner.scan("data:text/html,x"), "active_content"),
                "active content finding");

        PhishingScanner.Verdict squat = PhishingScanner.scan("https://telegramm.org");
        eq(PhishingScanner.Risk.DANGEROUS, squat.risk, "typo brand domain is DANGEROUS");
        check(has(squat, "brand_typosquat"), "typosquat finding");

        PhishingScanner.Verdict foreign = PhishingScanner.scan("https://gosuslugi.tk");
        eq(PhishingScanner.Risk.DANGEROUS, foreign.risk, "brand in foreign zone is DANGEROUS");
        check(has(foreign, "brand_foreign_domain"), "foreign brand zone finding");
        check(has(foreign, "risky_tld"), "risky TLD finding");

        PhishingScanner.Verdict uk = PhishingScanner.scan("https://www.bbc.co.uk/news");
        eq("bbc.co.uk", uk.registrableDomain, "co.uk registrable domain");
        PhishingScanner.Verdict comRu = PhishingScanner.scan("https://a.b.example.com.ru/x");
        eq("example.com.ru", comRu.registrableDomain, "com.ru registrable domain");

        check(has(PhishingScanner.scan("https://example.com:31337/x"), "odd_port"),
                "non-standard port finding");
        check(has(PhishingScanner.scan("https://a.b.c.d.example.com/x"), "many_subdomains"),
                "many subdomains finding");
        check(has(PhishingScanner.scan("https://example.com/verify-wallet"), "path_keyword"),
                "english path keyword finding");
        check(has(PhishingScanner.scan("https://example.com/\u0432\u043e\u0439\u0442\u0438"),
                "path_keyword"), "russian path keyword finding");

        PhishingScanner.Verdict encoded = PhishingScanner.scan(
                "https://example.com/%D0%B2%D0%BE%D0%B9%D1%82%D0%B8");
        check(has(encoded, "percent_encoding"), "percent encoding finding");
        check(has(encoded, "path_keyword"), "decoded path keyword finding");

        PhishingScanner.Verdict bidi = PhishingScanner.scan("https://exam\u202Eple.com/login");
        eq(PhishingScanner.Risk.DANGEROUS, bidi.risk, "bidi override is DANGEROUS");
        check(has(bidi, "bidi_override"), "bidi finding");

        PhishingScanner.Verdict doubleScheme = PhishingScanner.scan(
                "https://evil.com/http://telegram.org");
        check(has(doubleScheme, "double_scheme"), "double scheme finding");
        check(has(doubleScheme, "scheme_in_path"), "scheme in path finding");

        eq(PhishingScanner.Risk.SAFE, PhishingScanner.scan("https://telegra.ph/x").risk,
                "telegra.ph is not flagged as typosquat");
        eq(PhishingScanner.Risk.SAFE, PhishingScanner.scan("https://vk.com").risk,
                "vk.com is SAFE");
        eq(PhishingScanner.Risk.SAFE, PhishingScanner.scan("https://ok.ru").risk,
                "ok.ru is SAFE");
        eq(PhishingScanner.Risk.SAFE, PhishingScanner.scan("https://www.google.com/search?q=1").risk,
                "google search is SAFE");
        eq(PhishingScanner.Risk.SAFE, PhishingScanner.scan("https://t.me/durov").risk,
                "t.me link is SAFE");

        List<String> batchInput = Arrays.asList("https://telegram.org", "https://bit.ly/x",
                "http://192.168.1.1/login");
        List<PhishingScanner.Verdict> batch = PhishingScanner.scanBatch(batchInput);
        eq(3, batch.size(), "scanBatch size");
        eq(PhishingScanner.Risk.SAFE, batch.get(0).risk, "scanBatch order 0");
        eq(PhishingScanner.Risk.SUSPICIOUS, batch.get(1).risk, "scanBatch order 1");
        eq(PhishingScanner.Risk.DANGEROUS, batch.get(2).risk, "scanBatch order 2");
        eq(0, PhishingScanner.scanBatch(null).size(), "scanBatch null is empty");
        eq(0, PhishingScanner.scanBatch(new ArrayList<String>()).size(), "scanBatch empty is empty");
        List<String> withNull = new ArrayList<String>();
        withNull.add(null);
        withNull.add("https://telegram.org");
        epCheckNull(batchWithNull(withNull));

        String[] garbage = {"", " ", "http://", "https://", "::::", "http://?",
                "https://[::1]/login", "https://user:pass@", "%%%%", "http://127.0.0.1:99999/",
                "https://\u202E", "ftp://example.com/x", "//example.com", "example.com/login",
                "https://xn--zzzzzzzz.com", "https://\u043F\u0440\u0438\u043C\u0435\u0440.\u0440\u0444"};
        for (int i = 0; i < garbage.length; i++) {
            PhishingScanner.Verdict v = PhishingScanner.scan(garbage[i]);
            check(v != null, "garbage input " + i + " returns verdict");
            check(v.score >= 0 && v.score <= 100, "garbage score in range: " + garbage[i]);
            check(v.risk != null, "garbage risk not null: " + garbage[i]);
        }
        check(PhishingScanner.scan("ftp://example.com/x").score <= 100, "ftp scheme safe range");
    }

    private static void epCheckNull(List<PhishingScanner.Verdict> batch) {
        eq(2, batch.size(), "scanBatch with null keeps size");
        eq("", batch.get(0).host, "null entry -> invalid host");
        check(has(batch.get(0), "invalid"), "null entry -> invalid finding");
        eq(PhishingScanner.Risk.SAFE, batch.get(1).risk, "batch second entry scanned");
    }

    private static List<PhishingScanner.Verdict> batchWithNull(List<String> input) {
        return PhishingScanner.scanBatch(input);
    }

    // ------------------------------------------------------------------ files

    private static void fileTests() {
        System.out.println("[files]");

        FileThreatScanner.Verdict cleanPdf = FileThreatScanner.scan(
                new FileThreatScanner.FileMeta("doc.pdf", "application/pdf", 2048),
                ascii("%PDF-1.4\n1 0 obj\n<< /Type /Catalog >>\nendobj\n%%EOF"));
        eq(PhishingScanner.Risk.SAFE, cleanPdf.risk, "clean PDF is SAFE");
        eq(0, cleanPdf.score, "clean PDF score 0");
        eq("PDF", cleanPdf.detectedType, "clean PDF magic detected");
        check(!cleanPdf.archive, "clean PDF is not an archive");
        check(!cleanPdf.recommendQuarantine, "clean PDF not quarantined");

        FileThreatScanner.Verdict pdfJs = FileThreatScanner.scan(
                new FileThreatScanner.FileMeta("doc.pdf", "application/pdf", 4096),
                ascii("%PDF-1.7\n/OpenAction 5 0 R\n/JavaScript (app.alert(1))\n"));
        check(has(pdfJs, "pdf_javascript"), "PDF JavaScript finding");
        check(has(pdfJs, "pdf_openaction"), "PDF OpenAction finding");
        eq(PhishingScanner.Risk.DANGEROUS, pdfJs.risk, "active PDF is DANGEROUS");
        check(pdfJs.recommendQuarantine, "active PDF quarantined");

        FileThreatScanner.Verdict disguised = FileThreatScanner.scan(
                new FileThreatScanner.FileMeta("invoice.pdf", "application/pdf", 12000),
                new byte[]{'M', 'Z', 0, 0, 'P', 'E', 0, 0});
        eq(PhishingScanner.Risk.DANGEROUS, disguised.risk, "MZ disguised as PDF is DANGEROUS");
        check(has(disguised, "executable"), "disguised executable finding");
        check(has(disguised, "disguised_executable"), "disguised extension finding");
        check(has(disguised, "mime_mismatch"), "MZ/PDF mime mismatch");
        check(disguised.recommendQuarantine, "disguised executable quarantined");

        FileThreatScanner.Verdict exe = FileThreatScanner.scan(
                new FileThreatScanner.FileMeta("setup.exe", "application/octet-stream", 5000),
                new byte[]{'M', 'Z'});
        check(has(exe, "dangerous_extension"), ".exe dangerous extension");
        check(has(exe, "executable"), ".exe executable magic");
        eq(PhishingScanner.Risk.DANGEROUS, exe.risk, ".exe is DANGEROUS");

        byte[] zipHeader = {'P', 'K', 3, 4, 20, 0};
        FileThreatScanner.Verdict zip = FileThreatScanner.scan(
                new FileThreatScanner.FileMeta("photos.zip", "application/zip", 900000), zipHeader);
        check(zip.archive, "zip marked archive");
        check(zip.recommendQuarantine, "zip recommends quarantine");
        eq(PhishingScanner.Risk.SUSPICIOUS, zip.risk, "zip is SUSPICIOUS (not safe)");
        check(has(zip, "archive_unchecked"), "archive warning finding");
        eq("ZIP", zip.detectedType, "zip magic detected");

        FileThreatScanner.Verdict rarByName = FileThreatScanner.scan(
                new FileThreatScanner.FileMeta("backup.rar", "application/x-rar", 500), null);
        check(rarByName.archive, "rar detected by extension");
        check(rarByName.recommendQuarantine, "rar extension quarantined");

        FileThreatScanner.Verdict apk = FileThreatScanner.scan(
                new FileThreatScanner.FileMeta("app.apk",
                        "application/vnd.android.package-archive", 3000000), zipHeader);
        check(apk.archive, "apk marked archive");
        check(has(apk, "apk_package"), "apk package finding");
        eq("APK", apk.detectedType, "apk detected");
        check(apk.recommendQuarantine, "apk quarantined");

        FileThreatScanner.Verdict doubleExt = FileThreatScanner.scan(
                new FileThreatScanner.FileMeta("invoice.pdf.exe", "application/pdf", 1000), null);
        check(has(doubleExt, "double_extension"), "double extension finding");
        eq(PhishingScanner.Risk.DANGEROUS, doubleExt.risk, "double extension .exe dangerous");
        check(doubleExt.recommendQuarantine, "double extension quarantined");

        FileThreatScanner.Verdict rtl = FileThreatScanner.scan(
                new FileThreatScanner.FileMeta("photo\u202Egnp.exe", "image/jpeg", 100), null);
        check(has(rtl, "rtl_override"), "RTL override finding");
        eq(PhishingScanner.Risk.DANGEROUS, rtl.risk, "RTL spoof is DANGEROUS");

        FileThreatScanner.Verdict mismatch = FileThreatScanner.scan(
                new FileThreatScanner.FileMeta("photo.png", "image/png", 100),
                new byte[]{'M', 'Z', 0, 0});
        check(has(mismatch, "mime_mismatch"), "declared image vs MZ mismatch");
        eq(PhishingScanner.Risk.DANGEROUS, mismatch.risk, "mime mismatch executable dangerous");

        FileThreatScanner.Verdict html = FileThreatScanner.scan(
                new FileThreatScanner.FileMeta("page.html", "text/html", 800),
                ascii("<html><body><script>alert(1)</script></body></html>"));
        check(has(html, "html_script"), "HTML script finding");
        eq("HTML", html.detectedType, "HTML magic detected");
        check(html.risk != PhishingScanner.Risk.SAFE, "HTML with script is not SAFE");

        FileThreatScanner.Verdict macro = FileThreatScanner.scan(
                new FileThreatScanner.FileMeta("report.docm",
                        "application/vnd.ms-word.document.macroEnabled.12", 50000),
                new byte[]{(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0, (byte) 0xA1,
                        (byte) 0xB1, 0x1A, (byte) 0xE1});
        check(has(macro, "macro_format"), "macro extension finding");
        check(has(macro, "macro_document"), "OLE macro document finding");
        eq(PhishingScanner.Risk.DANGEROUS, macro.risk, "macro document is DANGEROUS");

        FileThreatScanner.Verdict huge = FileThreatScanner.scan(
                new FileThreatScanner.FileMeta("backup.zip", "application/zip",
                        3L * 1024 * 1024 * 1024), zipHeader);
        check(has(huge, "huge_file"), "huge file finding");
        check(huge.archive, "huge zip archive");

        FileThreatScanner.Verdict noExt = FileThreatScanner.scan(
                new FileThreatScanner.FileMeta("README", "application/octet-stream", 10), null);
        check(has(noExt, "no_extension"), "no extension finding");

        FileThreatScanner.Verdict png = FileThreatScanner.scan(
                new FileThreatScanner.FileMeta("photo.png", "image/png", 2048),
                new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A});
        eq(PhishingScanner.Risk.SAFE, png.risk, "clean PNG is SAFE");
        eq("PNG", png.detectedType, "PNG magic detected");

        FileThreatScanner.Verdict elf = FileThreatScanner.scan(
                new FileThreatScanner.FileMeta("tool", "application/octet-stream", 4096),
                new byte[]{0x7F, 'E', 'L', 'F'});
        check(has(elf, "executable"), "ELF executable finding");
        check(elf.risk != PhishingScanner.Risk.SAFE, "ELF is not SAFE");

        FileThreatScanner.Verdict dex = FileThreatScanner.scan(
                new FileThreatScanner.FileMeta("classes.dex", "application/octet-stream", 4096),
                ascii("dex\n035\0"));
        check(has(dex, "executable"), "DEX executable finding");

        FileThreatScanner.Verdict nullMeta = FileThreatScanner.scan(null, null);
        check(has(nullMeta, "invalid"), "null file meta invalid");
        eq(PhishingScanner.Risk.SAFE, nullMeta.risk, "null file meta SAFE");

        FileThreatScanner.Verdict emptyName = FileThreatScanner.scan(
                new FileThreatScanner.FileMeta("", "", 0), null);
        check(has(emptyName, "invalid"), "empty file meta invalid");

        FileThreatScanner.FileMeta withHash = FileThreatScanner.FileMeta.of(
                "doc.pdf", "application/pdf", 10, ascii("%PDF-1.4"));
        eq(64, withHash.sha256.length(), "FileMeta.of computes sha256");
        check(withHash.sha256.matches("[0-9a-f]{64}"), "sha256 is lowercase hex");

        String[] names = {"", ".", "..", "a.", "a..exe", "....", "a.pd\u0444", "x.js.txt",
                "\u202E.txt", "CON.exe", "archive.tar.gz", "photo.JPG", "a.b.c.d.e.f.exe"};
        for (int i = 0; i < names.length; i++) {
            FileThreatScanner.Verdict v = FileThreatScanner.scan(
                    new FileThreatScanner.FileMeta(names[i], "application/octet-stream", 100),
                    new byte[]{1, 2, 3, 4});
            check(v != null && v.risk != null, "garbage file name " + i + " returns verdict");
            check(v.score >= 0 && v.score <= 100, "garbage file score in range: " + names[i]);
        }
    }

    // ------------------------------------------------------------------ TOTP

    private static void totpTests() {
        System.out.println("[totp]");

        eq("94287082", TotpEngine.generate(RFC_SECRET_SHA1, 59000L, 8, 30, "SHA1"),
                "RFC 6238 SHA1 t=59 8 digits");
        eq("287082", TotpEngine.generate(RFC_SECRET_SHA1, 59000L, 6, 30, "SHA1"),
                "RFC 6238 SHA1 t=59 6 digits");
        eq("07081804", TotpEngine.generate(RFC_SECRET_SHA1, 1111111109000L, 8, 30, "SHA1"),
                "RFC 6238 SHA1 t=1111111109");
        eq("14050471", TotpEngine.generate(RFC_SECRET_SHA1, 1111111111000L, 8, 30, "SHA1"),
                "RFC 6238 SHA1 t=1111111111");
        eq("89005924", TotpEngine.generate(RFC_SECRET_SHA1, 1234567890000L, 8, 30, "SHA1"),
                "RFC 6238 SHA1 t=1234567890");
        eq("69279037", TotpEngine.generate(RFC_SECRET_SHA1, 2000000000000L, 8, 30, "SHA1"),
                "RFC 6238 SHA1 t=2000000000");
        eq("65353130", TotpEngine.generate(RFC_SECRET_SHA1, 20000000000000L, 8, 30, "SHA1"),
                "RFC 6238 SHA1 t=20000000000");

        String sha256Secret = base32(ascii("12345678901234567890123456789012"));
        String sha512Secret = base32(ascii(
                "1234567890123456789012345678901234567890123456789012345678901234"));
        eq("46119246", TotpEngine.generate(sha256Secret, 59000L, 8, 30, "SHA256"),
                "RFC 6238 SHA256 t=59");
        eq("90693936", TotpEngine.generate(sha512Secret, 59000L, 8, 30, "SHA512"),
                "RFC 6238 SHA512 t=59");
        eq("46119246", TotpEngine.generate(sha256Secret, 59000L, 8, 30, "sha-256"),
                "algorithm name is case/dash tolerant");

        check(TotpEngine.verify(RFC_SECRET_SHA1, "94287082", 59000L, 0, 8, 30, "SHA1"),
                "verify exact code");
        check(TotpEngine.verify(RFC_SECRET_SHA1, "9428 7082", 59000L, 0, 8, 30, "SHA1"),
                "verify tolerates spaces");
        check(!TotpEngine.verify(RFC_SECRET_SHA1, "94287083", 59000L, 0, 8, 30, "SHA1"),
                "verify rejects wrong code");
        check(!TotpEngine.verify(RFC_SECRET_SHA1, "94287082", 89000L, 0, 8, 30, "SHA1"),
                "verify rejects outside window");
        check(TotpEngine.verify(RFC_SECRET_SHA1, "94287082", 89000L, 1, 8, 30, "SHA1"),
                "verify accepts inside +1 window");
        check(!TotpEngine.verify(RFC_SECRET_SHA1, null, 59000L, 1, 8, 30, "SHA1"),
                "verify null code false");
        check(!TotpEngine.verify(RFC_SECRET_SHA1, "123", 59000L, 1, 8, 30, "SHA1"),
                "verify wrong length false");
        check(!TotpEngine.verify(RFC_SECRET_SHA1, "abcdefgh", 59000L, 1, 8, 30, "SHA1"),
                "verify non-numeric false");

        eq(1L, TotpEngine.counterFor(59000L, 30), "counter for t=59");
        eq(0L, TotpEngine.counterFor(0L, 30), "counter for t=0");
        eq(2L, TotpEngine.counterFor(60000L, 30), "counter for t=60");

        eq(30, TotpEngine.secondsRemaining(0L, 30), "seconds remaining at boundary");
        eq(30, TotpEngine.secondsRemaining(30000L, 30), "seconds remaining at second boundary");
        eq(1, TotpEngine.secondsRemaining(59000L, 30), "one second remaining");
        eq(29, TotpEngine.secondsRemaining(31000L, 30), "29 seconds remaining");
        checkThrows("period 0 rejected", new Block() {
            @Override
            public void run() {
                TotpEngine.secondsRemaining(0L, 0);
            }
        });

        TotpEngine.OtpAuth auth = TotpEngine.parseUri(
                "otpauth://totp/Example:alice@example.com?secret=" + RFC_SECRET_SHA1
                        + "&issuer=Example&algorithm=SHA256&digits=8&period=45");
        eq("Example:alice@example.com", auth.label, "otpauth label parsed");
        eq("Example", auth.issuer, "otpauth issuer parsed");
        eq(RFC_SECRET_SHA1, auth.secret, "otpauth secret parsed");
        eq("SHA256", auth.algorithm, "otpauth algorithm parsed");
        eq(8, auth.digits, "otpauth digits parsed");
        eq(45, auth.period, "otpauth period parsed");

        String built = TotpEngine.buildUri(auth);
        check(built.startsWith("otpauth://totp/"), "buildUri scheme");
        check(built.contains("secret=" + RFC_SECRET_SHA1), "buildUri secret");
        TotpEngine.OtpAuth roundTrip = TotpEngine.parseUri(built);
        eq(auth.label, roundTrip.label, "otpauth round-trip label");
        eq(auth.issuer, roundTrip.issuer, "otpauth round-trip issuer");
        eq(auth.secret, roundTrip.secret, "otpauth round-trip secret");
        eq(auth.algorithm, roundTrip.algorithm, "otpauth round-trip algorithm");
        eq(auth.digits, roundTrip.digits, "otpauth round-trip digits");
        eq(auth.period, roundTrip.period, "otpauth round-trip period");

        TotpEngine.OtpAuth inferred = TotpEngine.parseUri(
                "otpauth://totp/Telegram:alice?secret=" + RFC_SECRET_SHA1);
        eq("Telegram", inferred.issuer, "issuer inferred from label");
        eq(6, inferred.digits, "default digits 6");
        eq(30, inferred.period, "default period 30");
        eq("SHA1", inferred.algorithm, "default algorithm SHA1");

        String lowerSecret = TotpEngine.generate(
                "gezd gnbv gy3t qojq gezd gnbv gy3t qojq====", 59000L, 8, 30, "SHA1");
        eq("94287082", lowerSecret, "base32 lower case / spaces / padding");

        String[] badUris = {"", "http://example.com", "otpauth://hotp/A?secret=X",
                "otpauth://totp/A", "otpauth://totp/A?secret=", "otpauth://totp?secret=X"};
        for (int i = 0; i < badUris.length; i++) {
            final String badUri = badUris[i];
            checkThrows("bad otpauth URI rejected: " + badUri, new Block() {
                @Override
                public void run() {
                    TotpEngine.parseUri(badUri);
                }
            });
        }
        checkThrows("bad base32 rejected", new Block() {
            @Override
            public void run() {
                TotpEngine.generate("!!!!", 0L, 6, 30, "SHA1");
            }
        });
        checkThrows("bad digits rejected", new Block() {
            @Override
            public void run() {
                TotpEngine.generate(RFC_SECRET_SHA1, 0L, 5, 30, "SHA1");
            }
        });
        checkThrows("bad algorithm rejected", new Block() {
            @Override
            public void run() {
                TotpEngine.generate(RFC_SECRET_SHA1, 0L, 6, 30, "MD5");
            }
        });
        checkThrows("null secret rejected", new Block() {
            @Override
            public void run() {
                TotpEngine.base32Decode(null);
            }
        });
        checkThrows("single base32 char rejected as too short", new Block() {
            @Override
            public void run() {
                TotpEngine.base32Decode("A");
            }
        });
    }

    // ------------------------------------------------------------------ vault

    private static void vaultTests() throws Exception {
        System.out.println("[vault]");
        char[] password = "s3cret-\u043f\u0430\u0440\u043e\u043b\u044c".toCharArray();
        byte[] plaintext = ascii("astraGram vault payload \u2713");
        byte[] container = SecureVault.encrypt(plaintext, password);
        check(SecureVault.isContainer(container), "encrypted container recognized");
        eq("AGV1", utf8(Arrays.copyOfRange(container, 0, 4)), "container magic AGV1");
        eq(4 + 16 + 12 + plaintext.length + 16, container.length,
                "container layout length");
        check(Arrays.equals(plaintext, SecureVault.decrypt(container, password)),
                "vault byte round-trip");

        byte[] second = SecureVault.encrypt(plaintext, password);
        check(!Arrays.equals(container, second), "salt/iv make containers unique");
        eq(16, SecureVault.newSalt().length, "newSalt is 16 bytes");
        eq(12, SecureVault.randomBytes(12).length, "randomBytes length");
        eq(0, SecureVault.randomBytes(0).length, "randomBytes(0) empty");
        check(!Arrays.equals(SecureVault.randomBytes(32), SecureVault.randomBytes(32)),
                "randomBytes differ");
        checkThrows("negative random size rejected", new Block() {
            @Override
            public void run() {
                SecureVault.randomBytes(-1);
            }
        });

        String text = "Привет, это секретное сообщение";
        String encoded = SecureVault.encryptString(text, password);
        check(encoded != null && encoded.length() > 20, "encryptString returns base64");
        eq(text, SecureVault.decryptString(encoded, password), "vault string round-trip");

        byte[] empty = SecureVault.encrypt(new byte[0], password);
        eq(0, SecureVault.decrypt(empty, password).length, "empty plaintext round-trip");

        boolean wrongFailed = false;
        try {
            SecureVault.decrypt(container, "wrong".toCharArray());
        } catch (GeneralSecurityException expected) {
            wrongFailed = true;
        } catch (RuntimeException expected) {
            wrongFailed = true;
        }
        check(wrongFailed, "wrong password raises an exception");

        byte[] tampered = container.clone();
        tampered[tampered.length - 1] ^= 0x01;
        boolean tamperFailed = false;
        try {
            SecureVault.decrypt(tampered, password);
        } catch (GeneralSecurityException expected) {
            tamperFailed = true;
        } catch (RuntimeException expected) {
            tamperFailed = true;
        }
        check(tamperFailed, "tampered container rejected");

        checkThrows("truncated container rejected", new Block() {
            @Override
            public void run() throws Exception {
                SecureVault.decrypt(new byte[]{'A', 'G', 'V', '1'}, "x".toCharArray());
            }
        });
        checkThrows("unknown container rejected", new Block() {
            @Override
            public void run() throws Exception {
                SecureVault.decrypt(new byte[64], "x".toCharArray());
            }
        });
        checkThrows("null plaintext rejected", new Block() {
            @Override
            public void run() throws Exception {
                SecureVault.encrypt(null, "x".toCharArray());
            }
        });
        checkThrows("empty password rejected", new Block() {
            @Override
            public void run() throws Exception {
                SecureVault.encrypt(new byte[1], new char[0]);
            }
        });
        checkThrows("bad base64 string rejected", new Block() {
            @Override
            public void run() throws Exception {
                SecureVault.decryptString("!!!not-base64!!!", "x".toCharArray());
            }
        });

        byte[] wipeTarget = {1, 2, 3, 4};
        SecureVault.wipe(wipeTarget);
        check(Arrays.equals(new byte[4], wipeTarget), "wipe zeroes data");
        SecureVault.wipe((byte[]) null);
        check(true, "wipe(null) is a no-op");

        check(!SecureVault.isContainer(null), "null is not a container");
        check(!SecureVault.isContainer(ascii("AGV")), "short data is not a container");
        check(!SecureVault.isContainer(ascii("AGV2xxxxxxxxxxxxxxxxxxxx")), "wrong magic rejected");
    }

    // ------------------------------------------------------------------ passwords

    private static void passwordTests() {
        System.out.println("[passwords]");
        PasswordGenerator.Options defaults = new PasswordGenerator.Options();
        eq(20, defaults.length, "default password length");
        check(defaults.upper && defaults.lower && defaults.digits && defaults.symbols,
                "all classes enabled by default");
        check(defaults.avoidAmbiguous, "ambiguous filter enabled by default");

        String generated = PasswordGenerator.generate(defaults);
        eq(20, generated.length(), "generated length");
        check(containsAny(generated, "abcdefghijklmnopqrstuvwxyz"), "has lowercase");
        check(containsAny(generated, "ABCDEFGHIJKLMNOPQRSTUVWXYZ"), "has uppercase");
        check(containsAny(generated, "0123456789"), "has digit");
        check(containsAny(generated, SYMBOLS), "has symbol");
        check(!containsAny(generated, "0O1lI|"), "ambiguous chars excluded");

        boolean allClasses = true;
        boolean ambiguousFree = true;
        for (int i = 0; i < 200; i++) {
            String pw = PasswordGenerator.generate(defaults);
            if (!containsAny(pw, "abcdefghijklmnopqrstuvwxyz")
                    || !containsAny(pw, "ABCDEFGHIJKLMNOPQRSTUVWXYZ")
                    || !containsAny(pw, "0123456789")
                    || !containsAny(pw, SYMBOLS)) {
                allClasses = false;
                break;
            }
            if (containsAny(pw, "0O1lI|`'\"{}[]()/\\")) {
                ambiguousFree = false;
                break;
            }
        }
        check(allClasses, "class guarantee holds over 200 generations");
        check(ambiguousFree, "ambiguous filter holds over 200 generations");

        PasswordGenerator.Options lowerOnly = new PasswordGenerator.Options(16, false, true,
                false, false, true);
        String lower = PasswordGenerator.generate(lowerOnly);
        eq(16, lower.length(), "lower-only length");
        check(lower.matches("[a-z]+"), "lower-only alphabet");

        PasswordGenerator.Options digitsOnly = new PasswordGenerator.Options(10, false, false,
                true, false, true);
        check(PasswordGenerator.generate(digitsOnly).matches("[0-9]+"), "digits-only alphabet");

        PasswordGenerator.Options allFour = new PasswordGenerator.Options(4, true, true, true,
                true, false);
        String four = PasswordGenerator.generate(allFour);
        eq(4, four.length(), "length 4 works");
        check(containsAny(four, "abcdefghijklmnopqrstuvwxyz")
                && containsAny(four, "ABCDEFGHIJKLMNOPQRSTUVWXYZ")
                && containsAny(four, "0123456789")
                && containsAny(four, FULL_SYMBOLS),
                "length 4 still covers every class");

        checkThrows("too short password rejected", new Block() {
            @Override
            public void run() {
                PasswordGenerator.generate(new PasswordGenerator.Options(3, true, true, true,
                        true, true));
            }
        });
        checkThrows("no enabled class rejected", new Block() {
            @Override
            public void run() {
                PasswordGenerator.generate(new PasswordGenerator.Options(20, false, false, false,
                        false, true));
            }
        });
        checkThrows("length below class count rejected", new Block() {
            @Override
            public void run() {
                PasswordGenerator.generate(new PasswordGenerator.Options(2, true, true, true,
                        true, true));
            }
        });

        double entropy20 = PasswordGenerator.entropyBits(defaults);
        double entropy10 = PasswordGenerator.entropyBits(
                new PasswordGenerator.Options(10, true, true, true, true, true));
        check(entropy20 > 100, "20-char default entropy > 100 bits");
        check(entropy20 > entropy10, "entropy grows with length");
        near(10 * (Math.log(75) / Math.log(2)), entropy10, 0.01, "entropy formula for default pool");
        eq(0.0, PasswordGenerator.entropyBits(new PasswordGenerator.Options(20, false, false,
                false, false, true)), "no classes -> zero entropy");

        check(PasswordGenerator.WORDLIST_SIZE >= 200, "wordlist has at least 200 words");
        String pass = PasswordGenerator.passphrase(6, "-", false, false);
        eq(6, pass.split("-", -1).length, "passphrase word count");
        check(pass.matches("[a-z]+(-[a-z]+){5}"), "passphrase format");
        String spaced = PasswordGenerator.passphrase(5, " ", false, false);
        eq(5, spaced.split(" ", -1).length, "passphrase custom separator");
        String caps = PasswordGenerator.passphrase(4, "_", true, false);
        String[] capWords = caps.split("_", -1);
        boolean capsOk = true;
        for (int i = 0; i < capWords.length; i++) {
            if (capWords[i].isEmpty() || !Character.isUpperCase(capWords[i].charAt(0))) {
                capsOk = false;
            }
        }
        check(capsOk, "passphrase capitalization");
        String digitPass = PasswordGenerator.passphrase(4, "-", false, true);
        check(containsAny(digitPass, "0123456789"), "passphrase optional digit");
        check(!pass.equals(PasswordGenerator.passphrase(6, "-", false, false)),
                "passphrases are random");
        check(PasswordGenerator.passphraseEntropyBits(6) > 48,
                "6-word passphrase entropy > 48 bits");
        eq(0.0, PasswordGenerator.passphraseEntropyBits(0), "zero-word passphrase entropy");
        checkThrows("zero words rejected", new Block() {
            @Override
            public void run() {
                PasswordGenerator.passphrase(0, "-", false, false);
            }
        });

        eq(0, PasswordGenerator.strength("").score, "empty password score 0");
        eq(0, PasswordGenerator.strength(null).score, "null password score 0");
        eq(0, PasswordGenerator.strength("qwerty").score, "qwerty score 0");
        eq(0, PasswordGenerator.strength("password").score, "password score 0");
        eq(0, PasswordGenerator.strength("123456").score, "123456 score 0");
        check(PasswordGenerator.strength("aaaaaaaa").score <= 1, "repeated chars weak");
        PasswordGenerator.Strength strong = PasswordGenerator.strength(generated);
        check(strong.score >= 3, "generated password is strong");
        check(strong.bits > 80, "generated password has > 80 bits");
        check(strong.crackTimeSeconds > 1.0e6, "generated password crack time is large");
        check(strong.label.length() > 0, "strength label present");
        check(PasswordGenerator.strength("abc").bits < 28, "three letters very weak");
        check(PasswordGenerator.strength("Abcdef12!@").score
                < PasswordGenerator.strength(generated).score,
                "short password weaker than generated");
        check(PasswordGenerator.crackTimeSeconds(40) > PasswordGenerator.crackTimeSeconds(20),
                "crack time grows with entropy");
    }
}
