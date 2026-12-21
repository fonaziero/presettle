package io.github.fonaziero.presettle.ingestion;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.fonaziero.presettle.rules.Decision;
import io.github.fonaziero.presettle.rules.RuleHit;
import io.github.fonaziero.presettle.rules.Screening;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.parameters.RequestBody;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;

/** The screening API (ADR 0001): one {@code pacs.008} message in, one decision out. */
@RestController
@Tag(name = "Screening")
@SecurityRequirement(name = ScreeningApiSecurity.SCHEME)
class ScreeningController {

    /** A one-transaction pacs.008 is a few kilobytes; anything far larger is refused before parsing. */
    static final int MAX_MESSAGE_BYTES = 1024 * 1024;

    private final ScreeningSubmission submission;

    ScreeningController(ScreeningSubmission submission) {
        this.submission = submission;
    }

    @PostMapping(path = "/v1/screenings",
            consumes = {MediaType.APPLICATION_XML_VALUE, MediaType.TEXT_XML_VALUE},
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Screen an outbound credit transfer before settlement",
            description = "Accepts one pacs.008.001.08 Document with exactly one credit transfer, bare or in an "
                    + "envelope after its Business Application Header (head.001.001.02), and returns "
                    + "ALLOW, REVIEW or BLOCK with the rules that fired. Authenticate with the X-API-Key header.")
    @RequestBody(required = true, content = @Content(mediaType = MediaType.APPLICATION_XML_VALUE,
            examples = @ExampleObject(name = "pacs.008", externalValue = "/samples/pacs008.xml")))
    @ApiResponse(responseCode = "200", description = "Screened")
    @ApiResponse(responseCode = "400", description = "Invalid or unscreenable message",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE))
    @ApiResponse(responseCode = "401", description = "Missing or unknown API key",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE))
    @ApiResponse(responseCode = "413", description = "Message larger than 1 MiB",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE))
    ScreeningResponse screen(HttpServletRequest request, Authentication client) throws IOException {
        Screening screening = submission.submit(readBounded(request.getInputStream()), client.getName());
        return ScreeningResponse.from(screening);
    }

    private static InputStream readBounded(InputStream body) throws IOException {
        byte[] message = body.readNBytes(MAX_MESSAGE_BYTES + 1);
        if (message.length > MAX_MESSAGE_BYTES) {
            throw new MessageTooLargeException();
        }
        return new ByteArrayInputStream(message);
    }

    @ExceptionHandler
    ProblemDetail invalidMessage(InvalidMessageException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
        problem.setTitle("Invalid pacs.008 message");
        return problem;
    }

    @ExceptionHandler
    ProblemDetail tooLarge(MessageTooLargeException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONTENT_TOO_LARGE,
                "The message is larger than " + MAX_MESSAGE_BYTES + " bytes");
    }

    static class MessageTooLargeException extends RuntimeException {
    }

    record ScreeningResponse(UUID screeningId, Decision decision, List<RuleHitResponse> ruleHits,
            Instant screenedAt) {

        static ScreeningResponse from(Screening screening) {
            return new ScreeningResponse(screening.id(), screening.decision(),
                    screening.ruleHits().stream().map(RuleHitResponse::from).toList(), screening.screenedAt());
        }
    }

    record RuleHitResponse(String rule, Decision action, String reason) {

        static RuleHitResponse from(RuleHit hit) {
            return new RuleHitResponse(hit.rule(), hit.action(), hit.reason());
        }
    }
}
