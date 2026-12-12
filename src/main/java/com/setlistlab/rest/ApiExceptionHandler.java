package com.setlistlab.rest;

import com.setlistlab.messaging.InvalidInputException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.ErrorResponse;

@RestControllerAdvice
public class ApiExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);
    @ExceptionHandler(InvalidInputException.class)
    ResponseEntity<ApiError> invalid(InvalidInputException error) {
        return ResponseEntity.badRequest().body(new ApiError("VALIDATION_ERROR",error.getMessage(),error.fieldErrors(),null,null));
    }
    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> emptyBody() {
        return ResponseEntity.badRequest().body(new ApiError("VALIDATION_ERROR","A JSON request body is required.",List.of(),null,null));
    }
    @ExceptionHandler({NoResourceFoundException.class,HttpMediaTypeNotSupportedException.class,HttpRequestMethodNotSupportedException.class})
    ResponseEntity<ApiError> httpError(Exception error) {
        return ResponseEntity.status(((ErrorResponse)error).getStatusCode()).body(new ApiError("HTTP_ERROR",
                "The requested resource, method or content type is unavailable.",List.of(),null,null));
    }
    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError> unexpected(Exception error) {
        log.error("REST request failed ({})",error.getClass().getSimpleName());
        return ResponseEntity.internalServerError().body(new ApiError("INTERNAL_ERROR","The request could not be completed.",List.of(),null,null));
    }
}
