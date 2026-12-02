package mx.tallermecanico.app.auth;

import mx.tallermecanico.app.auth.strategy.RecoveryDeliveryStrategy;
import mx.tallermecanico.app.audit.AuditService;
import mx.tallermecanico.app.seguridad.SesionService;
import mx.tallermecanico.app.usuarios.strategy.UserCreationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Pruebas del servicio de autenticación con repositorios y servicios mockeados. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AuthServiceTest {

    @Mock UserRepository users;
    @Mock ResetTokenRepository tokens;
    @Mock PasswordEncoder encoder;
    @Mock UserCreationService userCreation;
    @Mock AuditService audit;
    @Mock SesionService sesiones;

    private AuthService servicioCon(String baseUrl) {
        RecoveryDeliveryStrategy email = mock(RecoveryDeliveryStrategy.class);
        when(email.supports("EMAIL")).thenReturn(true);
        AuthService servicio = new AuthService(users, tokens, encoder, userCreation,
                List.of(email), audit, sesiones);
        org.springframework.test.util.ReflectionTestUtils.setField(servicio, "baseUrl", baseUrl);
        org.springframework.test.util.ReflectionTestUtils.setField(servicio, "minutosVigencia", 15L);
        return servicio;
    }

    @Test
    void registrar_delegaEnEstrategiaDeCreacionPublica() {
        // Arrange
        AuthService servicio = servicioCon("http://localhost");
        UserAccount creada = new UserAccount("juan@ejemplo.com", "Juan Pérez", "hash", null);
        when(userCreation.createPublic("juan@ejemplo.com", "Juan Pérez", "Abcdef123!", "Abcdef123!"))
                .thenReturn(creada);

        // Act
        UserAccount resultado = servicio.registrar("juan@ejemplo.com", "Juan Pérez", "Abcdef123!", "Abcdef123!");

        // Assert
        assertSame(creada, resultado);
        verify(userCreation).createPublic("juan@ejemplo.com", "Juan Pérez", "Abcdef123!", "Abcdef123!");
    }

    @Test
    void cambiarContrasena_actualizaHashYExpiraSesionesCuandoTodoEsValido() {
        // Arrange
        AuthService servicio = servicioCon("http://localhost");
        UserAccount cuenta = mock(UserAccount.class);
        when(cuenta.getPasswordHash()).thenReturn("hashViejo");
        when(users.findByEmail("juan@ejemplo.com")).thenReturn(Optional.of(cuenta));
        when(encoder.matches("actual", "hashViejo")).thenReturn(true);
        when(encoder.matches("NuevaClave123!", "hashViejo")).thenReturn(false);
        when(encoder.encode("NuevaClave123!")).thenReturn("hashNuevo");

        // Act
        servicio.cambiarContrasena("juan@ejemplo.com", "actual", "NuevaClave123!", "NuevaClave123!");

        // Assert
        verify(cuenta).updatePasswordHash("hashNuevo");
        verify(users).save(cuenta);
        verify(audit).recordPasswordChange("juan@ejemplo.com", true, "Contraseña actualizada");
        verify(sesiones).expirarSesiones("juan@ejemplo.com");
    }

    @Test
    void cambiarContrasena_rechazaClaveActualIncorrecta() {
        // Arrange
        AuthService servicio = servicioCon("http://localhost");
        UserAccount cuenta = new UserAccount("juan@ejemplo.com", "Juan Pérez", "hash", null);
        when(users.findByEmail("juan@ejemplo.com")).thenReturn(Optional.of(cuenta));
        when(encoder.matches("incorrecta", "hash")).thenReturn(false);

        // Act & Assert
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> servicio.cambiarContrasena("juan@ejemplo.com", "incorrecta", "NuevaClave123!", "NuevaClave123!"));
        assertEquals(org.springframework.http.HttpStatus.BAD_REQUEST, ex.getStatusCode());
        verify(audit).recordPasswordChange("juan@ejemplo.com", true, "Rechazado: contraseña actual incorrecta");
        verify(users, never()).save(any());
    }

    @Test
    void cambiarContrasena_rechazaConfirmacionDistinta() {
        // Arrange
        AuthService servicio = servicioCon("http://localhost");
        UserAccount cuenta = new UserAccount("juan@ejemplo.com", "Juan Pérez", "hash", null);
        when(users.findByEmail("juan@ejemplo.com")).thenReturn(Optional.of(cuenta));
        when(encoder.matches("actual", "hash")).thenReturn(true);

        // Act & Assert
        assertThrows(ResponseStatusException.class,
                () -> servicio.cambiarContrasena("juan@ejemplo.com", "actual", "ClaveA", "ClaveB"));
        verify(users, never()).save(any());
    }

    @Test
    void cambiarContrasena_rechazaClaveIgualALaActual() {
        // Arrange
        AuthService servicio = servicioCon("http://localhost");
        UserAccount cuenta = new UserAccount("juan@ejemplo.com", "Juan Pérez", "hash", null);
        when(users.findByEmail("juan@ejemplo.com")).thenReturn(Optional.of(cuenta));
        when(encoder.matches("actual", "hash")).thenReturn(true);
        when(encoder.matches("actual", "hash")).thenReturn(true);

        // Act & Assert
        assertThrows(ResponseStatusException.class,
                () -> servicio.cambiarContrasena("juan@ejemplo.com", "actual", "actual", "actual"));
        verify(users, never()).save(any());
    }

    @Test
    void solicitarRecuperacion_devuelveEnlaceCuandoCanalSinConfigurar() {
        // Arrange
        AuthService servicio = servicioCon("http://localhost");
        UserAccount cuenta = new UserAccount("juan@ejemplo.com", "Juan Pérez", "hash", null);
        cuenta.setEnabled(true);
        when(users.findByEmail("juan@ejemplo.com").filter(UserAccount::isEnabled)).thenReturn(Optional.of(cuenta));
        when(tokens.findByUserAndUsedAtIsNull(cuenta)).thenReturn(java.util.List.of());

        // Act
        String enlace = servicio.solicitarRecuperacion("juan@ejemplo.com", "EMAIL");

        // Assert
        assertNotNull(enlace);
        assertTrue(enlace.startsWith("http://localhost/reset-password?token="));
        verify(tokens).save(any());
    }

    @Test
    void solicitarRecuperacion_devuelveNullCuandoCuentaNoExisteOEstaDeshabilitada() {
        // Arrange
        AuthService servicio = servicioCon("http://localhost");
        when(users.findByEmail("desconocido@ejemplo.com").filter(UserAccount::isEnabled))
                .thenReturn(Optional.empty());

        // Act
        String enlace = servicio.solicitarRecuperacion("desconocido@ejemplo.com", "EMAIL");

        // Assert
        assertNull(enlace);
        verify(tokens, never()).save(any());
    }

    @Test
    void solicitarRecuperacion_rechazaCanalNoRegistrado() {
        // Arrange
        AuthService servicio = servicioCon("http://localhost");
        RecoveryDeliveryStrategy sms = mock(RecoveryDeliveryStrategy.class);
        when(sms.supports("SMS")).thenReturn(false);
        AuthService servicioSms = new AuthService(users, tokens, encoder, userCreation,
                List.of(sms), audit, sesiones);

        // Act & Assert
        assertThrows(ResponseStatusException.class,
                () -> servicioSms.solicitarRecuperacion("juan@ejemplo.com", "SMS"));
    }

    @Test
    void tokenValido_devuelveTrueParaTokenNoUsadoYVigente() {
        // Arrange
        AuthService servicio = servicioCon("http://localhost");
        PasswordResetToken token = mock(PasswordResetToken.class);
        when(token.getUsedAt()).thenReturn(null);
        when(token.getExpiresAt()).thenReturn(Instant.now().plusSeconds(60));
        when(tokens.findByTokenHash(anyString())).thenReturn(Optional.of(token));

        // Act
        boolean valido = servicio.tokenValido("cualquierToken");

        // Assert
        assertTrue(valido);
    }

    @Test
    void tokenValido_devuelveFalseParaTokenNuloVacioOUsadoOVencido() {
        // Arrange
        AuthService servicio = servicioCon("http://localhost");
        PasswordResetToken usado = mock(PasswordResetToken.class);
        when(usado.getUsedAt()).thenReturn(Instant.now());
        PasswordResetToken vencido = mock(PasswordResetToken.class);
        when(vencido.getUsedAt()).thenReturn(null);
        when(vencido.getExpiresAt()).thenReturn(Instant.now().minusSeconds(1));

        when(tokens.findByTokenHash("usado")).thenReturn(Optional.of(usado));
        when(tokens.findByTokenHash("vencido")).thenReturn(Optional.of(vencido));
        when(tokens.findByTokenHash("inesistente")).thenReturn(Optional.empty());

        // Act & Assert
        assertFalse(servicio.tokenValido(null));
        assertFalse(servicio.tokenValido("   "));
        assertFalse(servicio.tokenValido("usado"));
        assertFalse(servicio.tokenValido("vencido"));
        assertFalse(servicio.tokenValido("inesistente"));
    }

    @Test
    void restablecer_actualizaContrasenaYConsumeToken() {
        // Arrange
        AuthService servicio = servicioCon("http://localhost");
        UserAccount cuenta = new UserAccount("juan@ejemplo.com", "Juan Pérez", "hashViejo", null);
        PasswordResetToken token = mock(PasswordResetToken.class);
        when(token.getUser()).thenReturn(cuenta);
        when(token.getUsedAt()).thenReturn(null);
        when(token.getExpiresAt()).thenReturn(Instant.now().plusSeconds(60));
        when(tokens.findByTokenHash(anyString())).thenReturn(Optional.of(token));
        when(encoder.matches("NuevaClave123!", "hashViejo")).thenReturn(false);
        when(encoder.encode("NuevaClave123!")).thenReturn("hashNuevo");

        // Act
        servicio.restablecer("raw", "NuevaClave123!", "NuevaClave123!");

        // Assert
        assertEquals("hashNuevo", cuenta.getPasswordHash());
        verify(users).save(cuenta);
        verify(token).markUsed();
        verify(tokens).save(token);
        verify(audit).recordPasswordChange("juan@ejemplo.com", false, "Contraseña restablecida con enlace de recuperación");
        verify(sesiones).expirarSesiones("juan@ejemplo.com");
    }

    @Test
    void restablecer_rechazaConfirmacionDistintaTokenInvalidoYClaveIgual() {
        // Arrange
        AuthService servicio = servicioCon("http://localhost");
        when(tokens.findByTokenHash("desconocido")).thenReturn(Optional.empty());

        // Confirmación distinta
        assertThrows(ResponseStatusException.class,
                () -> servicio.restablecer("raw", "ClaveA", "ClaveB"));

        // Token inexistente
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> servicio.restablecer("desconocido", "ClaveA", "ClaveA"));
        assertEquals(org.springframework.http.HttpStatus.BAD_REQUEST, ex.getStatusCode());

        // Clave igual a la actual
        UserAccount cuenta = new UserAccount("juan@ejemplo.com", "Juan Pérez", "hash", null);
        PasswordResetToken token = mock(PasswordResetToken.class);
        when(token.getUser()).thenReturn(cuenta);
        when(token.getUsedAt()).thenReturn(null);
        when(token.getExpiresAt()).thenReturn(Instant.now().plusSeconds(60));
        when(tokens.findByTokenHash("igual")).thenReturn(Optional.of(token));
        when(encoder.matches("ClaveA", "hash")).thenReturn(true);
        assertThrows(ResponseStatusException.class,
                () -> servicio.restablecer("igual", "ClaveA", "ClaveA"));

        verify(users, never()).save(any());
    }
}
