package dev.abacus.api;

import dev.abacus.application.ManageWallet;
import dev.abacus.application.Profile;
import dev.abacus.application.Session;
import dev.abacus.application.SignIn;
import dev.abacus.application.SignUp;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Accounts")
class AuthController {

    private final SignUp signUp;
    private final SignIn signIn;
    private final ManageWallet manageWallet;

    AuthController(SignUp signUp, SignIn signIn, ManageWallet manageWallet) {
        this.signUp = signUp;
        this.signIn = signIn;
        this.manageWallet = manageWallet;
    }

    record SignUpRequest(
            @Schema(example = "Paula Ferreyra") @NotNull String name,
            @Schema(example = "paula@example.com") @NotNull String email,

            @Schema(example = "correct horse battery") @NotNull
            String password) {}

    record SignInRequest(
            @Schema(example = "paula@example.com") @NotNull String email,

            @Schema(example = "correct horse battery") @NotNull
            String password) {}

    record UserResponse(String id, String name, String email) {}

    record SessionResponse(
            String accessToken, String tokenType, String expiresAt, UserResponse user, WalletResponse wallet) {

        static SessionResponse of(Session session) {
            return new SessionResponse(
                    session.token().value(),
                    "Bearer",
                    session.token().expiresAt().toString(),
                    userOf(session.user()),
                    WalletResponse.of(session.wallet()));
        }
    }

    record ProfileResponse(UserResponse user, WalletResponse wallet) {

        static ProfileResponse of(Profile profile) {
            return new ProfileResponse(userOf(profile.user()), WalletResponse.of(profile.wallet()));
        }
    }

    private static UserResponse userOf(dev.abacus.application.UserRecord user) {
        return new UserResponse(
                user.id().toString(), user.name().value(), user.email().value());
    }

    @PostMapping("/api/auth/sign-up")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create an account and its wallet", description = "Returns an access token right away.")
    SessionResponse signUp(@Valid @RequestBody SignUpRequest request) {
        return SessionResponse.of(signUp.signUp(request.name(), request.email(), request.password()));
    }

    @PostMapping("/api/auth/sign-in")
    @Operation(
            summary = "Sign in",
            description = "After 5 failed attempts within 15 minutes the email is locked for 15 minutes.")
    SessionResponse signIn(@Valid @RequestBody SignInRequest request) {
        return SessionResponse.of(signIn.signIn(request.email(), request.password()));
    }

    @GetMapping("/api/me")
    @SecurityRequirement(name = OpenApiConfiguration.BEARER)
    @Operation(summary = "The signed-in user and their wallet")
    ProfileResponse me(@AuthenticationPrincipal Jwt jwt) {
        return ProfileResponse.of(manageWallet.profile(Callers.from(jwt)));
    }
}
