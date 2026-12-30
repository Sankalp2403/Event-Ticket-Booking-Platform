package com.eventbooking.ticketing.exceptions;

import org.springframework.http.HttpStatus;

public class HoldExpiredException extends ApiException {
    public HoldExpiredException(String message) {
        super(HttpStatus.GONE, message);
    }
}
