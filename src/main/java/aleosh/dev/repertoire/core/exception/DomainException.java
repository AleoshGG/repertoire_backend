package aleosh.dev.repertoire.core.exception;

import org.springframework.http.HttpStatus;

public abstract class DomainException extends RuntimeException {

    private final HttpStatus status;
    private final String errorCode;

    protected DomainException(String message) {
        this(message, HttpStatus.BAD_REQUEST, "DOMAIN_ERROR");
    }

    protected DomainException(String message, HttpStatus status) {
        this(message, status, "DOMAIN_ERROR");
    }

    protected DomainException(String message, HttpStatus status, String errorCode) {
        super(message);
        this.status = status;
        this.errorCode = errorCode;
    }

    protected DomainException(String message, HttpStatus status, String errorCode, Throwable cause) {
        super(message, cause);
        this.status = status;
        this.errorCode = errorCode;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
