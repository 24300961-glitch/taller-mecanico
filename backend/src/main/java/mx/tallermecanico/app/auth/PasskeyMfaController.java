package mx.tallermecanico.app.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.util.Map;
import mx.tallermecanico.app.error.NegocioException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.webauthn.authentication.WebAuthnAuthentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth/passkey")
public class PasskeyMfaController {
    private final PasskeyMfaService mfa;

    public PasskeyMfaController(PasskeyMfaService mfa) {
        this.mfa = mfa;
    }

    @PostMapping("/completar")
    public Map<String, Boolean> completar(Authentication authentication, HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (!mfa.estaPendiente(session)) return Map.of("completado", true);

        String usuarioPendiente = mfa.usuarioPendiente(session);
        if (!(authentication instanceof WebAuthnAuthentication)
                || usuarioPendiente == null
                || !usuarioPendiente.equalsIgnoreCase(authentication.getName())) {
            SecurityContextHolder.clearContext();
            if (session != null) session.invalidate();
            throw new NegocioException(HttpStatus.UNAUTHORIZED,
                    "La passkey no corresponde a la cuenta que inició sesión.");
        }

        mfa.completar(session);
        return Map.of("completado", true);
    }
}
