package mx.tallermecanico.app.auth;

import mx.tallermecanico.app.error.NegocioException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.Map;

/** Servicio de envío de códigos de acceso por correo electrónico.
 * <p>Cuando no hay servidor SMTP configurado, el código se devuelve al llamante
 * para permitir pruebas en entornos locales sin infraestructura de correo.
 */
@Service
public class CorreoAccesoService {

    private final JavaMailSender mailSender;
    @Value("${app.base-url:http://localhost:8080}") private String baseUrl;

    /** Construye el servicio de correo de acceso.
     * @param mailSender remitente de correos Spring (puede ser null si no hay SMTP)
     */
    public CorreoAccesoService(JavaMailSender mailSender) {
        this.mailSender = mailSender;
    }

    /** Envía un código de acceso de un solo uso al correo indicado.
     * @param correo destino del código
     * @param codigo código numérico de 6 dígitos
     * @return enlace de verificación cuando no hay servidor de correo configurado, null cuando se envió por correo
     * @throws NegocioException si el envío falla
     */
    public String enviarCodigo(String correo, String codigo) {
        if (!StringUtils.hasText(correo) || !correo.contains("@")) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "Correo electrónico inválido.");
        }

        if (mailSender == null) {
            // Sin servidor SMTP: devuelve el código para pruebas locales.
            return baseUrl + "/login?codigo=" + codigo;
        }

        try {
            SimpleMailMessage mensaje = new SimpleMailMessage();
            mensaje.setTo(correo);
            mensaje.setSubject("Código de acceso - Taller Mecánico");
            mensaje.setText("Tu código de acceso es: " + codigo
                    + "\n\nEs válido durante 10 minutos y es de un solo uso.\n"
                    + "No compartas este código con nadie.\n\n---\nTaller Mecánico");
            mailSender.send(mensaje);
            return null;
        } catch (Exception ex) {
            throw new NegocioException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "No se pudo enviar el código de acceso. Intenta de nuevo más tarde.",
                    Map.of("errores", Map.of("correo", "Falla al enviar el correo de acceso.")));
        }
    }
}
