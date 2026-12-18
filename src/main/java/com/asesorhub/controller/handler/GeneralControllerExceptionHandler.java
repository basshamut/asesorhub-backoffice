package com.asesorhub.controller.handler;

import com.asesorhub.controller.handler.json.HttpErrorInfoJson;
import com.asesorhub.exception.ServiceException;
import com.asesorhub.exception.TooManyLoginAttemptsException;
import com.asesorhub.utils.FormatUtils;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Arrays;

@RestControllerAdvice
@Slf4j
public class GeneralControllerExceptionHandler {

    @ExceptionHandler(value = {TooManyLoginAttemptsException.class})
    @ResponseBody
    public ResponseEntity<HttpErrorInfoJson> handleTooManyLoginAttempts(TooManyLoginAttemptsException exception, HttpServletRequest request) {
        HttpErrorInfoJson httpErrorInfoJson = FormatUtils.httpErrorInfoFormatted(HttpStatus.TOO_MANY_REQUESTS, request, exception);
        log.warn(httpErrorInfoJson.toString());
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(exception.getRetryAfterSeconds()))
                .body(httpErrorInfoJson);
    }

    @ExceptionHandler(value = {AuthenticationException.class})
    @ResponseBody
    public ResponseEntity<HttpErrorInfoJson> handleAuthenticationException(AuthenticationException exception, HttpServletRequest request) {
        HttpErrorInfoJson httpErrorInfoJson = FormatUtils.httpErrorInfoFormatted(HttpStatus.UNAUTHORIZED, request, exception);
        log.warn(httpErrorInfoJson.toString());
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(httpErrorInfoJson);
    }

    @ExceptionHandler(value = {ServiceException.class})
    @ResponseBody
    public ResponseEntity<HttpErrorInfoJson> handleServiceException(ServiceException serviceException, HttpServletRequest request) {
        HttpStatus status = switch (serviceException.getCode()) {
            case 400 -> HttpStatus.BAD_REQUEST;
            case 401 -> HttpStatus.UNAUTHORIZED;
            case 403 -> HttpStatus.FORBIDDEN;
            case 404 -> HttpStatus.NOT_FOUND;
            case 429 -> HttpStatus.TOO_MANY_REQUESTS;
            default -> HttpStatus.INTERNAL_SERVER_ERROR;
        };

        HttpErrorInfoJson httpErrorInfoJson = FormatUtils.httpErrorInfoFormatted(status, request, serviceException);
        log.error(httpErrorInfoJson.toString());
        log.error(Arrays.toString(serviceException.getStackTrace()));
        return new ResponseEntity<>(httpErrorInfoJson, status);
    }

    @ExceptionHandler(value = {Exception.class})
    @ResponseBody
    public ResponseEntity<HttpErrorInfoJson> handleException(Exception exception, HttpServletRequest request) {
        HttpErrorInfoJson httpErrorInfoJson = FormatUtils.httpErrorInfoFormatted(HttpStatus.INTERNAL_SERVER_ERROR, request, exception);
        log.error(httpErrorInfoJson.toString());
        log.error(Arrays.toString(exception.getStackTrace()));
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(httpErrorInfoJson);
    }

}
