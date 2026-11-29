# astraGram core — спецификация модулей

Общие правила для всех пакетов `com.astragram.core.*`:

* **Java 8** (компилируется `javac --release 8`). Запрещены `var`, `record`, `List.of`, `Map.of`,
  `String.isBlank/repeat`, switch-expressions, text blocks.
* **Никаких** импортов `android.*`, `androidx.*`, `org.telegram.*`, сторонних библиотек.
  Разрешены JDK: `java.util`, `java.security`, `javax.crypto`, `java.util.regex`, `java.text`,
  `java.util.zip`, `java.net` (только модели, не сеть).
* Только UTF-8, русский + английский в эвристиках.
* Никакой сети, файлов, времени «изнутри»: время передаётся параметром `long nowMillis`.
  Детерминизм: `SecureRandom` допустим только там, где это по смыслу (пароли, соль).
* Публичные классы — `final` где возможно. Возвращаемые коллекции — неизменяемые или копии.
* Все текстовые сообщения пользователю — по-русски; коды (`code`) — латиницей.
* Общие утилиты: `com.astragram.core.util.Strings`, `com.astragram.core.util.JsonLite`.

Тесты: `tests/astra/src/com/astragram/tests/<pack>/PackTests.java`, `public static void main`.
Свой мини-assert (`check(condition, msg)`), счётчик PASS/FAIL, `System.exit(failed == 0 ? 0 : 1)`.
Покрыть: пустые входы, границы, типичные кейсы, отсутствие исключений на мусоре.
Компиляция (после установки JDK):

```
JDK=/Users/kirill/Downloads/astragram_code/tools/jdk/jdk-17*/Contents/Home/bin
$JDK/javac --release 8 -encoding UTF-8 -d build/tests \
  $(find TMessagesProj/src/main/java/com/astragram/core -name '*.java') \
  $(find tests/astra/src -name '*.java')
$JDK/java -cp build/tests com.astragram.tests.text.PackTests
```

---

## Пакет `text`

### `Transliterator`
```java
public final class Transliterator {
  public enum Layout { RU, EN, UNKNOWN }
  public static final class SmartResult {
    public final String text; public final boolean changed; public final float confidence;
  }
  public static String ruToLatin(String s);
  public static String latinToRu(String s);
  public static String fixLayout(String s);              // qwerty <-> йцукен посимвольно
  public static Layout detectLayout(String s);
  public static boolean looksLikeWrongLayout(String s);
  public static SmartResult fixLayoutSmart(String s);    // меняет только если уверен
}
```
ЙЦУКЕН-карта: `q й w ц e у r к t е y н u г i ш o щ p з [ х ] ъ ; ж ' э a ф s ы d в f а g п h р j о k л l д z я x ч c с v м b и n т m ь , б . ю`.
`fixLayoutSmart`: если в тексте ≥60% кириллицы, но слова не похожи на русские (нет гласных/частотных
слов), и обратное преобразование даёт осмысленные слова — менять. И наоборот.

### `LanguageDetector`
```java
public enum Lang { RU, EN, UK, UNKNOWN }
static Lang detect(String text);
static float confidence(String text, Lang lang);
```
Скрипт + стоп-слова + характерные буквы (`і, ї, є, ґ` → UK).

### `ToneAnalyzer`
```java
public enum Tone { NEUTRAL, FRIENDLY, FORMAL, AGGRESSIVE, PASSIVE_AGGRESSIVE, THREATENING, FLIRTY, SAD }
public static final class Result {
  public final Tone tone; public final double aggression; public final double toxicity;
  public final double confidence; public final List<String> reasons; public final List<String> suggestions;
}
static Result analyze(String text);
static Result analyze(String text, List<String> context); // учитывать предыдущие сообщения
```
Признаки: CAPS, `!!!`, оскорбления/угрозы (лексicon RU/EN), сарказм-маркеры, пассивная агрессия
(«как хочешь», «ну-ну»), вежливость, эмодзи. `suggestions` — 1–3 практичных совета.

### `SlangDictionary`
```java
public SlangDictionary(Map<String, String> terms);
public static SlangDictionary builtin();
public String explain(String term);            // null если нет
public String expand(String text);             // заменяет только целые токены
public List<Match> find(String text);          // Match{term, explanation, start, end}
```

### `IdiomTranslator`
```java
public static IdiomTranslator builtin();
public String translate(String phrase, String targetLang); // ru<->en
public List<Match> find(String text);
public static final class Match { phrase, translation, meaning, start, end }
```
≥50 русских и ≥30 английских идиом.

### `TextSummarizer`
```java
public static final class Options { int maxSentences=5; double maxRatio=0.35;
  boolean keepQuotes=true; String language="auto"; int minSentenceChars=12; }
public static final class Result { String summary; List<String> keySentences;
  List<String> keywords; double compressionRatio; boolean extractive; }
static Result summarize(String text, Options options);
static Result summarizeMessages(List<String> messages, Options options);
```
TextRank/TF-IDF: частота слов с IDF-подобным весом, позиция, длина, штраф за повторы,
MMR для разнообразия. Если ≤2 предложений — вернуть исходник. Учитывать реплики диалога
(не суммировать «ок», «+», стикеры).

### `HashedEmbedder`
```java
public HashedEmbedder(int dimensions);       // 64..1024
public float[] embed(String text);           // L2-нормализованный
public static double cosine(float[] a, float[] b);
```
Токены + биграммы, signed hashing, лёгкий стемминг RU/EN, стоп-слова.

### `SemanticSearchIndex`
```java
public SemanticSearchIndex(int dimensions);
public void add(String id, String text, long timestamp, long chatId, long messageId);
public List<Hit> search(String query, int limit);
public List<Hit> search(String query, int limit, long since, long until, long chatId);
public int size(); public void clear(); public void removeByChat(long chatId);
public String serialize(); public static SemanticSearchIndex deserialize(String json);
public static final class Hit { String id; String text; long timestamp, chatId, messageId; double score; }
```
Брутфорс-косинус, порог 0.05, сортировка по score, затем по свежести; лимит 50 000 документов.

### `SmartReplyEngine`
```java
public static final class Suggestion { String text; double score; String source; }
static List<Suggestion> suggest(String incoming, List<String> history, int limit);
```
Retrieval: ответы из истории, похожие на входящее; фильтр длины/дублей; fallback-шаблоны по
языку и тону (согласие/уточнение/перенос).

### `TextNormalizer`
```java
static String forSpeech(String text, String lang); // числа, даты, валюты, аббревиатуры, URL
static String stripEmoji(String text);
static String numberToWordsRu(long n);
static String numberToWordsEn(long n);
```

---

## Пакет `ai`

### Перевод
```java
public interface TranslationEngine {
  String id(); String name(); boolean isAvailable();
  boolean supports(String from, String to);
  TranslationResult translate(String text, String from, String to);
}
public final class TranslationResult {
  public final String text; public final String engineId; public final float confidence;
  public final boolean partial; public final List<String> notes;
}
public final class DictionaryTranslator implements TranslationEngine { ... }
public final class TranslationRouter {
  public TranslationRouter();
  public void addEngine(TranslationEngine engine);
  public TranslationResult translate(String text, String from, String to); // "auto" поддержать
  public String detectLanguage(String text);
  public List<TranslationEngine> engines();
}
```
Словарь: ≥600 слов и ≥200 фраз RU↔EN, жадный longest-match, сохранение регистра, пунктуации,
`partial=true` если не переведено >30% слов.

### Модели
```java
public enum ModelKind { TRANSLATION, ASR, DIARIZATION, EMBEDDING, TTS, OCR, LANGUAGE_ID }
public final class ModelDescriptor {
  public final String id, name, url, sha256, license, fileName;
  public final ModelKind kind; public final long sizeBytes; public final int minRamMb;
  public final String quantization; public final int priority;
}
public final class AstraModelCatalog {
  static List<ModelDescriptor> builtin();
  static ModelDescriptor findById(String id);
  static List<ModelDescriptor> byKind(ModelKind kind);
  static ModelDescriptor recommended(ModelKind kind, long deviceRamMb);
  static long totalSize(List<String> ids);
}
public final class ModelManifest {
  static List<ModelDescriptor> parse(String json);
  static String toJson(List<ModelDescriptor> models);
  static List<String> validate(ModelDescriptor d);
}
```
Каталог ≥10 записей с реалистичными размерами и лицензиями (MIT/Apache/CC-BY), URL —
`https://models.astragram.app/...`, SHA-256 — 64 hex. Никаких выдуманных «супер-маленьких» моделей.

### Речь
```java
public final class VoiceActivity { static boolean isSpeech(float[] frame, int sampleRate); }
public final class SpeechSegmenter {
  public static final class Segment {
    public final long startMs, endMs; public final int speaker; public final float confidence, energy;
  }
  static List<Segment> segment(float[] pcmMono, int sampleRate, int maxSpeakers);
}
```
FFT (radix-2), окно Ханна, фрейм 25 мс / шаг 10 мс, энергия dB, ZCR, spectral flux/centroid;
адаптивный VAD; склейка сегментов; MFCC-подобные признаки на сегмент; k-means (k=1..maxSpeakers,
детерминированная инициализация) → speaker id; сглаживание. Тест: синтетика (тишина + тон 440 +
тон 880) должна дать ≥2 сегмента и ≥1 смену говорящего.

```java
public final class SubtitleBuilder {
  static String toSrt(List<SpeechSegmenter.Segment> segments, List<String> speakerNames);
  static String toVtt(...);
}
public final class TranscriptionPostProcessor {
  static String cleanup(String raw, String lang);
  static String joinBySpeaker(List<SpeechSegmenter.Segment> segments, List<String> speakerNames);
}
public final class TtsCatalog {
  public static final class Voice { String id, name, lang; boolean cloningSupported; boolean local; }
  static List<Voice> builtin();
}
```

---

## Пакет `security`

### `PhishingScanner`
```java
public enum Risk { SAFE, SUSPICIOUS, DANGEROUS }
public static final class Finding { String code; String message; int weight; }
public static final class Verdict {
  Risk risk; int score; List<Finding> findings; String url, host, registrableDomain; boolean punycode;
}
static Verdict scan(String url);
static List<Verdict> scanBatch(List<String> urls);
```
Эвристики: IDN/punycode + декодер, смешанные алфавиты, гомоглифы, IP-литерал, userinfo/@,
нестандартный порт, много поддоменов, длинный хост, дефисы, короткие ссылки, рискованные TLD,
бренд + Levenshtein ≤2, path-ключи (login/verify/bonus/seed/подтвердить/войти/приз/бонус/кошелёк),
`http://`, data:/javascript:, bidi-символы, %-кодирование, двойная схема.
Порог: SAFE <35, SUSPICIOUS 35–69, DANGEROUS ≥70. Пустой/невалидный URL — SAFE + finding `invalid`.

### `FileThreatScanner`
```java
public static final class FileMeta { String name, mime, sha256; long size; }
public static final class Verdict { Risk risk; int score; List<Finding> findings;
  boolean recommendQuarantine; boolean archive; }
static Verdict scan(FileMeta meta, byte[] header);
```
Magic: MZ, ELF, DEX, ZIP/APK, RAR, PDF, OLE, PNG/JPEG; расширения; двойное расширение;
макросы; RTL override; несоответствие MIME; архив; PDF `/JavaScript` `/OpenAction`;
HTML `<script`; слишком большой размер; нет расширения. Архив — нельзя проверить содержимое:
`archive=true` и предупреждение, а не «safe».

### `PasswordGenerator`
```java
public static final class Options { int length=20; boolean upper=true, lower=true, digits=true,
  symbols=true, avoidAmbiguous=true; }
static String generate(Options o);
static String passphrase(int words, String separator, boolean capitalize, boolean addDigits);
static double entropyBits(Options o);
static double passphraseEntropyBits(int words);
static Strength strength(String password); // score 0..4, label, bits, crackTimeSeconds
```

### `TotpEngine`
```java
static String generate(String base32Secret, long timeMillis, int digits, int period, String algorithm);
static boolean verify(String secret, String code, long timeMillis, int window, int digits, int period, String algorithm);
static final class OtpAuth { String label, issuer, secret, algorithm; int digits, period; }
static OtpAuth parseUri(String uri);
static String buildUri(OtpAuth auth);
static int secondsRemaining(long timeMillis, int period);
```
RFC 4226/6238, Base32 (без padding, регистр), SHA1/256/512, 6/8 цифр.

### `SecureVault`
```java
static byte[] encrypt(byte[] plaintext, char[] password);
static byte[] decrypt(byte[] container, char[] password);
static String encryptString(String plaintext, char[] password);
static String decryptString(String container, char[] password);
static byte[] newSalt();
static byte[] randomBytes(int n);
static void wipe(byte[] data);
static boolean isContainer(byte[] data);
```
PBKDF2WithHmacSHA256 120000, 16B salt, 12B IV, AES-256-GCM; формат `AGV1` + salt + iv + ct
(длины фиксированы); неверный пароль → `GeneralSecurityException`/`IllegalArgumentException`.

---

## Пакет `tasks`

### `DateExtractor`
```java
public static final class Extracted { String text; int start, end; long millis;
  boolean hasTime; float confidence; String kind; }
static List<Extracted> extract(String text, long nowMillis, TimeZone tz);
```
Форматы: `05.12.2026`, `5/12`, `2026-12-05`, `5 декабря`, `5 дек`, `сегодня/завтра/послезавтра`,
`через 2 дня/3 часа/неделю`, `в понедельник`, `в 18:30`, `к 9:00`, `до пятницы`, `конец месяца`.
Несколько дат — несколько результатов, без дублей.

### `AmountExtractor`
```java
public static final class Money { double value; String currency; int start, end; String raw; }
static List<Money> extract(String text);
static Money parse(String token);
```
`1 234,56 ₽`, `$12.5`, `12,5€`, `2к`, `1.5k`, `3 тыс`, `2 млн`, `руб`, `р.`, `USD/EUR/RUB`.

### `AddressExtractor`
```java
public static final class Address { String text; int start, end; float confidence; }
static List<Address> extract(String text);
```

### `TaskExtractor`
```java
public static final class Candidate {
  String title, sourceText; long dueMillis; boolean hasTime; int priority; // 0..2
  Double amount; String currency, address; float confidence;
}
static List<Candidate> extract(String message, long nowMillis, TimeZone tz);
```
Маркеры обещаний/поручений RU/EN; очистка заголовка; дедлайн из `DateExtractor`;
сумма/адрес; приоритет по словам «срочно», «важно», «asap», «до конца дня».

### `TaskStore`
```java
public static final class Task { long id, createdAt, dueAt, chatId, messageId;
  String title, note, tag; boolean done; int priority; }
// add/update/remove/toggle, upcoming(now,horizon), overdue(now), byChat, search,
// serialize()/deserialize(json), markDone
```

### `ReminderEngine`
```java
static long nextTrigger(long dueAt, int repeatMinutes, long nowMillis); // 0 если не будет
```
### `Geofence`
```java
static double distanceMeters(double lat1, double lon1, double lat2, double lon2);
static boolean contains(double lat, double lon, double centerLat, double centerLon, double radiusM);
static int transition(boolean insideBefore, boolean insideAfter); // 1 enter, -1 exit, 0 none
```

---

## Пакет `automation`

```java
public final class AutomationRule {
  public String id, name, replyText, tag, regex;
  public List<String> keywords;
  public boolean enabled, caseSensitive;
  public int cooldownSeconds, startMinute = -1, endMinute = -1;
  public long senderId; // 0 = любой
  public List<String> actions; // "reply","notify","archive","mute","tag","macro"
  public List<String> macroSteps;
  static AutomationRule fromJson(Map<String,Object>); Map<String,Object> toJson();
  static String listToJson(List<AutomationRule>); static List<AutomationRule> listFromJson(String);
}
public static final class MessageContext {
  long chatId, senderId, nowMillis; String text, chatType; boolean isGroup, isDirect, isMention;
}
public final class RuleEngine {
  public interface CooldownStore { long lastFired(String ruleId); void markFired(String ruleId, long at); }
  static List<Match> evaluate(MessageContext ctx, List<AutomationRule> rules, CooldownStore store, long now);
  static final class Match { AutomationRule rule; List<String> actions; String replyText; }
}
```
Тихие часы и маршрутизация:
```java
public final class NotificationRouter {
  public static final class Config { boolean quietEnabled; int quietStart, quietEnd; // минуты
    Set<String> exceptionContacts; List<String> exceptionWords; boolean urgencyGrouping; }
  public static final class Event { String chatTitle, senderName, text; long chatId, senderId;
    boolean direct, mention, replyToMe; int unreadCount; }
  public static final class Decision { boolean allow, silent; String channel, groupKey, reason; int urgency; }
  static Decision route(Event e, Config c, long nowMillis);
}
public final class DigestBuilder {
  public static final class Item { String chat; String text; long time; int unread; int urgency; }
  static String build(List<Item> items, long now, int maxChars, boolean ru);
}
public final class MorningBriefing { static String build(List<DigestBuilder.Item> important,
  List<String> tasks, List<String> reminders, boolean ru); }
public final class MacroChain {
  static List<String> expand(List<String> steps, String senderName, String chatName, long now);
}
```

---

## Пакет `analytics`

```java
public final class UsageAggregator {
  public static final class Event { long timestamp, chatId; String chatTitle, kind; boolean outgoing;
    int chars; }
  static void add(Event e); // или экземплярный API — лучше экземпляр:
  // public void add(Event); totals(); perChat(limit); heatmap()[7][24]; topHours(); responseStats();
  // prune(now, retentionDays); serialize()/deserialize()
}
public final class ToxicityAnalyzer {
  public static final class Result { double toxicity, aggression, confidence;
    List<String> categories, matches; }
  static Result analyze(String text);
  static double conversationTension(List<String> recentMessages);
}
public final class SpamDetector {
  public static final class Result { double score; List<String> reasons; boolean spam; }
  static Result analyze(List<String> recentMessages, String text, boolean forwarded, boolean newAccount);
}
public final class DigitalFootprintReport {
  static final class Input { long messages, photos, videos, files, chats, accounts, cachedBytes,
    vaultItems, exports, notes; }
  static final class Report { String text; List<String> recommendations; int riskScore; }
  static Report build(Input in, boolean ru);
}
public final class CachePolicyEngine {
  public static final class Policy { int ttlDays, maxMb; boolean keepStarred; }
  public static final class Item { String id; long sizeBytes, lastAccess; boolean starred; }
  static List<String> evict(List<Item> items, Policy p, long now);
  static boolean shouldAutoDownload(String chatId, Set<String> whitelist, long fileSize,
    long maxAutoMb, boolean wifi);
}
public final class MediaDeduplicator {
  public static final class FileRef { String id, sha256, perceptualHash; long size; }
  static List<List<FileRef>> duplicates(List<FileRef> files, int hammingThreshold);
  static long savingsBytes(List<List<FileRef>> groups);
}
```

---

## Пакет `media`

```java
public final class StickerTagStore { // tags per sticker
  void setTags(String stickerId, Set<String> tags); Set<String> tags(String stickerId);
  List<String> findByTag(String tag); List<String> allTags();
  String serialize(); static StickerTagStore deserialize(String);
}
public final class StickerPackModel {
  public static final class Item { String filePath, emoji, type; long size; }
  public static final class Pack { String title, shortName; List<Item> items; }
  static List<String> validate(Pack pack); // лимиты Telegram, формат, дубли
}
public final class MediaJobQueue {
  enum State { QUEUED, RUNNING, DONE, FAILED, CANCELLED }
  public static final class Job { String id, input, output, type; State state; int attempts;
    long createdAt; }
  // add/next/complete/fail/cancel, serialize/deserialize, maxAttempts=2
}
public final class MediaPlanner {
  static int[] gifPlan(int width, int height, long maxBytes, int frames); // fps, scale, colors
  static long estimateAudioBytes(int seconds, int kbps);
}
```

---

## Пакет `net`

```java
public final class DcAddress { int dcId; String ip; int port; }
public final class ConnectionDiagnostics {
  public static final class Attempt { int dcId; long startedAt, finishedAt; boolean success; }
  void record(Attempt a);
  Summary summary(); // p50/p95, jitter, loss, byDc, score 0..100, verdict, recommendations
  String serialize(); static ... deserialize
}
public final class NetworkLogParser {
  public static final class Entry { long timestamp; String level, tag, message; }
  static Entry parse(String line);
  static List<Entry> parseAll(String text);
}
public final class ProxyRuleEngine {
  public static final class Proxy { String id, type, host, secret; int port, priority;
    boolean enabled; }
  public static final class State { int activeProxyIndex, failCount; boolean wifi, mobile; }
  static int choose(List<Proxy> proxies, State state, int dcId, boolean media);
}
public final class SplitTunnelPolicy {
  enum Kind { TEXT, MEDIA, CALL }
  static Kind classify(String mimeType, long size, boolean isCall);
  static boolean shouldProxy(Kind kind, Set<String> mediaOverrides, boolean proxyForMedia);
}
public final class StatsSnapshot {
  long users, online; long fetchedAt, updatedAt; String source; boolean offline;
  boolean isStale(long now); String formatUsers(boolean ru);
}
public final class StatsClientLogic {
  static StatsSnapshot parse(String json, long now);
  static boolean needsRefresh(StatsSnapshot s, long now, long ttl);
  static StatsSnapshot offline(StatsSnapshot cached);
}
```

---

## Пакет `util`

```java
public final class MarkdownLite {
  enum Type { TEXT, BOLD, ITALIC, STRIKE, CODE, LINK, HEADING, QUOTE, LIST_ITEM, CHECK_ITEM }
  static final class Span { Type type; int start, end; String url; int level; }
  static List<Span> parse(String markdown);
  static String toHtml(String markdown);
  static String toPlainText(String markdown);
  static int wordCount(String markdown);
}
public final class NoteStore {
  public static final class Note { long id, createdAt, updatedAt, selfDestructAt, chatId, messageId;
    String title, body; Set<String> tags; boolean pinned; }
  // add/update/remove/get, search(query,tag), backlinksFor(chatId,messageId), purgeExpired(now),
  // serialize/deserialize
}
public final class ReceiptParser {
  public static final class Item { String name; double qty, price, sum; }
  public static final class Receipt { double total; String currency, date, fiscalNumber;
    List<Item> items; float confidence; }
  static Receipt parse(String ocrText, String defaultCurrency);
}
public final class CurrencyConverter {
  void setRate(String code, double perUsd);
  double convert(double amount, String from, String to);
  static double parseAmount(String text); // 1 234,56 / 1.5k
  static String format(double value, String currency);
  String serializeRates(); void loadRates(String json);
}
public final class ParcelTracker {
  public static final class Carrier { String id, name, urlTemplate; }
  static Carrier detect(String number);
  static String trackingUrl(Carrier carrier, String number);
  static boolean looksValid(String number);
}
public final class ExpenseTracker {
  public static final class Entry { long id, timestamp; double amount; String currency, category,
    note, chatTitle; }
  void addFromMessage(String text, long nowMillis, String chatTitle);
  double total(String category, int year, int month);
  Map<String, Double> byCategory(int year, int month);
  String serialize(); static ExpenseTracker deserialize(String);
}
public final class ExpressionEvaluator {
  static double eval(String expr); // + - * / % ^, скобки, sqrt/abs/min/max/round, константы pi/e
  static String error(String expr); // null если ок
}
public final class ZipSafety {
  static final class Finding { String code, message; }
  static List<Finding> inspectEntryNames(List<String> names, long totalUncompressed, long compressed);
}
public final class OcrLayout {
  static final class Block { String text; int left, top, right, bottom; }
  static String toPlainText(List<Block> blocks);
  static List<Block> search(List<Block> blocks, String query);
}
```
