package aleosh.dev.repertoire.core.exception;

import aleosh.dev.repertoire.core.api.ApiProblemFactory;
import jakarta.servlet.http.HttpServletRequest;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.List;
import java.util.Locale;

@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(DomainException.class)
    public ProblemDetail handleDomainException(DomainException ex, HttpServletRequest request) {
        return ApiProblemFactory.create(
                ex.getStatus(),
                ex.getErrorCode(),
                ex.getStatus().getReasonPhrase(),
                ex.getMessage(),
                request.getRequestURI()
        );
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleDataIntegrityViolation(DataIntegrityViolationException ex, HttpServletRequest request) {
        String causeMessage = ex.getMostSpecificCause() != null ? ex.getMostSpecificCause().getMessage() : ex.getMessage();
        log.warn("Data integrity violation on {}: {}", request.getRequestURI(), causeMessage);

        ConstraintMapping mapping = resolveConstraintMapping(causeMessage);
        return ApiProblemFactory.create(
                HttpStatus.CONFLICT,
                mapping.code(),
                "Data Integrity Conflict",
                mapping.message(),
                request.getRequestURI()
        );
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ProblemDetail handleTypeMismatch(MethodArgumentTypeMismatchException ex, HttpServletRequest request) {
        String detail = "El parámetro '" + ex.getName() + "' tiene un formato inválido.";
        return ApiProblemFactory.create(
                HttpStatus.BAD_REQUEST,
                "INVALID_PARAMETER",
                "Invalid Parameter",
                detail,
                request.getRequestURI()
        );
    }

    @ExceptionHandler(AuthenticationException.class)
    public ProblemDetail handleAuthenticationException(AuthenticationException ex, HttpServletRequest request) {
        log.debug("Authentication failed on {}: {}", request.getRequestURI(), ex.getMessage());
        return ApiProblemFactory.create(
                HttpStatus.UNAUTHORIZED,
                "UNAUTHORIZED",
                "Unauthorized",
                "Autenticación requerida o token inválido.",
                request.getRequestURI()
        );
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ProblemDetail handleAccessDeniedException(AccessDeniedException ex, HttpServletRequest request) {
        log.debug("Access denied on {}: {}", request.getRequestURI(), ex.getMessage());
        return ApiProblemFactory.create(
                HttpStatus.FORBIDDEN,
                "FORBIDDEN",
                "Forbidden",
                "No tienes permisos para realizar esta acción.",
                request.getRequestURI()
        );
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpectedException(Exception ex, HttpServletRequest request) {
        log.error("Unhandled exception on {}", request.getRequestURI(), ex);
        return ApiProblemFactory.create(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "INTERNAL_SERVER_ERROR",
                "Internal Server Error",
                "Ocurrió un error interno inesperado.",
                request.getRequestURI()
        );
    }

    @Override
    protected @Nullable ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request
    ) {
        List<String> errors = ex.getBindingResult().getAllErrors().stream()
                .map(error -> {
                    if (error instanceof FieldError fieldError) {
                        return fieldError.getField() + ": " + fieldError.getDefaultMessage();
                    }
                    return error.getObjectName() + ": " + error.getDefaultMessage();
                })
                .toList();

        ProblemDetail problem = ApiProblemFactory.create(
                HttpStatus.BAD_REQUEST,
                "VALIDATION_ERROR",
                "Validation Error",
                "Los datos enviados no son válidos.",
                extractPath(request),
                errors
        );
        return createResponseEntity(problem, headers, HttpStatus.BAD_REQUEST, request);
    }

    @Override
    protected @Nullable ResponseEntity<Object> handleHandlerMethodValidationException(
            HandlerMethodValidationException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request
    ) {
        List<String> errors = ex.getParameterValidationResults().stream()
                .flatMap(result -> result.getResolvableErrors().stream()
                        .map(error -> {
                            String paramName = result.getMethodParameter().getParameterName();
                            String prefix = paramName != null ? paramName + ": " : "";
                            return prefix + error.getDefaultMessage();
                        }))
                .toList();

        ProblemDetail problem = ApiProblemFactory.create(
                HttpStatus.BAD_REQUEST,
                "VALIDATION_ERROR",
                "Validation Error",
                "Los parámetros de la petición no son válidos.",
                extractPath(request),
                errors
        );
        return createResponseEntity(problem, headers, HttpStatus.BAD_REQUEST, request);
    }

    @Override
    protected @Nullable ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request
    ) {
        log.debug("Malformed request body on {}: {}", extractPath(request), ex.getMessage());
        ProblemDetail problem = ApiProblemFactory.create(
                HttpStatus.BAD_REQUEST,
                "MALFORMED_REQUEST",
                "Malformed Request",
                "El cuerpo de la petición no es válido o tiene un formato incorrecto.",
                extractPath(request)
        );
        return createResponseEntity(problem, headers, HttpStatus.BAD_REQUEST, request);
    }

    @Override
    protected @Nullable ResponseEntity<Object> handleNoResourceFoundException(
            NoResourceFoundException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request
    ) {
        ProblemDetail problem = ApiProblemFactory.create(
                HttpStatus.NOT_FOUND,
                "ENDPOINT_NOT_FOUND",
                "Not Found",
                "El recurso solicitado no existe.",
                extractPath(request)
        );
        return createResponseEntity(problem, headers, HttpStatus.NOT_FOUND, request);
    }

    private @Nullable String extractPath(WebRequest request) {
        if (request instanceof ServletWebRequest servletWebRequest) {
            return servletWebRequest.getRequest().getRequestURI();
        }
        return null;
    }

    private ConstraintMapping resolveConstraintMapping(@Nullable String rawMessage) {
        if (rawMessage == null) {
            return ConstraintMapping.DEFAULT;
        }
        String normalized = rawMessage.toLowerCase(Locale.ROOT);
        if (normalized.contains("uq_groups_invite_code")) {
            return new ConstraintMapping("INVITE_CODE_CONFLICT", "El código de invitación ya está en uso.");
        }
        if (normalized.contains("users_user_tag_key")) {
            return new ConstraintMapping("USER_TAG_CONFLICT", "El tag de usuario ya está registrado.");
        }
        if (normalized.contains("uq_fcm_tokens_token_active")) {
            return new ConstraintMapping("FCM_TOKEN_CONFLICT", "El token de notificaciones ya está registrado.");
        }
        if (normalized.contains("refresh_tokens_token_hash_key")) {
            return new ConstraintMapping("REFRESH_TOKEN_CONFLICT", "El refresh token ya existe.");
        }
        if (normalized.contains("uq_schemas_weekly_per_group")) {
            return new ConstraintMapping("WEEKLY_SCHEMA_CONFLICT", "El grupo ya cuenta con un esquema semanal activo.");
        }
        if (normalized.contains("uq_schema_songs_order")) {
            return new ConstraintMapping("SCHEMA_SONG_POSITION_CONFLICT", "Ya existe un canto asignado en esa posición del esquema.");
        }
        if (normalized.contains("schema_songs_song_id_fkey")) {
            return new ConstraintMapping("SONG_IN_USE", "No se puede eliminar el canto porque está referenciado en uno o más esquemas.");
        }
        if (normalized.contains("schema_songs integrity violation")) {
            return new ConstraintMapping("CROSS_GROUP_SONG_FORBIDDEN", "El canto debe pertenecer al mismo grupo que el esquema.");
        }
        if (normalized.contains("chk_users_group_role")) {
            return new ConstraintMapping("INVALID_USER_GROUP_ROLE", "El rol de usuario solo puede definirse cuando pertenece a un grupo.");
        }
        return ConstraintMapping.DEFAULT;
    }

    private record ConstraintMapping(String code, String message) {
        private static final ConstraintMapping DEFAULT =
                new ConstraintMapping("DATA_INTEGRITY_VIOLATION", "Error de integridad de datos. Verifica que no existan registros duplicados o referencias inválidas.");
    }
}
