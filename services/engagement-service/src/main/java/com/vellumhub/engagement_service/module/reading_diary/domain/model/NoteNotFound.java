package com.vellumhub.engagement_service.module.reading_diary.domain.model;

public class NoteNotFound extends RuntimeException {
    public NoteNotFound() {
        super("Note not found");
    }
}
