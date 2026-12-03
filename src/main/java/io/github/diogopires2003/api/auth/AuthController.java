package io.github.diogopires2003.api.auth;

import io.github.diogopires2003.api.common.ApiError;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    public record LoginRequest(String password) {
    }

    public record LoginResponse(String token) {
    }

    private final AuthProperties props;
    private final JwtService jwt;
    private final LoginRateLimiter limiter;
    private final BCryptPasswordEncoder bcrypt = new BCryptPasswordEncoder();

    public AuthController(AuthProperties props, JwtService jwt, LoginRateLimiter limiter) {
        this.props = props;
        this.jwt = jwt;
        this.limiter = limiter;
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody LoginRequest body, HttpServletRequest request) {
        String ip = request.getRemoteAddr();
        boolean ok;
        if (limiter.isBlocked(ip)) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(new ApiError("TOO_MANY_ATTEMPTS"));
        }
        ok = body.password() != null && bcrypt.matches(body.password(), props.passwordHash());
        if (!ok) {
            limiter.recordFailure(ip);
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new ApiError("BAD_PASSWORD"));
        }
        return ResponseEntity.ok(new LoginResponse(jwt.issue()));
    }
}
