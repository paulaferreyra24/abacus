package dev.abacus.api;

import dev.abacus.application.IdempotencyKeyReusedException;
import dev.abacus.application.InvalidIdempotencyKeyException;
import dev.abacus.application.NotFoundException;
import dev.abacus.application.RequestRefusedException;
import dev.abacus.domain.CurrencyMismatchException;
import dev.abacus.domain.DomainException;
import dev.abacus.domain.InsufficientFundsException;
import dev.abacus.domain.InvalidAliasException;
import dev.abacus.domain.InvalidAmountException;
import dev.abacus.domain.InvalidDescriptionException;
import dev.abacus.domain.LimitExceededException;
import dev.abacus.domain.SameAccountException;
import java.net.URI;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Every refusal as an RFC 9457 problem with a stable {@code code}. The switches are exhaustive
 * over sealed types: a new refusal does not compile until it has a status here.
 */
@RestControllerAdvice
class ProblemDetails extends ResponseEntityExceptionHandler {

    @ExceptionHandler(DomainException.class)
    ProblemDetail domain(DomainException e) {
        var status = switch (e) {
            case InvalidAmountException _, InvalidDescriptionException _, InvalidAliasException _ ->
                HttpStatus.BAD_REQUEST;
            case InsufficientFundsException _,
                    SameAccountException _,
                    LimitExceededException _,
                    CurrencyMismatchException _ -> HttpStatus.UNPROCESSABLE_CONTENT;
        };
        return problem(status, e.code(), e.getMessage());
    }

    @ExceptionHandler(RequestRefusedException.class)
    ProblemDetail refused(RequestRefusedException e) {
        var status = switch (e) {
            case NotFoundException _ -> HttpStatus.NOT_FOUND;
            case InvalidIdempotencyKeyException _ -> HttpStatus.BAD_REQUEST;
            case IdempotencyKeyReusedException _ -> HttpStatus.UNPROCESSABLE_CONTENT;
        };
        return problem(status, e.code(), e.getMessage());
    }

    private static ProblemDetail problem(HttpStatus status, String code, String detail) {
        var problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(URI.create("urn:abacus:problem:" + code));
        problem.setProperty("code", code);
        return problem;
    }
}
