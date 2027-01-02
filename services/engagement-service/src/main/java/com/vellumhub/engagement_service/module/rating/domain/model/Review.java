package com.vellumhub.engagement_service.module.rating.domain.model;

import com.vellumhub.engagement_service.module.rating.domain.exception.RatingDomainException;

public record Review(int stars, String review) {
    public Review {
        if (stars < 0 || stars > 5) {
            throw new RatingDomainException("Stars must be between 0 and 5");
        }
        review = review == null ? "" : review;
        if (review.length() > 1000) {
            throw new RatingDomainException("Review exceeds 1000 characters");
        }
    }
}
