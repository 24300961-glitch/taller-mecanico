package mx.tallermecanico.app.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import mx.tallermecanico.app.auth.CodigosRespaldoController;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class SegundoFactorFilter extends OncePerRequestFilter {
    @Override protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        var session = req.getSession(false);
        boolean pendiente = session != null && Boolean.TRUE.equals(session.getAttribute(CodigosRespaldoController.SESION_PENDIENTE));
        String path = req.getRequestURI();
        boolean permitido = path.equals("/api/auth/respaldo/verificar") || path.equals("/api/auth/csrf")
                || path.equals("/login") || path.startsWith("/assets/") || path.startsWith("/css/") || path.startsWith("/js/");
        if (pendiente && !permitido) {
            if (path.startsWith("/api/")) {
                res.setStatus(401); res.setContentType("application/json;charset=UTF-8");
                res.getWriter().write("{\"message\":\"Ingresa un código de respaldo para continuar.\"}");
            } else res.sendRedirect("/login?codigoRespaldo=true");
            return;
        }
        chain.doFilter(req, res);
    }
}
