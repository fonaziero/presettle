package io.github.fonaziero.presettle.review.internal;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import io.github.fonaziero.presettle.rules.Decision;
import io.github.fonaziero.presettle.rules.ScreeningCompleted;

/**
 * Opens a review case for every payment held for review. Runs synchronously inside the screening
 * transaction, so a held payment and its case are committed together (ADR 0011).
 */
@Component
class ReviewCaseOpener {

    private final ReviewRepository reviews;

    ReviewCaseOpener(ReviewRepository reviews) {
        this.reviews = reviews;
    }

    @EventListener
    void on(ScreeningCompleted screening) {
        if (screening.decision() == Decision.REVIEW) {
            reviews.open(screening);
        }
    }
}
