package dev.abacus.api;

import dev.abacus.application.AliasTakenException;
import dev.abacus.application.DemoBusyException;
import dev.abacus.application.EmailTakenException;
import dev.abacus.application.ForbiddenException;
import dev.abacus.application.IdempotencyKeyReusedException;
import dev.abacus.application.InvalidCredentialsException;
import dev.abacus.application.InvalidIdempotencyKeyException;
import dev.abacus.application.NotFoundException;
import dev.abacus.application.RequestRefusedException;
import dev.abacus.application.SignInLockedException;
import dev.abacus.domain.CurrencyMismatchException;
import dev.abacus.domain.DomainException;
import dev.abacus.domain.InsufficientFundsException;
import dev.abacus.domain.InvalidAliasException;
import dev.abacus.domain.InvalidAmountException;
import dev.abacus.domain.InvalidDescriptionException;
import dev.abacus.domain.InvalidEmailException;
import dev.abacus.domain.InvalidNameException;
import dev.abacus.domain.InvalidPeriodException;
import dev.abacus.domain.LimitExceededException;
import dev.abacus.domain.NotRefundableException;
import dev.abacus.domain.RefundExceedsTransferException;
import dev.abacus.domain.RefundWindowClosedException;
import dev.abacus.domain.SameAccountException;
import dev.abacus.domain.WeakPasswordException;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Every refusal as an RFC 9457 problem with a stable {@code code}. The switches are exhaustive
 * over sealed types: a new refusal does not compile until it has a status here.
 */
@RestControllerAdvice
class ProblemDetails extends ResponseEntityExceptionHandler {

    private final Clock clock;

    ProblemDetails(Clock clock) {
        this.clock = clock;
    }

    @ExceptionHandler(DomainException.class)
    ProblemDetail domain(DomainException e) {
        var status = switch (e) {
            case InvalidAmountException _,
                    InvalidDescriptionException _,
                    InvalidAliasException _,
                    InvalidEmailException _,
                    WeakPasswordException _,
                    InvalidNameException _,
                    InvalidPeriodException _ -> HttpStatus.BAD_REQUEST;
            case InsufficientFundsException _,
                    SameAccountException _,
                    LimitExceededException _,
                    CurrencyMismatchException _,
                    NotRefundableException _,
                    RefundExceedsTransferException _,
                    RefundWindowClosedException _ -> HttpStatus.UNPROCESSABLE_CONTENT;
        };
        return problem(status, e.code(), e.getMessage());
    }

    @ExceptionHandler(RequestRefusedException.class)
    ResponseEntity<ProblemDetail> refused(RequestRefusedException e) {
        var status = switch (e) {
            case NotFoundException _ -> HttpStatus.NOT_FOUND;
            case InvalidIdempotencyKeyException _ -> HttpStatus.BAD_REQUEST;
            case IdempotencyKeyReusedException _ -> HttpStatus.UNPROCESSABLE_CONTENT;
            case EmailTakenException _, AliasTakenException _ -> HttpStatus.CONFLICT;
            case InvalidCredentialsException _ -> HttpStatus.UNAUTHORIZED;
            case SignInLockedException _, DemoBusyException _ -> HttpStatus.TOO_MANY_REQUESTS;
            case ForbiddenException _ -> HttpStatus.FORBIDDEN;
        };
        var response = ResponseEntity.status(status);
        if (e instanceof SignInLockedException locked) {
            var seconds =
                    Duration.between(clock.instant(), locked.lockedUntil()).toSeconds();
            response.header(HttpHeaders.RETRY_AFTER, String.valueOf(Math.max(1, seconds)));
        }
        return response.body(problem(status, e.code(), e.getMessage()));
    }

    private static ProblemDetail problem(HttpStatus status, String code, String detail) {
        var problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(URI.create("urn:abacus:problem:" + code));
        problem.setProperty("code", code);
        return problem;
    }
}
