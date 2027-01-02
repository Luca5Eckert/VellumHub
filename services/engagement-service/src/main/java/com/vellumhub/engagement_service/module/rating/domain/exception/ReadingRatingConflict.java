package com.vellumhub.engagement_service.module.rating.domain.exception;

public class ReadingRatingConflict extends RuntimeException {
    public ReadingRatingConflict(String message) {
        super(message);
    }
}
