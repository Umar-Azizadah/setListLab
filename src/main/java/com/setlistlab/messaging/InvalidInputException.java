package com.setlistlab.messaging;

import java.util.List;

public final class InvalidInputException extends IllegalArgumentException {
    private final List<FieldError> fieldErrors;
    public InvalidInputException(String field, String message) { this(List.of(new FieldError(field,message))); }
    public InvalidInputException(List<FieldError> errors) {
        super("The input is invalid.");
        fieldErrors = List.copyOf(errors);
    }
    public List<FieldError> fieldErrors() { return fieldErrors; }
}
