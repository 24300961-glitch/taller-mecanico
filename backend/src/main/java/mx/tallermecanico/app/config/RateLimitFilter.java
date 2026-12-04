package mx.tallermecanico.app.config;

import mx.tallermecanico.app.auth.RateLimitService;
import mx.tallermecanico.app.error.NegocioException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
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
    private final ObjectMapper objectMapper;

    public RateLimitFilter(RateLimitService rateLimit, ObjectMapper objectMapper) {
        this.rateLimit = rateLimit;
        this.objectMapper = objectMapper;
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

            try {
                rateLimit.verificarAcceso(identificador, tipo);
                rateLimit.verificarAcceso(request.getRemoteAddr(), "IP");
            } catch (NegocioException ex) {
                response.setStatus(ex.getStatus().value());
                response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                response.setCharacterEncoding("UTF-8");
                Map<String, Object> body = new LinkedHashMap<>();
                body.put("status", ex.getStatus().value());
                body.put("message", ex.getMessage());
                if (ex.getDatos() != null) body.putAll(ex.getDatos());
                objectMapper.writeValue(response.getOutputStream(), body);
                return;
            }
        }

        filterChain.doFilter(request, response);
    }
}
