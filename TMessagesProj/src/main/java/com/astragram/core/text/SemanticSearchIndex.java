package com.astragram.core.text;

import com.astragram.core.util.JsonLite;
import com.astragram.core.util.Strings;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Brute-force semantic search over locally stored messages.
 *
 * <p>The index is intentionally simple: hashing vectors plus cosine similarity, a minimum score
 * of {@value #MIN_SCORE}, a hard cap of 50 000 documents and a stable sort (score, freshness).
 * Serialization uses {@link JsonLite}; vectors are recomputed from the stored text on load.</p>
 */
public final class SemanticSearchIndex {

    public static final int MAX_DOCUMENTS = 50000;
    public static final double MIN_SCORE = 0.05;
    private static final int DEFAULT_DIMENSIONS = 256;
    private static final int DEFAULT_LIMIT = 20;
    private static final int MAX_LIMIT = MAX_DOCUMENTS;

    /** Search hit. */
    public static final class Hit {
        public final String id;
        public final String text;
        public final long timestamp;
        public final long chatId;
        public final long messageId;
        public final double score;

        public Hit(String id, String text, long timestamp, long chatId, long messageId, double score) {
            this.id = id == null ? "" : id;
            this.text = text == null ? "" : text;
            this.timestamp = timestamp;
            this.chatId = chatId;
            this.messageId = messageId;
            this.score = score;
        }
    }

    private static final class Document {
        final String id;
        final String text;
        final long timestamp;
        final long chatId;
        final long messageId;
        final float[] vector;

        Document(String id, String text, long timestamp, long chatId, long messageId, float[] vector) {
            this.id = id;
            this.text = text;
            this.timestamp = timestamp;
            this.chatId = chatId;
            this.messageId = messageId;
            this.vector = vector;
        }
    }

    private final HashedEmbedder embedder;
    private final int dimensions;
    private final List<Document> documents;

    /** Creates an empty index; dimensions are clamped to {@code [64, 1024]}. */
    public SemanticSearchIndex(int dimensions) {
        this.embedder = new HashedEmbedder(dimensions);
        this.dimensions = this.embedder.dimensions();
        this.documents = new ArrayList<>();
    }

    /** Adds a document or replaces an existing document with the same id. */
    public void add(String id, String text, long timestamp, long chatId, long messageId) {
        String safeId = id == null ? "" : id;
        String safeText = text == null ? "" : text;
        float[] vector = embedder.embed(safeText);
        for (int i = 0; i < documents.size(); i++) {
            if (documents.get(i).id.equals(safeId)) {
                documents.set(i, new Document(safeId, safeText, timestamp, chatId, messageId, vector));
                return;
            }
        }
        if (documents.size() >= MAX_DOCUMENTS) {
            documents.remove(0);
        }
        documents.add(new Document(safeId, safeText, timestamp, chatId, messageId, vector));
    }

    /** Finds the top {@code limit} matches without time/chat filters. */
    public List<Hit> search(String query, int limit) {
        return search(query, limit, 0L, 0L, 0L);
    }

    /**
     * Filtered search. Non-positive {@code since}/{@code until} mean "unbounded"; {@code chatId}
     * equal to {@code 0} means "any chat".
     */
    public List<Hit> search(String query, int limit, long since, long until, long chatId) {
        if (Strings.isBlank(query) || documents.isEmpty()) {
            return Collections.emptyList();
        }
        int max = limit <= 0 ? DEFAULT_LIMIT : Math.min(limit, MAX_LIMIT);
        float[] queryVector = embedder.embed(query);
        List<Hit> hits = new ArrayList<>();
        for (Document document : documents) {
            if (since > 0 && document.timestamp < since) {
                continue;
            }
            if (until > 0 && document.timestamp > until) {
                continue;
            }
            if (chatId != 0 && document.chatId != chatId) {
                continue;
            }
            double score = HashedEmbedder.cosine(queryVector, document.vector);
            if (score < MIN_SCORE) {
                continue;
            }
            hits.add(new Hit(document.id, document.text, document.timestamp,
                    document.chatId, document.messageId, score));
        }
        Collections.sort(hits, new Comparator<Hit>() {
            @Override
            public int compare(Hit a, Hit b) {
                int byScore = Double.compare(b.score, a.score);
                if (byScore != 0) {
                    return byScore;
                }
                int byTime = Long.compare(b.timestamp, a.timestamp);
                if (byTime != 0) {
                    return byTime;
                }
                int byMessage = Long.compare(b.messageId, a.messageId);
                if (byMessage != 0) {
                    return byMessage;
                }
                return a.id.compareTo(b.id);
            }
        });
        if (hits.size() > max) {
            hits = new ArrayList<>(hits.subList(0, max));
        }
        return Collections.unmodifiableList(hits);
    }

    /** Number of stored documents. */
    public int size() {
        return documents.size();
    }

    /** Removes all documents. */
    public void clear() {
        documents.clear();
    }

    /** Removes every document that belongs to {@code chatId}. */
    public void removeByChat(long chatId) {
        for (int i = documents.size() - 1; i >= 0; i--) {
            if (documents.get(i).chatId == chatId) {
                documents.remove(i);
            }
        }
    }

    /** Serializes the index to JSON. */
    public String serialize() {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("v", 1);
        root.put("dims", dimensions);
        List<Object> docs = new ArrayList<>();
        for (Document document : documents) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", document.id);
            item.put("text", document.text);
            item.put("timestamp", document.timestamp);
            item.put("chatId", document.chatId);
            item.put("messageId", document.messageId);
            docs.add(item);
        }
        root.put("docs", docs);
        return JsonLite.stringify(root);
    }

    /** Restores an index from JSON. Malformed input yields an empty index. */
    public static SemanticSearchIndex deserialize(String json) {
        if (Strings.isBlank(json)) {
            return new SemanticSearchIndex(DEFAULT_DIMENSIONS);
        }
        try {
            Map<String, Object> root = JsonLite.parseObject(json);
            int dims = JsonLite.optInt(root, "dims", DEFAULT_DIMENSIONS);
            SemanticSearchIndex index = new SemanticSearchIndex(dims);
            List<Object> docs = JsonLite.optArray(root, "docs");
            for (Object raw : docs) {
                if (!(raw instanceof Map)) {
                    continue;
                }
                @SuppressWarnings("unchecked")
                Map<String, Object> item = (Map<String, Object>) raw;
                String id = JsonLite.optString(item, "id", "");
                String text = JsonLite.optString(item, "text", "");
                long timestamp = JsonLite.optLong(item, "timestamp", 0L);
                long chatId = JsonLite.optLong(item, "chatId", 0L);
                long messageId = JsonLite.optLong(item, "messageId", 0L);
                index.add(id, text, timestamp, chatId, messageId);
            }
            return index;
        } catch (RuntimeException ignored) {
            return new SemanticSearchIndex(DEFAULT_DIMENSIONS);
        }
    }
}
