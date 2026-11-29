package com.astragram.core.ai;

import java.util.List;
import java.util.Locale;

/**
 * Builds SRT and WebVTT subtitle files out of {@link SpeechSegmenter.Segment} turns.
 *
 * <p>Only timing and speaker information lives in a segment; the optional {@code texts} overloads
 * attach the recognised transcript. Speaker names come from {@code speakerNames} (index = speaker
 * id); when a name is missing a stable Russian fallback {@code "Спикер N"} is used, so captions never
 * show a raw index.</p>
 *
 * <p>Timestamps are clamped to zero, SRT uses {@code HH:MM:SS,mmm}, WebVTT uses
 * {@code HH:MM:SS.mmm} and a {@code WEBVTT} header. Cue text is sanitised: line breaks collapse to
 * spaces and the {@code -->} sequence is made harmless so a transcript cannot corrupt the file.</p>
 */
public final class SubtitleBuilder {

    private SubtitleBuilder() {
    }

    /** SRT cue list without transcript text: each cue carries only the speaker label. */
    public static String toSrt(List<SpeechSegmenter.Segment> segments,
                               List<String> speakerNames) {
        return toSrt(segments, speakerNames, null);
    }

    /** SRT with transcript lines (one per segment, may be {@code null}/shorter than segments). */
    public static String toSrt(List<SpeechSegmenter.Segment> segments, List<String> speakerNames,
                               List<String> texts) {
        if (segments == null || segments.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder(segments.size() * 96);
        int index = 1;
        for (int i = 0; i < segments.size(); i++) {
            SpeechSegmenter.Segment segment = segments.get(i);
            if (segment == null) {
                continue;
            }
            long start = Math.max(0L, segment.startMs);
            long end = Math.max(start + 1L, segment.endMs);
            String label = speakerLabel(segment.speaker, speakerNames);
            String text = cueText(texts, i);
            sb.append(index++).append('\n');
            sb.append(formatSrtTimestamp(start)).append(" --> ")
                    .append(formatSrtTimestamp(end)).append('\n');
            sb.append(label);
            if (!text.isEmpty()) {
                sb.append(": ").append(text);
            }
            sb.append("\n\n");
        }
        return sb.toString();
    }

    /** WebVTT cue list without transcript text. */
    public static String toVtt(List<SpeechSegmenter.Segment> segments,
                               List<String> speakerNames) {
        return toVtt(segments, speakerNames, null);
    }

    /** WebVTT with transcript lines; speaker labels use the standard {@code <v Name>} syntax. */
    public static String toVtt(List<SpeechSegmenter.Segment> segments, List<String> speakerNames,
                               List<String> texts) {
        StringBuilder sb = new StringBuilder(segments == null ? 16 : segments.size() * 96);
        sb.append("WEBVTT\n\n");
        if (segments == null || segments.isEmpty()) {
            return sb.toString();
        }
        int index = 1;
        for (int i = 0; i < segments.size(); i++) {
            SpeechSegmenter.Segment segment = segments.get(i);
            if (segment == null) {
                continue;
            }
            long start = Math.max(0L, segment.startMs);
            long end = Math.max(start + 1L, segment.endMs);
            String label = speakerLabel(segment.speaker, speakerNames);
            String text = cueText(texts, i);
            sb.append(index++).append('\n');
            sb.append(formatVttTimestamp(start)).append(" --> ")
                    .append(formatVttTimestamp(end)).append('\n');
            if (text.isEmpty()) {
                sb.append(label).append('\n');
            } else {
                sb.append("<v ").append(sanitizeVoiceName(label)).append('>')
                        .append(text).append("</v>\n");
            }
            sb.append('\n');
        }
        return sb.toString();
    }

    /** Formats milliseconds as an SRT timestamp: {@code HH:MM:SS,mmm}. */
    public static String formatSrtTimestamp(long millis) {
        return format(millis, ',');
    }

    /** Formats milliseconds as a WebVTT timestamp: {@code HH:MM:SS.mmm}. */
    public static String formatVttTimestamp(long millis) {
        return format(millis, '.');
    }

    private static String format(long millis, char separator) {
        long total = Math.max(0L, millis);
        long hours = total / 3600000L;
        long minutes = (total / 60000L) % 60L;
        long seconds = (total / 1000L) % 60L;
        long millisPart = total % 1000L;
        return String.format(Locale.US, "%02d:%02d:%02d%c%03d",
                hours, minutes, seconds, separator, millisPart);
    }

    private static String speakerLabel(int speaker, List<String> speakerNames) {
        if (speakerNames != null && speaker >= 0 && speaker < speakerNames.size()) {
            String name = speakerNames.get(speaker);
            if (name != null && !name.trim().isEmpty()) {
                return name.trim();
            }
        }
        return "Спикер " + (Math.max(0, speaker) + 1);
    }

    private static String cueText(List<String> texts, int index) {
        if (texts == null || index < 0 || index >= texts.size()) {
            return "";
        }
        String raw = texts.get(index);
        if (raw == null) {
            return "";
        }
        return sanitizeCue(raw);
    }

    /** Collapses newlines and defuses {@code -->} so transcript text cannot break the cue format. */
    static String sanitizeCue(String text) {
        if (text == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(text.length());
        boolean space = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\r' || c == '\n' || c == '\t' || Character.isWhitespace(c)) {
                space = sb.length() > 0;
            } else {
                if (space) {
                    sb.append(' ');
                    space = false;
                }
                sb.append(c);
            }
        }
        String normalized = sb.toString().replace("-->", "->").replace("\u2192", "->");
        return normalized.trim();
    }

    private static String sanitizeVoiceName(String name) {
        if (name == null) {
            return "";
        }
        String clean = name.replace('<', ' ').replace('>', ' ').trim();
        return clean.isEmpty() ? "Спикер" : clean;
    }
}
