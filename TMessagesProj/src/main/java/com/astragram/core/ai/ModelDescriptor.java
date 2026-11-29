package com.astragram.core.ai;

/**
 * Immutable description of one downloadable model file.
 *
 * <p>{@code priority} is a preference rank inside a {@link ModelKind}: <b>smaller is better</b>, so
 * {@code 10} marks the recommended quality tier and larger numbers mark cheaper fallbacks. The
 * catalog uses it in {@link AstraModelCatalog#recommended(ModelKind, long)} to pick the best model
 * that still fits the device RAM.</p>
 */
public final class ModelDescriptor {

    /** Stable identifier, also the manifest key, e.g. {@code whisper-tiny-int8}. */
    public final String id;
    /** Human-readable name shown in the model manager. */
    public final String name;
    /** Kind of the model, see {@link ModelKind}. */
    public final ModelKind kind;
    /** HTTPS download URL under {@code https://models.astragram.app/...}. */
    public final String url;
    /** Lowercase hex SHA-256 of the file, 64 characters. */
    public final String sha256;
    /** SPDX-like license identifier (MIT, Apache-2.0, CC-BY-4.0, ...). */
    public final String license;
    /** File name on disk, no directories. */
    public final String fileName;
    /** File size in bytes. */
    public final long sizeBytes;
    /** Minimum device RAM in megabytes needed to run the model comfortably. */
    public final int minRamMb;
    /** Quantisation label, e.g. {@code int8}, {@code fp32}, {@code lstm-int8}. */
    public final String quantization;
    /** Preference rank inside the kind; smaller is better. */
    public final int priority;

    public ModelDescriptor(String id, String name, ModelKind kind, String url, String sha256,
                           String license, String fileName, long sizeBytes, int minRamMb,
                           String quantization, int priority) {
        this.id = id == null ? "" : id;
        this.name = name == null ? "" : name;
        this.kind = kind;
        this.url = url == null ? "" : url;
        this.sha256 = sha256 == null ? "" : sha256;
        this.license = license == null ? "" : license;
        this.fileName = fileName == null ? "" : fileName;
        this.sizeBytes = sizeBytes;
        this.minRamMb = minRamMb;
        this.quantization = quantization == null ? "" : quantization;
        this.priority = priority;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof ModelDescriptor)) {
            return false;
        }
        ModelDescriptor o = (ModelDescriptor) other;
        return sizeBytes == o.sizeBytes
                && minRamMb == o.minRamMb
                && priority == o.priority
                && id.equals(o.id)
                && name.equals(o.name)
                && kind == o.kind
                && url.equals(o.url)
                && sha256.equals(o.sha256)
                && license.equals(o.license)
                && fileName.equals(o.fileName)
                && quantization.equals(o.quantization);
    }

    @Override
    public int hashCode() {
        int result = id.hashCode();
        result = 31 * result + name.hashCode();
        result = 31 * result + (kind == null ? 0 : kind.hashCode());
        result = 31 * result + url.hashCode();
        result = 31 * result + sha256.hashCode();
        result = 31 * result + license.hashCode();
        result = 31 * result + fileName.hashCode();
        result = 31 * result + (int) (sizeBytes ^ (sizeBytes >>> 32));
        result = 31 * result + minRamMb;
        result = 31 * result + quantization.hashCode();
        result = 31 * result + priority;
        return result;
    }

    @Override
    public String toString() {
        return "ModelDescriptor{" + id + ", kind=" + kind + ", size=" + sizeBytes
                + " B, ram=" + minRamMb + " MB, license=" + license + ", priority=" + priority + '}';
    }
}
