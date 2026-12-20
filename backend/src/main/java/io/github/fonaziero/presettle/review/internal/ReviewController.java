package io.github.fonaziero.presettle.review.internal;

import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import io.github.fonaziero.presettle.review.internal.ReviewModels.DecisionRequest;
import io.github.fonaziero.presettle.review.internal.ReviewModels.Detail;
import io.github.fonaziero.presettle.review.internal.ReviewModels.Page;
import io.github.fonaziero.presettle.review.internal.ReviewModels.Status;
import io.github.fonaziero.presettle.review.internal.ReviewModels.Summary;
import io.swagger.v3.oas.annotations.Hidden;

/** Dashboard API for analysts: the review queue, case details, decisions and history. */
@RestController
@RequestMapping("/api/reviews")
@Hidden // Internal to the dashboard; the public API is the screening API.
class ReviewController {

    static final int MAX_NOTE_LENGTH = 2000;
    private static final int MAX_PAGE_SIZE = 100;

    private final ReviewRepository reviews;
    private final Clock clock;

    ReviewController(ReviewRepository reviews, Clock clock) {
        this.reviews = reviews;
        this.clock = clock;
    }

    @GetMapping
    Page<Summary> list(@RequestParam(required = false) Status status,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "page must be >= 0 and size between 1 and " + MAX_PAGE_SIZE);
        }
        return reviews.find(status, q, page, size);
    }

    @GetMapping("/{screeningId}")
    Detail get(@PathVariable UUID screeningId) {
        return reviews.find(screeningId).orElseThrow(() -> notFound(screeningId));
    }

    @PostMapping("/{screeningId}/decision")
    Detail decide(@PathVariable UUID screeningId, @RequestBody DecisionRequest request, Authentication analyst) {
        if (request.outcome() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "outcome must be APPROVE or REJECT");
        }
        String note = request.note() == null ? "" : request.note().strip();
        if (note.isEmpty() || note.length() > MAX_NOTE_LENGTH) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "A note of 1 to " + MAX_NOTE_LENGTH + " characters is required");
        }
        if (!reviews.decide(screeningId, request.outcome(), analyst.getName(), note,
                clock.instant().truncatedTo(ChronoUnit.MICROS))) {
            reviews.find(screeningId).orElseThrow(() -> notFound(screeningId));
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This case has already been decided");
        }
        return get(screeningId);
    }

    private static ResponseStatusException notFound(UUID screeningId) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "No review case for screening " + screeningId);
    }

    @ExceptionHandler
    ProblemDetail rejected(ResponseStatusException e) {
        return ProblemDetail.forStatusAndDetail(e.getStatusCode(), e.getReason());
    }
}
