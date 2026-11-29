package com.astragram.core.ai;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Cleans up raw speech recognition output and joins diarized turns into a readable transcript.
 *
 * <p>{@link #cleanup(String, String)} is deliberately conservative: it fixes whitespace and
 * punctuation spacing, drops standalone hesitation sounds (RU {@code эм/ну/ээ}, EN {@code um/uh}),
 * collapses stutters such as "я я я", restores sentence capitalisation and turns the English pronoun
 * {@code i} into {@code I}. It never rewrites wording and never throws.</p>
 *
 * <p>{@link #joinBySpeaker(List, List)} has no transcript text in a
 * {@link SpeechSegmenter.Segment}, so it emits a speaker timeline; the three-argument overload
 * merges consecutive turns of the same speaker into "{@code Имя: текст}" paragraphs.</p>
 */
public final class TranscriptionPostProcessor {

    private static final Pattern SPACES = Pattern.compile("[\\s\\u00A0]+");
    private static final Pattern SPACE_BEFORE_PUNCTUATION = Pattern.compile("\\s+([,.;:!?…])");
    private static final Pattern SPACE_AFTER_PUNCTUATION = Pattern.compile("([,;:])(?=\\S)");
    private static final Pattern STUTTER = Pattern.compile("\\b([\\p{L}]{1,20})(?:\\s+\\1\\b)+",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern ENGLISH_I = Pattern.compile("\\bi(?=\\b|['’])",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern START_FILLER = Pattern.compile(
            "(?i)^(?:эм+|ээ+|мм+|ну|um+|uh+|erm|hmm|ah)\\b[,\\s]*");
    private static final Pattern INLINE_FILLER = Pattern.compile(
            "(?i)\\b(?:эм+|ээ+|мм+|um+|uh+|erm|hmm|ah)\\b[,\\s]*");

    private TranscriptionPostProcessor() {
    }

    public static String cleanup(String raw, String lang) {
        if (raw == null) {
            return "";
        }
        String text = SPACES.matcher(raw.replace('\u00A0', ' ')).replaceAll(" ").trim();
        if (text.isEmpty()) {
            return "";
        }
        boolean english = isEnglish(text, lang);
        for (int pass = 0; pass < 3 && START_FILLER.matcher(text).find(); pass++) {
            text = START_FILLER.matcher(text).replaceFirst("");
        }
        text = INLINE_FILLER.matcher(text).replaceAll("");
        text = SPACES.matcher(text).replaceAll(" ").trim();
        text = STUTTER.matcher(text).replaceAll("$1");
        text = SPACE_BEFORE_PUNCTUATION.matcher(text).replaceAll("$1");
        text = SPACE_AFTER_PUNCTUATION.matcher(text).replaceAll("$1 ");
        text = SPACES.matcher(text).replaceAll(" ").trim();
        if (text.isEmpty()) {
            return "";
        }
        text = capitaliseFirst(text);
        text = capitaliseSentences(text);
        if (english) {
            text = ENGLISH_I.matcher(text).replaceAll("I");
        }
        if (needsTerminalDot(text)) {
            text = text + ".";
        }
        return text;
    }

    /** Speaker timeline: one line per turn block, useful when only diarization is available. */
    public static String joinBySpeaker(List<SpeechSegmenter.Segment> segments,
                                       List<String> speakerNames) {
        return join(segments, speakerNames, null);
    }

    /**
     * Transcript grouped by speaker: consecutive turns of the same speaker are merged into one
     * paragraph "{@code Имя: текст}". Missing texts are treated as empty.
     */
    public static String joinBySpeaker(List<SpeechSegmenter.Segment> segments,
                                       List<String> speakerNames, List<String> texts) {
        return join(segments, speakerNames, texts);
    }

    private static String join(List<SpeechSegmenter.Segment> segments, List<String> speakerNames,
                               List<String> texts) {
        if (segments == null || segments.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        int blockStart = 0;
        int index = 0;
        while (index < segments.size()) {
            SpeechSegmenter.Segment first = segments.get(index);
            if (first == null) {
                index++;
                continue;
            }
            blockStart = index;
            int speaker = first.speaker;
            StringBuilder blockText = new StringBuilder();
            long start = first.startMs;
            long end = first.endMs;
            int cursor = index;
            while (cursor < segments.size()) {
                SpeechSegmenter.Segment segment = segments.get(cursor);
                if (segment == null || segment.speaker != speaker) {
                    break;
                }
                end = segment.endMs;
                String text = textAt(texts, cursor);
                if (!text.isEmpty()) {
                    if (blockText.length() > 0) {
                        blockText.append(' ');
                    }
                    blockText.append(text);
                }
                cursor++;
            }
            String label = label(speaker, speakerNames);
            if (blockText.length() == 0) {
                sb.append(label).append(" (").append(SubtitleBuilder.formatVttTimestamp(start))
                        .append(" - ").append(SubtitleBuilder.formatVttTimestamp(end)).append(')');
            } else {
                sb.append(label).append(": ").append(cleanup(blockText.toString(), "auto"));
            }
            sb.append('\n');
            index = cursor > blockStart ? cursor : blockStart + 1;
        }
        return sb.toString();
    }

    private static String textAt(List<String> texts, int index) {
        if (texts == null || index < 0 || index >= texts.size()) {
            return "";
        }
        String value = texts.get(index);
        return value == null ? "" : value.trim();
    }

    private static String label(int speaker, List<String> speakerNames) {
        if (speakerNames != null && speaker >= 0 && speaker < speakerNames.size()) {
            String name = speakerNames.get(speaker);
            if (name != null && !name.trim().isEmpty()) {
                return name.trim();
            }
        }
        return "Спикер " + (Math.max(0, speaker) + 1);
    }

    private static boolean isEnglish(String text, String lang) {
        String code = lang == null ? "" : lang.trim().toLowerCase(Locale.ROOT);
        if ("en".equals(code)) {
            return true;
        }
        if ("ru".equals(code)) {
            return false;
        }
        int cyrillic = 0;
        int latin = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (!Character.isLetter(c)) {
                continue;
            }
            Character.UnicodeBlock block = Character.UnicodeBlock.of(c);
            if (block == Character.UnicodeBlock.CYRILLIC) {
                cyrillic++;
            } else if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')) {
                latin++;
            }
        }
        return latin > cyrillic;
    }

    private static String capitaliseFirst(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isLetter(c)) {
                char upper = Character.toUpperCase(c);
                if (c == upper) {
                    return text;
                }
                return text.substring(0, i) + upper + text.substring(i + 1);
            }
        }
        return text;
    }

    private static String capitaliseSentences(String text) {
        StringBuilder sb = new StringBuilder(text.length());
        boolean start = true;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (start && Character.isLetter(c)) {
                sb.append(Character.toUpperCase(c));
                start = false;
            } else {
                sb.append(c);
                if (c == '.' || c == '!' || c == '?' || c == '…') {
                    start = true;
                } else if (!Character.isWhitespace(c) && "\"'«»([{“„".indexOf(c) < 0) {
                    start = false;
                }
            }
        }
        return sb.toString();
    }

    private static boolean needsTerminalDot(String text) {
        char last = text.charAt(text.length() - 1);
        if (!Character.isLetterOrDigit(last)) {
            return false;
        }
        // "Ок" stays "Ок"; a real phrase gets a full stop so captions read as sentences.
        return text.indexOf(' ') > 0;
    }
}
