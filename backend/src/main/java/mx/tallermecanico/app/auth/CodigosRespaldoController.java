package mx.tallermecanico.app.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.util.List;
import java.util.Map;
import mx.tallermecanico.app.error.NegocioException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth/respaldo")
public class CodigosRespaldoController {
    public static final String SESION_PENDIENTE = "MFA_CODIGO_RESPALDO_PENDIENTE";
    private final UserRepository users;
    private final CodigoRespaldoService codigos;
    public CodigosRespaldoController(UserRepository users, CodigoRespaldoService codigos) {
        this.users = users; this.codigos = codigos;
    }
    @PostMapping("/generar")
    public Map<String, Object> generar(Authentication auth) {
        UserAccount user = users.findByEmail(auth.getName()).orElseThrow();
        return Map.of("codigos", codigos.generar(user), "aviso", "Guárdalos ahora; solo se mostrarán una vez.");
    }
    @PostMapping("/verificar")
    public Map<String, String> verificar(@RequestBody VerificarRequest body, Authentication auth, HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        UserAccount user = users.findByEmail(auth.getName()).orElseThrow();
        if (session == null || !Boolean.TRUE.equals(session.getAttribute(SESION_PENDIENTE)))
            throw new NegocioException(HttpStatus.UNAUTHORIZED, "No hay una verificación pendiente.");
        if (!codigos.consumir(user, body.codigo()))
            throw new NegocioException(HttpStatus.UNAUTHORIZED, "Código incorrecto o ya utilizado.");
        session.removeAttribute(SESION_PENDIENTE);
        return Map.of("message", "Código aceptado.");
    }
    public record VerificarRequest(String codigo) {}
}
