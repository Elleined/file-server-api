package com.elleined.file_server_api.exception;

import jakarta.validation.ConstraintViolationException;
import org.apache.tika.exception.TikaException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.validation.BindException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.io.IOException;
import java.nio.file.DirectoryNotEmptyException;
import java.util.Objects;
import java.util.stream.Collectors;

@RestControllerAdvice
public class ExceptionController {

    @ExceptionHandler(ResourceNotFoundException.class)
    public ProblemDetail handleNotFound(ResourceNotFoundException ex) {
        String detail = Objects.requireNonNullElse(ex.getMessage(), "Resource not found");
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, detail);
    }

    @ExceptionHandler(DirectoryNotEmptyException.class)
    public ProblemDetail handleConflict(DirectoryNotEmptyException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "Folder is not empty");
    }

    @ExceptionHandler({
            FileServerAPIException.class,
            BindException.class,
            ConstraintViolationException.class
    })
    public ProblemDetail handleBadRequest(Exception ex) {
        String detail = switch (ex) {
            case BindException bindException -> bindException.getBindingResult().getAllErrors().stream()
                    .map(error -> Objects.requireNonNullElse(error.getDefaultMessage(), "Invalid value"))
                    .collect(Collectors.joining(", "));
            case ConstraintViolationException violationException -> violationException.getConstraintViolations().stream()
                    .map(violation -> violation.getPropertyPath() + ": " + violation.getMessage())
                    .collect(Collectors.joining(", "));
            default -> Objects.requireNonNullElse(ex.getMessage(), "Bad request");
        };
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, detail);
    }

    @ExceptionHandler({
            IOException.class,
            TikaException.class
    })
    public ProblemDetail handleInternalServerError(Exception ex) {
        return ProblemDetail.forStatusAndDetail(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "An internal error occurred while processing the file"
        );
    }
}