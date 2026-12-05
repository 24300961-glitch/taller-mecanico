package mx.tallermecanico.app.auth;

import mx.tallermecanico.app.error.NegocioException;
import mx.tallermecanico.app.seguridad.SeguridadProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Pruebas del controlador de autenticación con repositorios y servicios mockeados. */
@ExtendWith(MockitoExtension.class)
class AuthControllerTest {

    @Mock AuthService auth;
    @Mock UserRepository users;
    @Mock SeguridadProperties seguridad;
    @Mock RateLimitService rateLimit;
    @Mock CodigoAccesoService codigosAcceso;

    private AuthController controlador() {
        return new AuthController(auth, users, seguridad, rateLimit, codigosAcceso,
                mock(CodigoRespaldoService.class), mock(PasskeyMfaService.class),
                mock(org.springframework.security.web.context.SecurityContextRepository.class));
    }

    @Test
    void csrf_devuelveTokenYNombreDeCabecera() {
        // Arrange
        CsrfToken token = mock(CsrfToken.class);
        when(token.getToken()).thenReturn("abc123");
        when(token.getHeaderName()).thenReturn("X-CSRF-TOKEN");

        // Act
        Map<String, String> resultado = controlador().csrf(token);

        // Assert
        assertEquals("abc123", resultado.get("token"));
        assertEquals("X-CSRF-TOKEN", resultado.get("header"));
    }

    @Test
    void registroInfo_devuelveRolDeRegistroPublico() {
        // Arrange
        when(seguridad.getRolRegistroPublico()).thenReturn("CLIENTE");

        // Act
        Map<String, String> resultado = controlador().registroInfo();

        // Assert
        assertEquals("CLIENTE", resultado.get("rolRegistro"));
    }

    @Test
    void me_devuelvePerfilDelUsuarioAutenticado() {
        // Arrange
        org.springframework.security.core.Authentication authentication = mock(org.springframework.security.core.Authentication.class);
        when(authentication.getName()).thenReturn("juan@ejemplo.com");

        UserAccount cuenta = new UserAccount("juan@ejemplo.com", "Juan Pérez", "hash", null);
        when(users.findByEmail("juan@ejemplo.com")).thenReturn(java.util.Optional.of(cuenta));

        // Act
        Map<String, Object> resultado = controlador().me(authentication);

        // Assert
        assertEquals("juan@ejemplo.com", resultado.get("email"));
        assertEquals("Juan Pérez", resultado.get("fullName"));
        assertNull(resultado.get("rol"));
    }

    @Test
    void me_lanza401CuandoCuentaYaNoExiste() {
        // Arrange
        org.springframework.security.core.Authentication authentication = mock(org.springframework.security.core.Authentication.class);
        when(authentication.getName()).thenReturn("desconocido@ejemplo.com");
        when(users.findByEmail("desconocido@ejemplo.com")).thenReturn(java.util.Optional.empty());

        // Act & Assert
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> controlador().me(authentication));
        assertEquals(org.springframework.http.HttpStatus.UNAUTHORIZED, ex.getStatusCode());
    }

    @Test
    void register_rechazaCuandoYaHaySesionIniciada() {
        // Arrange
        org.springframework.security.core.Authentication authentication = mock(org.springframework.security.core.Authentication.class);
        when(authentication.isAuthenticated()).thenReturn(true);
        when(authentication.getPrincipal()).thenReturn("juan");

        AuthController.RegisterRequest request = new AuthController.RegisterRequest(
                "juan@ejemplo.com", "Juan Pérez", "Abcdef123!", "Abcdef123!", "+525512345678");

        // Act & Assert
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> controlador().register(request, authentication));
        assertEquals(org.springframework.http.HttpStatus.CONFLICT, ex.getStatusCode());
        verifyNoInteractions(auth);
    }

    @Test
    void register_delegaEnAuthServiceCuandoNoHaySesion() {
        // Arrange
        AuthController.RegisterRequest request = new AuthController.RegisterRequest(
                "juan@ejemplo.com", "Juan Pérez", "Abcdef123!", "Abcdef123!", "+525512345678");
        when(auth.registrar("juan@ejemplo.com", "Juan Pérez", "Abcdef123!", "Abcdef123!", "+525512345678"))
                .thenReturn(new UserAccount("juan@ejemplo.com", "Juan Pérez", "hash", null));

        // Act
        Map<String, String> resultado = controlador().register(request, null);

        // Assert
        assertEquals("Cuenta creada correctamente. Inicia sesión con tu correo y contraseña.", resultado.get("message"));
        verify(auth).registrar("juan@ejemplo.com", "Juan Pérez", "Abcdef123!", "Abcdef123!", "+525512345678");
    }
}
