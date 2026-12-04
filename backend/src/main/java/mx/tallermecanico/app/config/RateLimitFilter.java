package mx.tallermecanico.app.config;

import mx.tallermecanico.app.auth.RateLimitService;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;

/** Filtro de rate limiting para endpoints de acceso.
 * Bloquea tras 5 intentos fallidos por correo o IP durante 30 minutos.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RateLimitFilter extends OncePerRequestFilter {

    private final RateLimitService rateLimit;

    public RateLimitFilter(RateLimitService rateLimit) {
        this.rateLimit = rateLimit;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String uri = request.getRequestURI();
        String method = request.getMethod();

        // Solo aplicar rate limiting a peticiones de autenticación.
        if (("/login".equals(uri) || uri.startsWith("/api/auth/login-")) && "POST".equalsIgnoreCase(method)) {
            String email = request.getParameter("email");
            String identificador = (email != null && !email.isBlank()) ? email.trim().toLowerCase() : request.getRemoteAddr();
            String tipo = (email != null && !email.isBlank()) ? "EMAIL" : "IP";

            rateLimit.verificarAcceso(identificador, tipo);
            rateLimit.verificarAcceso(request.getRemoteAddr(), "IP");
        }

        filterChain.doFilter(request, response);
    }
}
