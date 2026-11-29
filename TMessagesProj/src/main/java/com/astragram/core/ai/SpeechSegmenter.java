package com.astragram.core.ai;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Offline speech segmentation and lightweight speaker diarization.
 *
 * <p>Pipeline, all deterministic and dependency free:</p>
 * <ol>
 *   <li>25 ms frames with a 10 ms hop and a Hann window, radix-2 FFT (512 points at 16 kHz);</li>
 *   <li>per-frame energy in dBFS, zero-crossing rate, spectral centroid and normalised spectral
 *       flux;</li>
 *   <li>an adaptive VAD: the noise floor is the 20th percentile of the frame energies, the speech
 *       threshold is {@code floor + 9 dB} clamped to {@code [p90 - 6 dB, -60 dB]}, three
 *       consecutive frames start a region, 120 ms of hangover keep it open, low-energy head/tail
 *       frames are trimmed;</li>
 *   <li>short gaps are merged ({@value #MERGE_GAP_MS} ms), regions shorter than
 *       {@value #MIN_SPEECH_MS} ms are dropped;</li>
 *   <li>13 MFCC-like coefficients (24 mel filters + DCT-II) plus centroid/flux/ZCR statistics form a
 *       {@value #FEATURE_DIMS}-dimensional turn embedding scaled into physical units;</li>
 *   <li>deterministic k-means (farthest-first initialisation, no RNG) for k = 1..maxSpeakers; k is
 *       accepted only while it reduces inertia by at least 18% and the centroids stay separated, so
 *       homogeneous audio stays at one speaker;</li>
 *   <li>label smoothing of very short turns, merging of adjacent same-speaker turns, speakers are
 *       renumbered by first appearance and every turn gets a confidence.</li>
 * </ol>
 *
 * <p>{@code null}, too-short (&lt; ~55 ms), silent or {@code NaN}-poisoned input yields an empty
 * list; the method never throws. Analyses are capped at {@value #MAX_ANALYSIS_FRAMES} frames
 * (~15 minutes at 16 kHz) to keep memory bounded on phones.</p>
 */
public final class SpeechSegmenter {

    /** One detected speech turn. */
    public static final class Segment {
        /** Turn start in milliseconds from the beginning of the buffer. */
        public final long startMs;
        /** Turn end in milliseconds (exclusive). */
        public final long endMs;
        /** Zero-based speaker id, renumbered by first appearance. */
        public final int speaker;
        /** 0..1 confidence of the speaker assignment. */
        public final float confidence;
        /** Mean frame energy of the turn in dBFS (negative, e.g. {@code -18.5}). */
        public final float energy;

        public Segment(long startMs, long endMs, int speaker, float confidence, float energy) {
            this.startMs = startMs < 0 ? 0 : startMs;
            this.endMs = endMs < this.startMs ? this.startMs : endMs;
            this.speaker = speaker;
            this.confidence = confidence;
            this.energy = energy;
        }

        public long durationMs() {
            return endMs - startMs;
        }

        @Override
        public String toString() {
            return "Segment{" + startMs + ".." + endMs + " ms, speaker=" + speaker
                    + ", confidence=" + confidence + ", energy=" + energy + " dBFS}";
        }
    }

    /** Frame length used for analysis. */
    public static final double FRAME_SECONDS = 0.025d;
    /** Frame hop used for analysis. */
    public static final double HOP_SECONDS = 0.010d;
    /** Turns shorter than this are discarded. */
    public static final int MIN_SPEECH_MS = 250;
    /** Speech regions separated by less than this are joined. */
    public static final int MERGE_GAP_MS = 250;
    /** Symmetric padding added to a detected turn, clipped to the buffer. */
    public static final int PAD_MS = 40;
    /** Analysis cap: ~15 minutes at 16 kHz. */
    public static final int MAX_ANALYSIS_FRAMES = 90000;
    /** Number of MFCC-like coefficients kept per frame. */
    public static final int MFCC_COUNT = 13;
    /** Dimension of the per-turn embedding used for clustering. */
    public static final int FEATURE_DIMS = 17;

    private static final int MIN_ONSET_FRAMES = 3;
    private static final int HANGOVER_FRAMES = 12;
    private static final int MEL_BANDS = 24;
    private static final int MAX_CLUSTER_K = 12;
    private static final int KMEANS_ITERATIONS = 40;
    private static final double MIN_CLUSTER_GAIN = 0.18d;
    private static final double MIN_CLUSTER_SEPARATION = 1.0d;
    // Fixed, perceptually meaningful scales instead of per-turn standardisation: dividing by the
    // spread of only two turns would amplify numerical noise into a fake speaker change.
    private static final double MFCC_SCALE = 15.0d;
    private static final double CENTROID_SCALE = 0.02d;
    private static final double FLUX_SCALE = 0.1d;
    private static final double ZCR_SCALE = 0.1d;
    private static final double DB_SCALE = 10.0d;
    private static final int SHORT_TURN_MS = 450;
    private static final double EPS = 1e-12d;

    private SpeechSegmenter() {
    }

    public static List<Segment> segment(float[] pcmMono, int sampleRate, int maxSpeakers) {
        List<Segment> empty = Collections.emptyList();
        if (pcmMono == null || sampleRate <= 0) {
            return empty;
        }
        int frameLen = (int) Math.round(FRAME_SECONDS * sampleRate);
        if (frameLen < 16) {
            frameLen = 16;
        }
        int hop = (int) Math.round(HOP_SECONDS * sampleRate);
        if (hop < 1) {
            hop = 1;
        }
        int totalSamples = pcmMono.length;
        if (totalSamples < frameLen + hop * MIN_ONSET_FRAMES) {
            return empty;
        }
        int nFrames = 1 + (totalSamples - frameLen) / hop;
        if (nFrames < MIN_ONSET_FRAMES + 1) {
            return empty;
        }
        if (nFrames > MAX_ANALYSIS_FRAMES) {
            nFrames = MAX_ANALYSIS_FRAMES;
        }
        long totalMs = Math.round(totalSamples * 1000.0d / sampleRate);

        Features features = computeFeatures(pcmMono, sampleRate, frameLen, hop, nFrames);
        double threshold = adaptiveThreshold(features.db);
        boolean[] voicing = voicingMask(features.db, threshold);
        List<RawSegment> turns = collectTurns(voicing, features.db, threshold, hop, frameLen,
                sampleRate, totalMs);
        if (turns.isEmpty()) {
            return empty;
        }
        assignSpeakers(turns, features, maxSpeakers);
        return toSegments(turns);
    }

    private static double adaptiveThreshold(double[] db) {
        double[] sorted = db.clone();
        Arrays.sort(sorted);
        double p20 = quantile(sorted, 0.20d);
        double p90 = quantile(sorted, 0.90d);
        double threshold = p20 + 9.0d;
        if (threshold < -60.0d) {
            threshold = -60.0d;
        }
        // Never place the threshold above the loud part: a completely active clip stays speech.
        if (threshold > p90 - 6.0d) {
            threshold = p90 - 6.0d;
        }
        if (threshold < -75.0d) {
            threshold = -75.0d;
        }
        return threshold;
    }

    private static double quantile(double[] sorted, double q) {
        if (sorted.length == 0) {
            return 0.0d;
        }
        double position = q * (sorted.length - 1);
        int low = (int) Math.floor(position);
        int high = (int) Math.ceil(position);
        if (low < 0) {
            low = 0;
        }
        if (high >= sorted.length) {
            high = sorted.length - 1;
        }
        double fraction = position - low;
        return sorted[low] * (1.0d - fraction) + sorted[high] * fraction;
    }

    private static boolean[] voicingMask(double[] db, double threshold) {
        boolean[] speech = new boolean[db.length];
        boolean active = false;
        int aboveRun = 0;
        int onset = -1;
        int belowRun = 0;
        for (int i = 0; i < db.length; i++) {
            boolean loud = db[i] > threshold;
            boolean candidate = db[i] > threshold - 3.0d;
            if (!active) {
                if (candidate) {
                    if (aboveRun == 0) {
                        onset = i;
                    }
                    aboveRun++;
                    if (loud && aboveRun >= MIN_ONSET_FRAMES) {
                        active = true;
                        belowRun = 0;
                        int from = onset < 0 ? i : onset;
                        for (int j = from; j <= i; j++) {
                            speech[j] = true;
                        }
                    }
                } else {
                    aboveRun = 0;
                    onset = -1;
                }
            } else {
                speech[i] = true;
                if (loud) {
                    belowRun = 0;
                } else {
                    belowRun++;
                    if (belowRun >= HANGOVER_FRAMES) {
                        active = false;
                        aboveRun = 0;
                        onset = -1;
                    }
                }
            }
        }
        return speech;
    }

    private static List<RawSegment> collectTurns(boolean[] voicing, double[] db, double threshold,
                                                 int hop, int frameLen, int sampleRate,
                                                 long totalMs) {
        List<RawSegment> regions = new ArrayList<RawSegment>();
        int i = 0;
        while (i < voicing.length) {
            if (!voicing[i]) {
                i++;
                continue;
            }
            int start = i;
            while (i < voicing.length && voicing[i]) {
                i++;
            }
            int end = i - 1;
            while (start <= end && db[start] < threshold) {
                start++;
            }
            while (end >= start && db[end] < threshold) {
                end--;
            }
            if (start > end) {
                continue;
            }
            long startMs = frameStartMs(start, hop, sampleRate);
            long endMs = frameEndMs(end, hop, frameLen, sampleRate, totalMs);
            startMs = Math.max(0L, startMs - PAD_MS);
            endMs = Math.min(totalMs, endMs + PAD_MS);
            if (endMs <= startMs) {
                continue;
            }
            RawSegment region = new RawSegment();
            region.startFrame = start;
            region.endFrame = end + 1;
            region.startMs = startMs;
            region.endMs = endMs;
            regions.add(region);
        }

        List<RawSegment> merged = new ArrayList<RawSegment>(regions.size());
        for (int r = 0; r < regions.size(); r++) {
            RawSegment current = regions.get(r);
            if (!merged.isEmpty()) {
                RawSegment last = merged.get(merged.size() - 1);
                if (current.startMs - last.endMs <= MERGE_GAP_MS) {
                    last.endFrame = current.endFrame;
                    last.endMs = Math.max(last.endMs, current.endMs);
                    continue;
                }
            }
            merged.add(current);
        }

        List<RawSegment> result = new ArrayList<RawSegment>(merged.size());
        for (int r = 0; r < merged.size(); r++) {
            RawSegment turn = merged.get(r);
            if (turn.endMs - turn.startMs < MIN_SPEECH_MS) {
                continue;
            }
            result.add(turn);
        }
        return result;
    }

    private static void assignSpeakers(List<RawSegment> turns, Features features, int maxSpeakers) {
        int n = turns.size();
        double[][] raw = buildEmbeddings(turns, features);
        int kLimit = maxSpeakers <= 0 ? 1 : maxSpeakers;
        if (kLimit > MAX_CLUSTER_K) {
            kLimit = MAX_CLUSTER_K;
        }
        if (kLimit > n) {
            kLimit = n;
        }
        if (n == 1 || kLimit <= 1) {
            for (int i = 0; i < n; i++) {
                turns.get(i).speaker = 0;
                turns.get(i).confidence = 0.85f;
            }
            mergeSameSpeakerTurns(turns);
            return;
        }

        double[][] points = normaliseEmbedding(raw);
        KMeansResult unit = kmeans(points, 1);
        int chosenK = 1;
        KMeansResult chosen = unit;
        if (unit.inertia > 1e-9d) {
            double previous = unit.inertia;
            for (int k = 2; k <= kLimit; k++) {
                KMeansResult candidate = kmeans(points, k);
                double gain = (previous - candidate.inertia) / unit.inertia;
                if (gain < MIN_CLUSTER_GAIN || !wellSeparated(candidate.centroids)) {
                    break;
                }
                chosenK = k;
                chosen = candidate;
                previous = candidate.inertia;
            }
        }

        if (chosenK <= 1) {
            for (int i = 0; i < n; i++) {
                turns.get(i).speaker = 0;
                turns.get(i).confidence = 0.85f;
            }
            mergeSameSpeakerTurns(turns);
            return;
        }

        int[] labels = chosen.labels.clone();
        smoothLabels(turns, labels);
        for (int i = 0; i < n; i++) {
            turns.get(i).speaker = labels[i];
            turns.get(i).confidence = turnConfidence(points[i], chosen.centroids, labels[i]);
        }
        mergeSameSpeakerTurns(turns);
    }

    private static float turnConfidence(double[] point, double[][] centroids, int label) {
        double own = Math.sqrt(squaredDistance(point, centroids[label]));
        double nearestOther = Double.MAX_VALUE;
        for (int c = 0; c < centroids.length; c++) {
            if (c == label) {
                continue;
            }
            double distance = Math.sqrt(squaredDistance(point, centroids[c]));
            if (distance < nearestOther) {
                nearestOther = distance;
            }
        }
        if (nearestOther == Double.MAX_VALUE) {
            return 0.85f;
        }
        double confidence = 0.5d + 0.5d * (nearestOther - own) / (nearestOther + own + EPS);
        if (confidence < 0.30d) {
            confidence = 0.30d;
        }
        if (confidence > 0.99d) {
            confidence = 0.99d;
        }
        return (float) confidence;
    }

    private static void smoothLabels(List<RawSegment> turns, int[] labels) {
        for (int i = 1; i + 1 < labels.length; i++) {
            if (labels[i] != labels[i - 1] && labels[i - 1] == labels[i + 1]
                    && turns.get(i).endMs - turns.get(i).startMs < SHORT_TURN_MS) {
                labels[i] = labels[i - 1];
            }
        }
    }

    private static void mergeSameSpeakerTurns(List<RawSegment> turns) {
        List<RawSegment> merged = new ArrayList<RawSegment>(turns.size());
        for (int i = 0; i < turns.size(); i++) {
            RawSegment current = turns.get(i);
            if (!merged.isEmpty()) {
                RawSegment last = merged.get(merged.size() - 1);
                if (last.speaker == current.speaker
                        && current.startMs - last.endMs <= MERGE_GAP_MS) {
                    double lastWeight = Math.max(1L, last.endMs - last.startMs);
                    double currentWeight = Math.max(1L, current.endMs - current.startMs);
                    last.confidence = (float) ((last.confidence * lastWeight
                            + current.confidence * currentWeight) / (lastWeight + currentWeight));
                    last.energy = (float) ((last.energy * lastWeight
                            + current.energy * currentWeight) / (lastWeight + currentWeight));
                    last.endMs = Math.max(last.endMs, current.endMs);
                    last.endFrame = Math.max(last.endFrame, current.endFrame);
                    continue;
                }
            }
            merged.add(current);
        }
        turns.clear();
        turns.addAll(merged);
    }

    private static List<Segment> toSegments(List<RawSegment> turns) {
        List<Segment> result = new ArrayList<Segment>(turns.size());
        int nextSpeaker = 0;
        int[] remap = new int[Math.max(1, MAX_CLUSTER_K)];
        Arrays.fill(remap, -1);
        long previousEnd = 0L;
        for (int i = 0; i < turns.size(); i++) {
            RawSegment turn = turns.get(i);
            int speaker = turn.speaker;
            if (speaker < 0 || speaker >= remap.length) {
                speaker = 0;
            }
            if (remap[speaker] < 0) {
                remap[speaker] = nextSpeaker++;
            }
            long start = Math.max(turn.startMs, previousEnd);
            long end = Math.max(start, turn.endMs);
            previousEnd = end;
            result.add(new Segment(start, end, remap[speaker], turn.confidence, turn.energy));
        }
        return result;
    }

    private static long frameStartMs(int frame, int hop, int sampleRate) {
        return Math.round(frame * (double) hop * 1000.0d / sampleRate);
    }

    private static long frameEndMs(int frame, int hop, int frameLen, int sampleRate,
                                   long totalMs) {
        long value = Math.round((frame * (double) hop + frameLen) * 1000.0d / sampleRate);
        return Math.min(totalMs, value);
    }

    private static double[][] buildEmbeddings(List<RawSegment> turns, Features features) {
        int n = turns.size();
        double[][] result = new double[n][FEATURE_DIMS];
        for (int i = 0; i < n; i++) {
            RawSegment turn = turns.get(i);
            int from = Math.max(0, turn.startFrame);
            int to = Math.min(features.db.length, turn.endFrame);
            int frames = Math.max(1, to - from);
            double[] mfccSum = new double[MFCC_COUNT - 1];
            double centroidSum = 0.0d;
            double centroidSquareSum = 0.0d;
            double fluxSum = 0.0d;
            double zcrSum = 0.0d;
            double dbSum = 0.0d;
            for (int f = from; f < to; f++) {
                double[] coefficients = features.mfcc[f];
                for (int c = 1; c < MFCC_COUNT; c++) {
                    mfccSum[c - 1] += coefficients[c];
                }
                double centroid = features.centroid[f];
                centroidSum += centroid;
                centroidSquareSum += centroid * centroid;
                fluxSum += features.flux[f];
                zcrSum += features.zcr[f];
                dbSum += features.db[f];
            }
            double centroidMean = centroidSum / frames;
            double variance = centroidSquareSum / frames - centroidMean * centroidMean;
            double centroidStd = variance > 0.0d ? Math.sqrt(variance) : 0.0d;
            int index = 0;
            for (int c = 0; c < MFCC_COUNT - 1; c++) {
                result[i][index++] = mfccSum[c] / frames;
            }
            result[i][index++] = centroidMean;
            result[i][index++] = centroidStd;
            result[i][index++] = fluxSum / frames;
            result[i][index++] = zcrSum / frames;
            result[i][index] = dbSum / frames;
            turn.energy = (float) (dbSum / frames);
        }
        return result;
    }

    /**
     * Scales the raw turn embedding with fixed, physically meaningful units (MFCC units, share of
     * Nyquist, dB) so that a centroid distance of {@value #MIN_CLUSTER_SEPARATION} always means
     * "these turns really sound different". Normalising per turn instead would turn float noise of
     * two identical turns into a fake speaker change.
     */
    private static double[][] normaliseEmbedding(double[][] raw) {
        int n = raw.length;
        int dims = raw[0].length;
        double[][] result = new double[n][dims];
        for (int i = 0; i < n; i++) {
            for (int d = 0; d < dims; d++) {
                result[i][d] = raw[i][d] / dimensionScale(d);
            }
        }
        return result;
    }

    private static double dimensionScale(int dimension) {
        if (dimension < MFCC_COUNT - 1) {
            return MFCC_SCALE;
        }
        switch (dimension) {
            case 12:
            case 13:
                return CENTROID_SCALE;
            case 14:
                return FLUX_SCALE;
            case 15:
                return ZCR_SCALE;
            case 16:
                return DB_SCALE;
            default:
                return 1.0d;
        }
    }

    private static KMeansResult kmeans(double[][] points, int k) {
        int n = points.length;
        int dims = points[0].length;
        double[][] centroids = new double[k][dims];
        double[] mean = new double[dims];
        for (int i = 0; i < n; i++) {
            for (int d = 0; d < dims; d++) {
                mean[d] += points[i][d];
            }
        }
        for (int d = 0; d < dims; d++) {
            mean[d] /= n;
        }
        int first = 0;
        double best = -1.0d;
        for (int i = 0; i < n; i++) {
            double distance = squaredDistance(points[i], mean);
            if (distance > best + EPS) {
                best = distance;
                first = i;
            }
        }
        centroids[0] = points[first].clone();
        for (int c = 1; c < k; c++) {
            int pick = 0;
            double pickDistance = -1.0d;
            for (int i = 0; i < n; i++) {
                double distance = Double.MAX_VALUE;
                for (int j = 0; j < c; j++) {
                    double d = squaredDistance(points[i], centroids[j]);
                    if (d < distance) {
                        distance = d;
                    }
                }
                if (distance > pickDistance + EPS) {
                    pickDistance = distance;
                    pick = i;
                }
            }
            centroids[c] = points[pick].clone();
        }

        int[] labels = new int[n];
        Arrays.fill(labels, -1);
        double inertia = 0.0d;
        double[][] sums = new double[k][dims];
        int[] counts = new int[k];
        for (int iteration = 0; iteration < KMEANS_ITERATIONS; iteration++) {
            boolean changed = false;
            for (int i = 0; i < n; i++) {
                int bestLabel = 0;
                double bestDistance = Double.MAX_VALUE;
                for (int c = 0; c < k; c++) {
                    double distance = squaredDistance(points[i], centroids[c]);
                    if (distance < bestDistance - 1e-15d) {
                        bestDistance = distance;
                        bestLabel = c;
                    }
                }
                if (labels[i] != bestLabel) {
                    labels[i] = bestLabel;
                    changed = true;
                }
            }
            for (int c = 0; c < k; c++) {
                counts[c] = 0;
                Arrays.fill(sums[c], 0.0d);
            }
            for (int i = 0; i < n; i++) {
                int label = labels[i];
                counts[label]++;
                for (int d = 0; d < dims; d++) {
                    sums[label][d] += points[i][d];
                }
            }
            for (int c = 0; c < k; c++) {
                if (counts[c] > 0) {
                    for (int d = 0; d < dims; d++) {
                        centroids[c][d] = sums[c][d] / counts[c];
                    }
                } else {
                    int farthest = 0;
                    double farthestDistance = -1.0d;
                    for (int i = 0; i < n; i++) {
                        double distance = squaredDistance(points[i], centroids[labels[i]]);
                        if (distance > farthestDistance + EPS) {
                            farthestDistance = distance;
                            farthest = i;
                        }
                    }
                    centroids[c] = points[farthest].clone();
                    changed = true;
                }
            }
            inertia = 0.0d;
            for (int i = 0; i < n; i++) {
                inertia += squaredDistance(points[i], centroids[labels[i]]);
            }
            if (!changed) {
                break;
            }
        }
        double finalInertia = 0.0d;
        int[] finalLabels = new int[n];
        for (int i = 0; i < n; i++) {
            int bestLabel = 0;
            double bestDistance = Double.MAX_VALUE;
            for (int c = 0; c < k; c++) {
                double distance = squaredDistance(points[i], centroids[c]);
                if (distance < bestDistance - 1e-15d) {
                    bestDistance = distance;
                    bestLabel = c;
                }
            }
            finalLabels[i] = bestLabel;
            finalInertia += bestDistance;
        }
        return new KMeansResult(finalLabels, centroids, finalInertia);
    }

    private static boolean wellSeparated(double[][] centroids) {
        for (int i = 0; i < centroids.length; i++) {
            for (int j = i + 1; j < centroids.length; j++) {
                if (Math.sqrt(squaredDistance(centroids[i], centroids[j]))
                        < MIN_CLUSTER_SEPARATION) {
                    return false;
                }
            }
        }
        return true;
    }

    private static double squaredDistance(double[] a, double[] b) {
        double sum = 0.0d;
        for (int i = 0; i < a.length; i++) {
            double delta = a[i] - b[i];
            sum += delta * delta;
        }
        return sum;
    }

    private static Features computeFeatures(float[] pcm, int sampleRate, int frameLen, int hop,
                                            int nFrames) {
        int fftSize = nextPowerOfTwo(frameLen);
        int bins = fftSize / 2 + 1;
        double[] window = hann(frameLen);
        double[][] melWeights = melFilterBank(fftSize, sampleRate, MEL_BANDS);
        double[][] dct = dctMatrix(MFCC_COUNT, MEL_BANDS);
        double[] re = new double[fftSize];
        double[] im = new double[fftSize];
        double[] magnitude = new double[bins];
        double[] previousMagnitude = new double[bins];
        double[] logMel = new double[MEL_BANDS];
        Features features = new Features(nFrames);
        for (int frame = 0; frame < nFrames; frame++) {
            int start = frame * hop;
            double sumSquares = 0.0d;
            int crossings = 0;
            boolean previousPositive = false;
            for (int i = 0; i < frameLen; i++) {
                double x = pcm[start + i];
                if (Double.isNaN(x) || Double.isInfinite(x)) {
                    x = 0.0d;
                }
                sumSquares += x * x;
                boolean positive = x >= 0.0d;
                if (i > 0 && positive != previousPositive) {
                    crossings++;
                }
                previousPositive = positive;
                re[i] = x * window[i];
            }
            for (int i = frameLen; i < fftSize; i++) {
                re[i] = 0.0d;
            }
            Arrays.fill(im, 0.0d);
            fft(re, im);

            double magnitudeSum = 0.0d;
            double weightedFrequency = 0.0d;
            double flux = 0.0d;
            double previousSum = 0.0d;
            for (int b = 0; b < bins; b++) {
                double real = re[b];
                double imaginary = im[b];
                double value = Math.sqrt(real * real + imaginary * imaginary);
                magnitude[b] = value;
                magnitudeSum += value;
                weightedFrequency += value * ((double) b * sampleRate / fftSize);
                if (value > previousMagnitude[b]) {
                    flux += value - previousMagnitude[b];
                }
                previousSum += previousMagnitude[b];
            }
            double nyquist = sampleRate / 2.0d;
            double centroid = magnitudeSum > EPS && nyquist > 0.0d
                    ? weightedFrequency / magnitudeSum / nyquist : 0.0d;
            if (centroid < 0.0d) {
                centroid = 0.0d;
            } else if (centroid > 1.0d) {
                centroid = 1.0d;
            }
            double normalisedFlux = magnitudeSum + previousSum > EPS
                    ? flux / (magnitudeSum + previousSum) : 0.0d;
            if (normalisedFlux > 1.0d) {
                normalisedFlux = 1.0d;
            }
            features.db[frame] = 10.0d * Math.log10(sumSquares / frameLen + 1e-12d);
            features.zcr[frame] = frameLen > 1
                    ? crossings / (double) (frameLen - 1) : 0.0d;
            features.centroid[frame] = centroid;
            features.flux[frame] = normalisedFlux;

            for (int band = 0; band < MEL_BANDS; band++) {
                double energy = 0.0d;
                double[] weights = melWeights[band];
                for (int b = 0; b < bins; b++) {
                    double weight = weights[b];
                    if (weight > 0.0d) {
                        energy += magnitude[b] * magnitude[b] * weight;
                    }
                }
                logMel[band] = Math.log(energy + 1e-10d);
            }
            for (int c = 0; c < MFCC_COUNT; c++) {
                double sum = 0.0d;
                double[] basis = dct[c];
                for (int band = 0; band < MEL_BANDS; band++) {
                    sum += logMel[band] * basis[band];
                }
                features.mfcc[frame][c] = sum;
            }
            System.arraycopy(magnitude, 0, previousMagnitude, 0, bins);
        }
        return features;
    }

    private static double[] hann(int length) {
        double[] window = new double[length];
        if (length == 1) {
            window[0] = 1.0d;
            return window;
        }
        double scale = 2.0d * Math.PI / (length - 1);
        for (int i = 0; i < length; i++) {
            window[i] = 0.5d - 0.5d * Math.cos(scale * i);
        }
        return window;
    }

    private static int nextPowerOfTwo(int value) {
        int size = 1;
        while (size < value) {
            size <<= 1;
        }
        return size;
    }

    /** In-place iterative radix-2 Cooley–Tukey FFT; {@code re.length} must be a power of two. */
    private static void fft(double[] re, double[] im) {
        int n = re.length;
        for (int i = 1, j = 0; i < n; i++) {
            int bit = n >> 1;
            while ((j & bit) != 0) {
                j ^= bit;
                bit >>= 1;
            }
            j ^= bit;
            if (i < j) {
                double tmpRe = re[i];
                re[i] = re[j];
                re[j] = tmpRe;
                double tmpIm = im[i];
                im[i] = im[j];
                im[j] = tmpIm;
            }
        }
        for (int length = 2; length <= n; length <<= 1) {
            double angle = -2.0d * Math.PI / length;
            double stepRe = Math.cos(angle);
            double stepIm = Math.sin(angle);
            int half = length >> 1;
            for (int offset = 0; offset < n; offset += length) {
                double curRe = 1.0d;
                double curIm = 0.0d;
                for (int j = 0; j < half; j++) {
                    int a = offset + j;
                    int b = offset + j + half;
                    double vRe = re[b] * curRe - im[b] * curIm;
                    double vIm = re[b] * curIm + im[b] * curRe;
                    double uRe = re[a];
                    double uIm = im[a];
                    re[a] = uRe + vRe;
                    im[a] = uIm + vIm;
                    re[b] = uRe - vRe;
                    im[b] = uIm - vIm;
                    double nextRe = curRe * stepRe - curIm * stepIm;
                    curIm = curRe * stepIm + curIm * stepRe;
                    curRe = nextRe;
                }
            }
        }
    }

    private static double[][] melFilterBank(int fftSize, int sampleRate, int bands) {
        int bins = fftSize / 2 + 1;
        double maxMel = hzToMel(sampleRate / 2.0d);
        double[] points = new double[bands + 2];
        for (int i = 0; i < points.length; i++) {
            points[i] = melToHz(maxMel * i / (bands + 1));
        }
        double[][] weights = new double[bands][bins];
        for (int band = 0; band < bands; band++) {
            double left = points[band];
            double center = points[band + 1];
            double right = points[band + 2];
            double leftWidth = Math.max(1e-9d, center - left);
            double rightWidth = Math.max(1e-9d, right - center);
            for (int bin = 0; bin < bins; bin++) {
                double frequency = (double) bin * sampleRate / fftSize;
                if (frequency <= left || frequency >= right) {
                    continue;
                }
                double weight = frequency <= center
                        ? (frequency - left) / leftWidth
                        : (right - frequency) / rightWidth;
                if (weight > 0.0d) {
                    weights[band][bin] = weight;
                }
            }
        }
        return weights;
    }

    private static double hzToMel(double hz) {
        return 2595.0d * Math.log10(1.0d + hz / 700.0d);
    }

    private static double melToHz(double mel) {
        return 700.0d * (Math.pow(10.0d, mel / 2595.0d) - 1.0d);
    }

    private static double[][] dctMatrix(int count, int bands) {
        double[][] matrix = new double[count][bands];
        for (int c = 0; c < count; c++) {
            for (int b = 0; b < bands; b++) {
                matrix[c][b] = Math.cos(Math.PI * c * (b + 0.5d) / bands);
            }
        }
        return matrix;
    }

    private static final class Features {
        final double[] db;
        final double[] zcr;
        final double[] centroid;
        final double[] flux;
        final double[][] mfcc;

        Features(int frames) {
            db = new double[frames];
            zcr = new double[frames];
            centroid = new double[frames];
            flux = new double[frames];
            mfcc = new double[frames][MFCC_COUNT];
        }
    }

    private static final class RawSegment {
        int startFrame;
        int endFrame;
        long startMs;
        long endMs;
        int speaker;
        float confidence;
        float energy;
    }

    private static final class KMeansResult {
        final int[] labels;
        final double[][] centroids;
        final double inertia;

        KMeansResult(int[] labels, double[][] centroids, double inertia) {
            this.labels = labels;
            this.centroids = centroids;
            this.inertia = inertia;
        }
    }
}
