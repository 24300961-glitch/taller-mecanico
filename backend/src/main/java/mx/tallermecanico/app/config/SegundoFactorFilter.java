package mx.tallermecanico.app.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import mx.tallermecanico.app.auth.CodigosRespaldoController;
import mx.tallermecanico.app.auth.PasskeyMfaService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class SegundoFactorFilter extends OncePerRequestFilter {
    private PasskeyMfaService passkeyMfa;

    @Autowired(required = false)
    void setPasskeyMfaService(PasskeyMfaService passkeyMfa) {
        this.passkeyMfa = passkeyMfa;
    }

    @Override protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        if (passkeyMfa != null) passkeyMfa.exigirParaSesionExistente(req);
        var session = req.getSession(false);
        boolean pendienteRespaldo = session != null
                && Boolean.TRUE.equals(session.getAttribute(CodigosRespaldoController.SESION_PENDIENTE));
        boolean pendientePasskey = passkeyMfa != null && passkeyMfa.estaPendiente(session);
        String path = req.getRequestURI();
        boolean permitido = path.equals("/api/auth/respaldo/verificar")
                || path.equals("/api/auth/passkey/completar")
                || path.equals("/api/auth/csrf")
                || path.equals("/webauthn/authenticate/options")
                || path.equals("/login/webauthn")
                || path.equals("/login")
                || path.equals("/logout")
                || path.startsWith("/assets/")
                || path.startsWith("/css/")
                || path.startsWith("/js/");
        if (pendientePasskey && passkeyMfa.requiereRegistro(session)
                && (path.equals("/webauthn/register/options") || path.equals("/webauthn/register"))) {
            chain.doFilter(req, res);
            if ("POST".equalsIgnoreCase(req.getMethod()) && path.equals("/webauthn/register")
                    && res.getStatus() >= 200 && res.getStatus() < 300) {
                session.setAttribute(PasskeyMfaService.REGISTRO_PENDIENTE, false);
            }
            return;
        }
        if ((pendientePasskey || pendienteRespaldo) && !permitido) {
            if (path.startsWith("/api/")) {
                res.setStatus(401);
                res.setContentType("application/json;charset=UTF-8");
                res.getWriter().write("{\"message\":\"Verifica Windows Hello o usa un código de respaldo para continuar.\"}");
            } else {
                res.sendRedirect(pendientePasskey
                        ? "/login?windowsHello=true"
                        : "/login?codigoRespaldo=true");
            }
            return;
        }
        chain.doFilter(req, res);
    }
}
