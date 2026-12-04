package mx.tallermecanico.app.auth;

import mx.tallermecanico.app.audit.AuditService;
import mx.tallermecanico.app.error.NegocioException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;

/** Control de rate limiting para intentos de acceso.
 * <p>Permite un máximo de 5 intentos fallidos por identificador (correo o IP).
 * Al excederse, el acceso se bloquea durante 30 minutos.
 */
@Service
public class RateLimitService {

    private static final int MAX_INTENTOS = 5;
    private static final long BLOQUEO_MINUTOS = 30;

    private final IntentosAccesoRepository intentos;
    private final AuditService audit;

    /** Construye el servicio de rate limiting.
     * @param intentos repositorio de intentos de acceso
     * @param audit servicio de auditoría
     */
    public RateLimitService(IntentosAccesoRepository intentos, AuditService audit) {
        this.intentos = intentos;
        this.audit = audit;
    }

    /** Verifica si el identificador está bloqueado o puede intentar acceder.
     * @param identificador correo o IP del solicitante
     * @param tipo EMAIL o IP
     * @throws NegocioException 423 cuando el acceso está bloqueado
     */
    @Transactional(readOnly = true)
    public void verificarAcceso(String identificador, String tipo) {
        var registro = intentos.findByIdentificadorAndTipo(identificador, tipo);
        if (registro.isPresent()) {
            var r = registro.get();
            if (r.getBloqueadoHasta() != null && r.getBloqueadoHasta().isAfter(Instant.now())) {
                throw new NegocioException(HttpStatus.TOO_MANY_REQUESTS,
                        "Acceso temporalmente bloqueado por demasiados intentos fallidos. Intenta de nuevo en "
                                + minutosRestantes(r.getBloqueadoHasta()) + " minutos.",
                        Map.of("codigo", "ACCESO_BLOQUEADO", "bloqueadoHasta", r.getBloqueadoHasta().toString()));
            }
            // Si el bloqueo expiró, reiniciar el contador.
            if (r.getBloqueadoHasta() != null && !r.getBloqueadoHasta().isAfter(Instant.now())) {
                reiniciar(r);
            }
        }
    }

    /** Registra un intento fallido y bloquea si se supera el límite.
     * @param identificador correo o IP del solicitante
     * @param tipo EMAIL o IP
     * @return true cuando se alcanzó el límite y se bloqueó el acceso
     */
    @Transactional
    public boolean registrarFallido(String identificador, String tipo) {
        var registro = intentos.findByIdentificadorAndTipo(identificador, tipo);
        Instant ahora = Instant.now();
        IntentosAcceso ent;
        if (registro.isPresent()) {
            ent = registro.get();
            ent.setIntentosFallidos(ent.getIntentosFallidos() + 1);
            ent.setUltimoIntento(ahora);
            ent.setActualizadoEn(ahora);
        } else {
            ent = new IntentosAcceso(identificador, tipo, 1, ahora, ahora);
        }
        if (ent.getIntentosFallidos() >= MAX_INTENTOS) {
            ent.setBloqueadoHasta(ahora.plusSeconds(BLOQUEO_MINUTOS * 60));
            intentos.save(ent);
            audit.record("SEGURIDAD", null, "ACCESO_BLOQUEADO", identificador,
                    "tipo=" + tipo + " intentos=" + ent.getIntentosFallidos());
            return true;
        }
        intentos.save(ent);
        return false;
    }

    /** Limpia el contador tras un acceso exitoso.
     * @param identificador correo o IP del solicitante
     * @param tipo EMAIL o IP
     */
    @Transactional
    public void limpiar(String identificador, String tipo) {
        intentos.findByIdentificadorAndTipo(identificador, tipo).ifPresent(intentos::delete);
    }

    private void reiniciar(IntentosAcceso registro) {
        registro.setIntentosFallidos(0);
        registro.setBloqueadoHasta(null);
        registro.setActualizadoEn(Instant.now());
        intentos.save(registro);
    }

    private long minutosRestantes(Instant bloqueadoHasta) {
        long segundos = java.time.Duration.between(Instant.now(), bloqueadoHasta).getSeconds();
        return Math.max(1, (segundos + 59) / 60);
    }
}
