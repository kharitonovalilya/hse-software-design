package vyshbuild.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.*;

import java.util.regex.Pattern;

@Getter
@EqualsAndHashCode
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Embeddable
public class Artifact {
    private static final Pattern SHA_256_HEX = Pattern.compile("[0-9a-fA-F]{64}");

    @Column(name = "storage_key", nullable = false)
    private String storageKey;

    @Column(name = "original_filename", nullable = false)
    private String originalFilename;

    @Column(name = "size", nullable = false)
    private long size;

    @Column(name = "checksum", nullable = false, length = 64)
    private String checksum;

    public Artifact(String storageKey, String originalFilename, long size, String checksum) {
        if (storageKey == null || storageKey.isBlank()) {
            throw new IllegalArgumentException("storageKey must not be blank");
        }
        if (originalFilename == null || originalFilename.isBlank()) {
            throw new IllegalArgumentException("originalFilename must not be blank");
        }
        if (size < 0) {
            throw new IllegalArgumentException("size must be non-negative");
        }
        if (checksum == null || !SHA_256_HEX.matcher(checksum).matches()) {
            throw new IllegalArgumentException("checksum must contain exactly 64 hexadecimal characters");
        }

        this.storageKey = storageKey;
        this.originalFilename = originalFilename;
        this.size = size;
        this.checksum = checksum;
    }
}
