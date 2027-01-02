package com.vellumhub.engagement_service.module.reading_diary.domain.model;

public class InvalidDiaryInput extends RuntimeException {
    public InvalidDiaryInput(String message) {
        super(message);
    }
}
