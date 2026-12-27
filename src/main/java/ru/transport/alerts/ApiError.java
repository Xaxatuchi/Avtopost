package ru.transport.alerts;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import java.util.Map;

class ApiError extends RuntimeException {
    final int status;
    ApiError(int status, String message) { super(message); this.status = status; }
    static ApiError bad(String text) { return new ApiError(400, text); }
    static ApiError missing(String text) { return new ApiError(404, text); }
    static ApiError conflict(String text) { return new ApiError(409, text); }
}

@RestControllerAdvice
class Errors {
    @ExceptionHandler(ApiError.class)
    ResponseEntity<?> handle(ApiError error) {
        return ResponseEntity.status(error.status).body(Map.of("error",error.getMessage()));
    }
    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<?> invalid() {
        return ResponseEntity.badRequest().body(Map.of("error","Проверьте JSON, номера и формат даты."));
    }
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ResponseEntity<?> tooLarge() {
        return ResponseEntity.status(413).body(Map.of("error","Допускается до 20 МБ на файл и до 45 МБ на запрос."));
    }
}
