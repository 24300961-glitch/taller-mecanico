package mx.tallermecanico.app.auth;

import mx.tallermecanico.app.audit.AuditService;
import mx.tallermecanico.app.seguridad.Permiso;
import mx.tallermecanico.app.seguridad.Rol;
import mx.tallermecanico.app.seguridad.RolRepository;
import mx.tallermecanico.app.seguridad.SesionService;
import mx.tallermecanico.app.usuarios.strategy.UserCreationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Pruebas de suspensión y reactivación de usuarios (enabled = false, sin borrado físico). */
@ExtendWith(MockitoExtension.class)
class AdminControllerTest {

    @Mock UserRepository users;
    @Mock RolRepository roles;
    @Mock AuditService audit;
    @Mock SesionService sesiones;
    @Mock UserCreationService userCreation;

    private Rol rolSinPermisos() {
        Rol rol = new Rol("Cliente");
        return rol;
    }

    private Rol rolAdministrador() {
        Rol rol = new Rol("Administrador");
        rol.otorgar(Set.of(Permiso.ROLES_CREAR, Permiso.ROLES_ASIGNAR));
        return rol;
    }

    private Authentication autenticacionConPermiso(String email, String... autoridades) {
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(email, null);
        // Fuerza las autoridades independientemente del principal
        return new UsernamePasswordAuthenticationToken(email, null,
                List.of(autoridades).stream().map(SimpleGrantedAuthority::new).toList());
    }

    private AdminController controlador() {
        return new AdminController(users, roles, audit, sesiones, userCreation);
    }

    @Test
    void suspender_cambiaEnabledAFalseYGuardaSinBorrarFisicamente() {
        // Arrange
        Long id = 1L;
        UserAccount cuenta = new UserAccount("juan@ejemplo.com", "Juan Pérez", "hash", rolSinPermisos());
        cuenta.setEnabled(true);
        when(users.findById(id)).thenReturn(Optional.of(cuenta));
        Authentication auth = autenticacionConPermiso("admin@ejemplo.com");

        // Act
        java.util.Map<String, Object> resultado = controlador().suspender(id, auth);

        // Assert
        assertFalse(cuenta.isEnabled());
        assertFalse((Boolean) resultado.get("enabled"));
        verify(users).save(cuenta);
        verify(users, never()).delete(cuenta);
        verify(users, never()).deleteById(any());
        verify(sesiones).expirarSesiones("juan@ejemplo.com");
        verify(audit).record("USER_ACCOUNT", null, "USUARIO_SUSPENDIDO", "juan@ejemplo.com", "estado=suspendido");
    }

    @Test
    void reactivar_cambiaEnabledATrueYGuardaSinBorrarFisicamente() {
        // Arrange
        Long id = 1L;
        UserAccount cuenta = new UserAccount("juan@ejemplo.com", "Juan Pérez", "hash", rolSinPermisos());
        cuenta.setEnabled(false);
        when(users.findById(id)).thenReturn(Optional.of(cuenta));
        Authentication auth = autenticacionConPermiso("admin@ejemplo.com");

        // Act
        java.util.Map<String, Object> resultado = controlador().reactivar(id, auth);

        // Assert
        assertTrue(cuenta.isEnabled());
        assertTrue((Boolean) resultado.get("enabled"));
        verify(users).save(cuenta);
        verify(users, never()).delete(cuenta);
        verify(users, never()).deleteById(any());
        verify(sesiones, never()).expirarSesiones(any());
        verify(audit).record("USER_ACCOUNT", null, "USUARIO_REACTIVADO", "juan@ejemplo.com", "estado=activo");
    }

    @Test
    void suspender_rechazaCuentaYaSuspendida() {
        // Arrange
        UserAccount cuenta = new UserAccount("juan@ejemplo.com", "Juan Pérez", "hash", rolSinPermisos());
        cuenta.setEnabled(false);
        when(users.findById(1L)).thenReturn(Optional.of(cuenta));
        Authentication auth = autenticacionConPermiso("admin@ejemplo.com");

        // Act & Assert
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> controlador().suspender(1L, auth));
        assertEquals(org.springframework.http.HttpStatus.CONFLICT, ex.getStatusCode());
    }

    @Test
    void reactivar_rechazaCuentaYaActiva() {
        // Arrange
        UserAccount cuenta = new UserAccount("juan@ejemplo.com", "Juan Pérez", "hash", rolSinPermisos());
        cuenta.setEnabled(true);
        when(users.findById(1L)).thenReturn(Optional.of(cuenta));
        Authentication auth = autenticacionConPermiso("admin@ejemplo.com");

        // Act & Assert
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> controlador().reactivar(1L, auth));
        assertEquals(org.springframework.http.HttpStatus.CONFLICT, ex.getStatusCode());
    }

    @Test
    void suspender_rechazaSuspenderCuentaPropia() {
        // Arrange
        UserAccount cuenta = new UserAccount("admin@ejemplo.com", "Admin", "hash", rolSinPermisos());
        cuenta.setEnabled(true);
        when(users.findById(1L)).thenReturn(Optional.of(cuenta));
        Authentication auth = autenticacionConPermiso("admin@ejemplo.com");

        // Act & Assert
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> controlador().suspender(1L, auth));
        assertEquals(org.springframework.http.HttpStatus.CONFLICT, ex.getStatusCode());
    }

    @Test
    void suspender_rechazaCuandoEsUltimoAdministrador() {
        // Arrange
        UserAccount cuenta = new UserAccount("juan@ejemplo.com", "Juan Pérez", "hash", rolAdministrador());
        cuenta.setEnabled(true);
        when(users.findById(1L)).thenReturn(Optional.of(cuenta));
        when(users.contarActivosConPermiso(Permiso.ROLES_CREAR)).thenReturn(1L);
        Authentication auth = autenticacionConPermiso("otro@ejemplo.com", "ROLES_ASIGNAR");

        // Act & Assert
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> controlador().suspender(1L, auth));
        assertEquals(org.springframework.http.HttpStatus.CONFLICT, ex.getStatusCode());
    }

    @Test
    void suspender_devuelve403CuandoNoTienePermisoRolAsignarYCuentaEsAdministrativa() {
        // Arrange
        UserAccount cuenta = new UserAccount("juan@ejemplo.com", "Juan Pérez", "hash", rolAdministrador());
        cuenta.setEnabled(true);
        when(users.findById(1L)).thenReturn(Optional.of(cuenta));
        Authentication auth = autenticacionConPermiso("otro@ejemplo.com"); // sin ROLES_ASIGNAR

        // Act & Assert
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> controlador().suspender(1L, auth));
        assertEquals(org.springframework.http.HttpStatus.FORBIDDEN, ex.getStatusCode());
    }

    @Test
    void suspender_devuelve404CuandoCuentaNoExiste() {
        // Arrange
        when(users.findById(99L)).thenReturn(Optional.empty());
        Authentication auth = autenticacionConPermiso("admin@ejemplo.com");

        // Act & Assert
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> controlador().suspender(99L, auth));
        assertEquals(org.springframework.http.HttpStatus.NOT_FOUND, ex.getStatusCode());
    }
}
