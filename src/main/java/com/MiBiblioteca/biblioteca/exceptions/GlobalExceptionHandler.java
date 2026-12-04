package com.MiBiblioteca.biblioteca.exceptions;

import java.util.LinkedHashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.lang.Nullable;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * Traduce excepciones a {@link ApiError}. Distingue:
 *  - 400 validación (con errores por campo) / cuerpo ilegible
 *  - 403 el perfil activo no puede hacerlo (ej.: editar el comentario de otro)
 *  - 404 recurso inexistente (solo NotFoundException o ruta inexistente)
 *  - 409 conflicto con los datos
 *  - 5xx errores del análisis de foto (recuperables, con mensaje para la persona)
 *  - 500 cualquier otro error: se loguea con stack trace y NO se disfraza de 404.
 *
 * Extiende ResponseEntityExceptionHandler para que las excepciones estándar de
 * Spring MVC (405, 415, 413, parte multipart faltante...) mantengan su status
 * correcto y salgan con el mismo formato.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(NotFoundException.class)
    public ResponseEntity<ApiError> handleNotFound(NotFoundException ex) {
        return build(HttpStatus.NOT_FOUND, "NO_ENCONTRADO", ex.getMessage(), null);
    }

    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<ApiError> handleConflict(ConflictException ex) {
        return build(HttpStatus.CONFLICT, "CONFLICTO", ex.getMessage(), null);
    }

    @ExceptionHandler(ProhibidoException.class)
    public ResponseEntity<ApiError> handleProhibido(ProhibidoException ex) {
        return build(HttpStatus.FORBIDDEN, "NO_PERMITIDO", ex.getMessage(), null);
    }

    @ExceptionHandler(InvalidRequestException.class)
    public ResponseEntity<ApiError> handleInvalid(InvalidRequestException ex) {
        return build(HttpStatus.BAD_REQUEST, "VALIDACION", "Hay datos para revisar", ex.getFieldErrors());
    }

    @ExceptionHandler(PerfilException.class)
    public ResponseEntity<ApiError> handlePerfil(PerfilException ex) {
        return build(ex.getStatus(), ex.getCode(), ex.getMessage(), null);
    }

    /** Dos cambios al mismo libro a la vez: el segundo se rechaza y el frontend recarga. */
    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ResponseEntity<ApiError> handleOptimisticLock(OptimisticLockingFailureException ex) {
        return build(HttpStatus.CONFLICT, "CONFLICTO",
                "Alguien cambió este libro al mismo tiempo. Mirá cómo quedó y volvé a intentar.", null);
    }

    @ExceptionHandler(PessimisticLockingFailureException.class)
    public ResponseEntity<ApiError> handlePessimisticLock(PessimisticLockingFailureException ex) {
        log.warn("Bloqueo no obtenido: {}", ex.getMostSpecificCause().getMessage());
        return build(HttpStatus.CONFLICT, "CONFLICTO",
                "Alguien está cambiando este libro en este momento. Volvé a intentar en unos segundos.", null);
    }

    @ExceptionHandler(AnalisisFotoException.class)
    public ResponseEntity<ApiError> handleFoto(AnalisisFotoException ex) {
        return build(ex.getStatus(), ex.getCode(), ex.getMessage(), null);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiError> handleIntegrity(DataIntegrityViolationException ex) {
        log.warn("Violación de integridad: {}", ex.getMostSpecificCause().getMessage());
        return build(HttpStatus.CONFLICT, "CONFLICTO",
                "La operación no se puede completar porque hay datos relacionados.", null);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiError> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return build(HttpStatus.BAD_REQUEST, "PARAMETRO_INVALIDO",
                "El parámetro '" + ex.getName() + "' tiene un valor inválido", null);
    }

    /** Último recurso: error interno real. Nunca se convierte en 404. */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleUnexpected(Exception ex, WebRequest request) {
        String ruta = request instanceof ServletWebRequest swr
                ? swr.getRequest().getMethod() + " " + swr.getRequest().getRequestURI()
                : "?";
        log.error("Error no controlado en {}", ruta, ex);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, "ERROR_INTERNO",
                "Ocurrió un error inesperado en el servidor. Probá de nuevo en unos segundos.", null);
    }

    // ── Excepciones estándar de Spring MVC ────────────────────────────────────

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        Map<String, String> errores = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors()
                .forEach(e -> errores.putIfAbsent(e.getField(), e.getDefaultMessage()));
        ex.getBindingResult().getGlobalErrors()
                .forEach(e -> errores.putIfAbsent(e.getObjectName(), e.getDefaultMessage()));
        return new ResponseEntity<>(
                new ApiError(400, "VALIDACION", "Hay datos para revisar", errores), headers, HttpStatus.BAD_REQUEST);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        // Ej.: sexo "X" → el @JsonCreator de Sexo lanza un mensaje claro
        Throwable causa = ex.getMostSpecificCause();
        String mensaje = causa instanceof IllegalArgumentException && causa.getMessage() != null
                ? causa.getMessage()
                : "El cuerpo de la petición es inválido";
        return new ResponseEntity<>(ApiError.of(400, "CUERPO_INVALIDO", mensaje), headers, HttpStatus.BAD_REQUEST);
    }

    @Override
    protected ResponseEntity<Object> handleMaxUploadSizeExceededException(
            MaxUploadSizeExceededException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return new ResponseEntity<>(
                ApiError.of(413, "FOTO_DEMASIADO_GRANDE", "La foto es demasiado grande. Probá con una de menor tamaño."),
                headers, HttpStatus.PAYLOAD_TOO_LARGE);
    }

    @Override
    protected ResponseEntity<Object> handleNoResourceFoundException(
            NoResourceFoundException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return new ResponseEntity<>(ApiError.of(404, "NO_ENCONTRADO", "Ruta inexistente"), headers, HttpStatus.NOT_FOUND);
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception ex, @Nullable Object body, HttpHeaders headers, HttpStatusCode statusCode, WebRequest request) {
        if (body instanceof ApiError) {
            return super.handleExceptionInternal(ex, body, headers, statusCode, request);
        }
        String code = statusCode.is4xxClientError() ? "PETICION_INVALIDA" : "ERROR_INTERNO";
        String mensaje = statusCode.is4xxClientError()
                ? ex.getMessage()
                : "Ocurrió un error inesperado en el servidor.";
        if (statusCode.is5xxServerError()) {
            log.error("Error del framework", ex);
        }
        return super.handleExceptionInternal(
                ex, ApiError.of(statusCode.value(), code, mensaje), headers, statusCode, request);
    }

    private ResponseEntity<ApiError> build(HttpStatusCode status, String code, String message, Map<String, String> fieldErrors) {
        return ResponseEntity.status(status).body(new ApiError(status.value(), code, message, fieldErrors));
    }
}
