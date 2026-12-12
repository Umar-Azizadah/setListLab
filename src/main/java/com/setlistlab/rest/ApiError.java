package com.setlistlab.rest;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.setlistlab.messaging.FieldError;
import java.util.List;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiError(String code, String message, List<FieldError> fieldErrors, UUID reportId, Boolean acceptanceUncertain) {
    public ApiError { fieldErrors = List.copyOf(fieldErrors); }
}
