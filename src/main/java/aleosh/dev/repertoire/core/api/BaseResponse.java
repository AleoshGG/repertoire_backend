package aleosh.dev.repertoire.core.api;

import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.net.URI;

public record BaseResponse<T>(
        boolean success,
        @Nullable T data,
        String message,
        int status
) {

    public static <T> ResponseEntity<BaseResponse<T>> ok(@Nullable T data, String message) {
        return of(HttpStatus.OK, data, message);
    }

    public static ResponseEntity<BaseResponse<Void>> ok(String message) {
        return of(HttpStatus.OK, null, message);
    }

    public static <T> ResponseEntity<BaseResponse<T>> created(@Nullable T data, String message) {
        return of(HttpStatus.CREATED, data, message);
    }

    public static <T> ResponseEntity<BaseResponse<T>> created(URI location, @Nullable T data, String message) {
        BaseResponse<T> body = new BaseResponse<>(true, data, message, HttpStatus.CREATED.value());
        return ResponseEntity.created(location).body(body);
    }

    public static <T> ResponseEntity<BaseResponse<T>> of(HttpStatus status, @Nullable T data, String message) {
        BaseResponse<T> body = new BaseResponse<>(true, data, message, status.value());
        return ResponseEntity.status(status).body(body);
    }
}
