package edu.stusystem.common;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.security.access.AccessDeniedException;
import java.time.Instant;
import java.util.Map;

@RestControllerAdvice
public class ApiErrors {
    @ExceptionHandler(ApiException.class) ResponseEntity<?> known(ApiException e) {
        return ResponseEntity.status(e.status()).body(Map.of("success", false, "code", e.code(), "message", e.getMessage(), "timestamp", Instant.now().toString()));
    }
    @ExceptionHandler(MethodArgumentNotValidException.class) ResponseEntity<?> invalid(MethodArgumentNotValidException e) {
        return invalidRequest();
    }
    @ExceptionHandler({MissingServletRequestParameterException.class, MethodArgumentTypeMismatchException.class,
            HttpMessageNotReadableException.class})
    ResponseEntity<?> malformedRequest(Exception e) {
        return invalidRequest();
    }
    private ResponseEntity<?> invalidRequest() {
        return ResponseEntity.badRequest().body(Map.of("success", false, "code", "VALIDATION_ERROR", "message", "请求参数不符合要求", "timestamp", Instant.now().toString()));
    }
    @ExceptionHandler(NoResourceFoundException.class) ResponseEntity<?> missingResource(NoResourceFoundException e) {
        return ResponseEntity.status(404).body(Map.of("success", false, "code", "NOT_FOUND", "message", "资源不存在", "timestamp", Instant.now().toString()));
    }
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    ResponseEntity<?> unsupportedMethod(HttpRequestMethodNotSupportedException e) {
        return ResponseEntity.status(405).body(Map.of("success", false, "code", "METHOD_NOT_ALLOWED", "message", "请求方法不受支持", "timestamp", Instant.now().toString()));
    }
    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    ResponseEntity<?> unsupportedMediaType(HttpMediaTypeNotSupportedException e) {
        return ResponseEntity.status(415).body(Map.of("success", false, "code", "UNSUPPORTED_MEDIA_TYPE", "message", "请求内容类型不受支持", "timestamp", Instant.now().toString()));
    }
    @ExceptionHandler(AccessDeniedException.class) ResponseEntity<?> forbidden(AccessDeniedException e) {
        return ResponseEntity.status(403).body(Map.of("success", false, "code", "FORBIDDEN", "message", "无权执行此操作", "timestamp", Instant.now().toString()));
    }
    @ExceptionHandler(MaxUploadSizeExceededException.class) ResponseEntity<?> uploadTooLarge(MaxUploadSizeExceededException e) {
        return ResponseEntity.status(413).body(Map.of("success", false, "code", "FILE_TOO_LARGE", "message", "上传文件超过大小限制", "timestamp", Instant.now().toString()));
    }
    @ExceptionHandler(Exception.class) ResponseEntity<?> unknown(Exception e) {
        return ResponseEntity.internalServerError().body(Map.of("success", false, "code", "INTERNAL_ERROR", "message", "服务暂时不可用", "timestamp", Instant.now().toString()));
    }
}
