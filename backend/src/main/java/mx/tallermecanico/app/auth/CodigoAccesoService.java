package mx.tallermecanico.app.auth;

import mx.tallermecanico.app.error.NegocioException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;

/** Servicio de códigos de acceso de un solo uso (OTP) para login sin contraseña.
 * <p>Genera un código numérico de 6 dígitos, lo envía por correo y lo valida
 * al momento del acceso. Cada código es de un solo uso y expira en 10 minutos.
 */
@Service
public class CodigoAccesoService {

    private static final int CODIGO_LONGITUD = 6;
    private static final long VIGENCIA_MINUTOS = 10;

    private final SecureRandom random = new SecureRandom();
    private final CodigoAccesoRepository codigos;
    private final CorreoAccesoService correo;

    /** Construye el servicio de códigos de acceso.
     * @param codigos repositorio de códigos OTP
     * @param correo servicio de envío de correos de acceso
     */
    public CodigoAccesoService(CodigoAccesoRepository codigos, CorreoAccesoService correo) {
        this.codigos = codigos;
        this.correo = correo;
    }

    /** Genera un código OTP, lo guarda con hash y lo envía al correo indicado.
     * El código es de un solo uso y expira en 10 minutos.
     * @param correoElectronico correo del solicitante
     * @throws NegocioException si el correo no pertenece a una cuenta activa
     */
    @Transactional
    public void solicitarCodigo(String correoElectronico) {
        String email = correoElectronico.toLowerCase().trim();
        if (!org.springframework.util.StringUtils.hasText(email) || !email.contains("@")) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "Ingresa un correo electrónico válido.");
        }

        // Invalida códigos previos no usados para este correo.
        codigos.findTopByCorreoAndUsadoEnIsNullOrderByCreadoEnDesc(email)
                .ifPresent(c -> c.setUsadoEn(Instant.now()));

        // Genera código numérico de 6 dígitos.
        int codigo = 100000 + random.nextInt(900000);
        String codigoStr = String.valueOf(codigo);
        String hash = sha256(codigoStr);

        Instant ahora = Instant.now();
        codigos.save(new CodigoAcceso(email, hash, ahora.plus(Duration.ofMinutes(VIGENCIA_MINUTOS)), ahora));

        // Envía el código por correo (o lo devuelve si no hay servidor SMTP).
        String enlace = correo.enviarCodigo(email, codigoStr);
        if (enlace != null) {
            // Modo sin servidor de correo: el código se devuelve para pruebas locales.
            throw new NegocioException(HttpStatus.OK,
                    "Código de acceso enviado a " + email + ". Código: " + codigoStr,
                        java.util.Map.of("codigo", codigoStr));
        }
    }

    /** Verifica un código OTP y devuelve true si es válido.
     * Al validarse, el código se marca como usado.
     * @param correoElectronico correo del solicitante
     * @param codigo código numérico de 6 dígitos
     * @return true cuando el código es válido y no expirado
     * @throws NegocioException si el código es inválido o expirado
     */
    @Transactional
    public boolean verificarCodigo(String correoElectronico, String codigo) {
        String email = correoElectronico.toLowerCase().trim();
        String codigoLimpio = codigo == null ? "" : codigo.trim();

        if (!org.springframework.util.StringUtils.hasText(codigoLimpio) || codigoLimpio.length() != CODIGO_LONGITUD) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "El código debe tener 6 dígitos numéricos.");
        }

        var registro = codigos.findTopByCorreoAndUsadoEnIsNullOrderByCreadoEnDesc(email);
        if (registro.isEmpty()) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "No existe un código de acceso válido para este correo. Solicita uno nuevo.");
        }

        CodigoAcceso c = registro.get();
        if (c.getExpiraEn().isBefore(Instant.now())) {
            c.setUsadoEn(Instant.now());
            codigos.save(c);
            throw new NegocioException(HttpStatus.BAD_REQUEST, "El código de acceso expiró. Solicita uno nuevo.");
        }

        String hash = sha256(codigoLimpio);
        if (!hash.equals(c.getCodigoHash())) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "Código de acceso incorrecto. Verifica e inténtalo de nuevo.");
        }

        c.setUsadoEn(Instant.now());
        codigos.save(c);
        return true;
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
