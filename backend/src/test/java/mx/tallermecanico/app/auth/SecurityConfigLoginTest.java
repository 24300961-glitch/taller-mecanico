package mx.tallermecanico.app.auth;

import mx.tallermecanico.app.config.SecurityConfig;
import mx.tallermecanico.app.seguridad.Permiso;
import mx.tallermecanico.app.seguridad.Rol;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Pruebas de la resoluci�n de cuentas al iniciar sesi�n (login), sin base de datos.
 * El m�todo userDetailsService es package-private en SecurityConfig, por lo que se
 * invoca por reflexi�n; el resultado es una interfaz p�blica (UserDetailsService). */
@ExtendWith(MockitoExtension.class)
class SecurityConfigLoginTest {

    @Mock UserRepository users;

    private UserDetailsService servicioDeLogin(SecurityConfig config) throws Exception {
        var metodo = SecurityConfig.class.getDeclaredMethod("userDetailsService", UserRepository.class);
        metodo.setAccessible(true);
        return (UserDetailsService) metodo.invoke(config, users);
    }

    @Test
    void userDetailsService_devuelveUsuarioConAutoridadesCuandoCuentaEstaHabilitada() throws Exception {
        // Arrange
        Rol rol = new Rol("Administrador");
        rol.otorgar(Set.of(Permiso.USUARIOS_CONSULTAR, Permiso.ROLES_ASIGNAR));
        UserAccount cuenta = new UserAccount("juan@ejemplo.com", "Juan Pérez", "hash", rol);
        cuenta.setEnabled(true);
        when(users.findByEmail("juan@ejemplo.com")).thenReturn(Optional.of(cuenta));

        SecurityConfig config = new SecurityConfig();
        UserDetails servicio = servicioDeLogin(config).loadUserByUsername("JUAN@EJEMPLO.COM");

        // Act & Assert
        assertNotNull(servicio);
        assertTrue(servicio.isEnabled());
        assertTrue(servicio.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMINISTRADOR".equals(a.getAuthority())));
        assertTrue(servicio.getAuthorities().stream()
                .anyMatch(a -> "USUARIOS_CONSULTAR".equals(a.getAuthority())));
        assertTrue(servicio.getAuthorities().stream()
                .anyMatch(a -> "ROLES_ASIGNAR".equals(a.getAuthority())));
        assertEquals("hash", ((User) servicio).getPassword());
    }

    @Test
    void userDetailsService_devuelveUsuarioDeshabilitadoCuandoCuentaEstaSuspendida() throws Exception {
        // Arrange
        UserAccount cuenta = new UserAccount("juan@ejemplo.com", "Juan Pérez", "hash", null);
        cuenta.setEnabled(false);
        when(users.findByEmail("juan@ejemplo.com")).thenReturn(Optional.of(cuenta));

        SecurityConfig config = new SecurityConfig();
        UserDetails servicio = servicioDeLogin(config).loadUserByUsername("juan@ejemplo.com");

        // Act & Assert
        assertFalse(servicio.isEnabled());
    }

    @Test
    void userDetailsService_lanzaExcepcionCuandoCuentaNoExiste() throws Exception {
        // Arrange
        when(users.findByEmail("noexiste@ejemplo.com")).thenReturn(Optional.empty());
        SecurityConfig config = new SecurityConfig();

        // Act & Assert
        assertThrows(UsernameNotFoundException.class,
                () -> servicioDeLogin(config).loadUserByUsername("noexiste@ejemplo.com"));
    }
}
