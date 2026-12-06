package vyshbuild.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import lombok.AccessLevel;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.Objects;

@Getter
@EqualsAndHashCode
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Embeddable
public class CheckResult {
    @Enumerated(EnumType.STRING)
    @Column(name = "code", nullable = false, length = 64)
    private CheckCode code;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private CheckStatus status;

    @Column(name = "required", nullable = false)
    private boolean required;

    @Column(name = "message", nullable = false, columnDefinition = "text")
    private String message;

    public CheckResult(CheckCode code, CheckStatus status, boolean required, String message) {
        this.code = Objects.requireNonNull(code, "code");
        this.status = Objects.requireNonNull(status, "status");
        this.required = required;
        this.message = Objects.requireNonNull(message, "message");
        if (message.isBlank()) {
            throw new IllegalArgumentException("message must not be blank");
        }
    }
}
