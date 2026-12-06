package vyshbuild.dto;

public record CheckResultResponse(String code, String status, boolean required, String message) {
}
