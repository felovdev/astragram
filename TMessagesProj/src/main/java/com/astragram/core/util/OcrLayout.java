package com.astragram.core.util;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Reconstruction and search helpers for OCR output. OCR engines return blocks in arbitrary order;
 * this class produces a stable reading order (top-to-bottom, left-to-right within a line) and lets
 * callers find text without a full-text index.
 */
public final class OcrLayout {

    public static final class Block {
        public String text;
        public int left;
        public int top;
        public int right;
        public int bottom;

        public Block() {
            this.text = "";
        }

        public Block(String text, int left, int top, int right, int bottom) {
            this.text = text == null ? "" : text;
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
        }

        public int width() {
            return right - left;
        }

        public int height() {
            return bottom - top;
        }

        public int centerY() {
            return (top + bottom) / 2;
        }

        @Override
        public String toString() {
            return "'" + text + "'@" + left + "," + top + "-" + right + "," + bottom;
        }
    }

    private OcrLayout() {
    }

    /** Sorts blocks into reading order without modifying the input list. */
    public static List<Block> readingOrder(List<Block> blocks) {
        List<Block> result = new ArrayList<>();
        if (blocks != null) {
            for (Block block : blocks) {
                if (block != null) {
                    result.add(block);
                }
            }
        }
        Collections.sort(result, new Comparator<Block>() {
            @Override
            public int compare(Block a, Block b) {
                int byTop = Integer.compare(a.top, b.top);
                if (byTop != 0) {
                    return byTop;
                }
                int byLeft = Integer.compare(a.left, b.left);
                if (byLeft != 0) {
                    return byLeft;
                }
                return Integer.compare(a.bottom, b.bottom);
            }
        });

        List<List<Block>> lines = new ArrayList<>();
        List<Block> current = null;
        int lineTop = 0;
        int lineBottom = 0;
        for (Block block : result) {
            if (current == null || !sameLine(block, lineTop, lineBottom)) {
                current = new ArrayList<>();
                lines.add(current);
                lineTop = block.top;
                lineBottom = block.bottom;
            } else {
                lineTop = Math.min(lineTop, block.top);
                lineBottom = Math.max(lineBottom, block.bottom);
            }
            current.add(block);
        }

        List<Block> ordered = new ArrayList<>();
        for (List<Block> line : lines) {
            Collections.sort(line, new Comparator<Block>() {
                @Override
                public int compare(Block a, Block b) {
                    int byLeft = Integer.compare(a.left, b.left);
                    if (byLeft != 0) {
                        return byLeft;
                    }
                    int byTop = Integer.compare(a.top, b.top);
                    if (byTop != 0) {
                        return byTop;
                    }
                    return Integer.compare(a.bottom, b.bottom);
                }
            });
            ordered.addAll(line);
        }
        return ordered;
    }

    private static boolean sameLine(Block block, int lineTop, int lineBottom) {
        int height = Math.max(1, lineBottom - lineTop);
        int tolerance = Math.max(10, height / 2);
        int center = (lineTop + lineBottom) / 2;
        if (Math.abs(block.centerY() - center) <= tolerance) {
            return true;
        }
        int overlap = Math.min(lineBottom, block.bottom) - Math.max(lineTop, block.top);
        int minHeight = Math.max(1, Math.min(height, Math.max(1, block.bottom - block.top)));
        return overlap > minHeight / 2;
    }

    /** Plain text in reading order; words inside one line are joined with a single space. */
    public static String toPlainText(List<Block> blocks) {
        List<Block> ordered = readingOrder(blocks);
        if (ordered.isEmpty()) {
            return "";
        }
        StringBuilder out = new StringBuilder();
        int lastTop = Integer.MIN_VALUE;
        int lastBottom = Integer.MIN_VALUE;
        for (Block block : ordered) {
            String text = Strings.normalizeSpace(block.text);
            if (text.isEmpty()) {
                continue;
            }
            boolean newLine = lastTop == Integer.MIN_VALUE
                    || !sameLine(block, lastTop, lastBottom);
            if (!newLine) {
                if (out.length() > 0) {
                    out.append(' ');
                }
            } else {
                if (out.length() > 0) {
                    out.append('\n');
                }
                lastTop = block.top;
                lastBottom = block.bottom;
            }
            out.append(text);
            if (!newLine) {
                lastTop = Math.min(lastTop, block.top);
                lastBottom = Math.max(lastBottom, block.bottom);
            }
        }
        return out.toString();
    }

    /** All blocks whose text contains the query (case-insensitive), in reading order. */
    public static List<Block> search(List<Block> blocks, String query) {
        List<Block> result = new ArrayList<>();
        if (query == null || query.trim().isEmpty()) {
            return result;
        }
        String needle = query.trim().toLowerCase(Locale.ROOT);
        for (Block block : readingOrder(blocks)) {
            if (block.text != null && block.text.toLowerCase(Locale.ROOT).contains(needle)) {
                result.add(block);
            }
        }
        return result;
    }
}
