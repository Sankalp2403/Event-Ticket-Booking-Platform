package com.eventbooking.ticketing.exceptions;

import org.springframework.http.HttpStatus;

/** HTTP 429: the caller did the same thing too often in a short time. */
public class TooManyRequestsException extends ApiException {
    public TooManyRequestsException(String message) {
        super(HttpStatus.TOO_MANY_REQUESTS, message);
    }
}
