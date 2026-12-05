package mx.tallermecanico.app.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.webauthn.authentication.WebAuthnAuthentication;
import org.springframework.security.web.webauthn.api.PublicKeyCredentialUserEntity;
import org.springframework.security.web.webauthn.management.PublicKeyCredentialUserEntityRepository;
import org.springframework.security.web.webauthn.management.UserCredentialRepository;
import org.springframework.stereotype.Service;

@Service
public class PasskeyMfaService {
    public static final String SESION_PENDIENTE = "MFA_PASSKEY_PENDIENTE";
    public static final String USUARIO_PENDIENTE = "MFA_PASSKEY_USUARIO";
    public static final String REGISTRO_PENDIENTE = "MFA_PASSKEY_REGISTRO_PENDIENTE";
    public static final String MFA_COMPLETADO = "MFA_PASSKEY_COMPLETADO";

    private final PublicKeyCredentialUserEntityRepository users;
    private final UserCredentialRepository credentials;

    public PasskeyMfaService(PublicKeyCredentialUserEntityRepository users, UserCredentialRepository credentials) {
        this.users = users;
        this.credentials = credentials;
    }

    public boolean iniciar(String username, HttpServletRequest request) {
        PublicKeyCredentialUserEntity user = users.findByUsername(username);
        boolean requiereRegistro = user == null || credentials.findByUserId(user.getId()).isEmpty();
        HttpSession session = request.getSession(true);
        session.removeAttribute(MFA_COMPLETADO);
        session.setAttribute(SESION_PENDIENTE, true);
        session.setAttribute(USUARIO_PENDIENTE, username);
        session.setAttribute(REGISTRO_PENDIENTE, requiereRegistro);
        return requiereRegistro;
    }

    public boolean estaPendiente(HttpSession session) {
        return session != null && Boolean.TRUE.equals(session.getAttribute(SESION_PENDIENTE));
    }

    public void exigirParaSesionExistente(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null || estaPendiente(session)
                || Boolean.TRUE.equals(session.getAttribute(MFA_COMPLETADO))) return;
        Object savedContext = session.getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
        if (!(savedContext instanceof SecurityContext context)) return;
        Authentication authentication = context.getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken
                || authentication instanceof WebAuthnAuthentication) return;
        iniciar(authentication.getName(), request);
    }

    public boolean requiereRegistro(HttpSession session) {
        return session != null && Boolean.TRUE.equals(session.getAttribute(REGISTRO_PENDIENTE));
    }

    public void completar(HttpSession session) {
        session.setAttribute(MFA_COMPLETADO, true);
        session.removeAttribute(SESION_PENDIENTE);
        session.removeAttribute(USUARIO_PENDIENTE);
        session.removeAttribute(REGISTRO_PENDIENTE);
    }

    public String usuarioPendiente(HttpSession session) {
        Object username = session == null ? null : session.getAttribute(USUARIO_PENDIENTE);
        return username instanceof String value ? value : null;
    }
}
