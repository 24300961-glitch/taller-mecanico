package mx.tallermecanico.app.auth;

import mx.tallermecanico.app.audit.AuditService;
import mx.tallermecanico.app.auth.strategy.StrategyAuthenticationProvider;
import mx.tallermecanico.app.auth.RateLimitService;
import mx.tallermecanico.app.config.SecurityConfig;
import mx.tallermecanico.app.qa.QaFixtures;
import mx.tallermecanico.app.seguridad.Permiso;
import mx.tallermecanico.app.seguridad.Rol;
import mx.tallermecanico.app.seguridad.RolRepository;
import mx.tallermecanico.app.seguridad.SesionService;
import mx.tallermecanico.app.usuarios.strategy.UserCreationService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Pruebas de permisos del panel administrativo con la cadena real de Spring Security
 * y @PreAuthorize activo. Valida que Recepcionista pueda operar cuentas normales pero
 * nunca cuentas administrativas, y que otros roles reciban 403.
 */
@WebMvcTest(AdminController.class)
@Import(SecurityConfig.class)
@DisplayName("Permisos de administración de usuarios")
class AdminControllerWebSecurityTest {

    private static final String EDITAR = "USUARIOS_EDITAR";
    private static final String SUSPENDER = "USUARIOS_SUSPENDER";
    private static final String CONSULTAR = "USUARIOS_CONSULTAR";
    private static final String ROLES_ASIGNAR = "ROLES_ASIGNAR";

    @Autowired MockMvc mvc;

    @MockitoBean UserRepository users;
    @MockitoBean RateLimitService rateLimit;
    @MockitoBean CodigoRespaldoService codigosRespaldo;
    @MockitoBean JdbcOperations jdbcOperations;
    @MockitoBean RolRepository roles;
    @MockitoBean AuditService audit;
    @MockitoBean SesionService sesiones;
    @MockitoBean UserCreationService userCreation;
    @MockitoBean StrategyAuthenticationProvider provider;

    private final Rol rolCliente = QaFixtures.rol(1L, "Cliente");
    private final Rol rolAdministrador = QaFixtures.rol(2L, "Administrador de taller", Permiso.ROLES_ASIGNAR);

    @Test
    @DisplayName("editar_recepcionistaSobreCuentaNormal_actualizaCon200")
    void editar_recepcionistaSobreCuentaNormal_actualizaCon200() throws Exception {
        // Arrange
        UserAccount objetivo = QaFixtures.usuario(7L, "cliente@correo.mx", rolCliente, true);
        when(users.findById(7L)).thenReturn(Optional.of(objetivo));
        when(users.existsByEmail("nuevo@correo.mx")).thenReturn(false);
        String cuerpo = """
                {"fullName":"Cliente Renombrado","email":"nuevo@correo.mx"}
                """;

        // Act / Assert
        mvc.perform(patch("/api/admin/usuarios/7").with(csrf())
                        .with(user("recepcion@taller.mx").authorities(new SimpleGrantedAuthority(EDITAR)))
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("nuevo@correo.mx"))
                .andExpect(jsonPath("$.fullName").value("Cliente Renombrado"));
        verify(users).save(objetivo);
        verify(sesiones).expirarSesiones("cliente@correo.mx");
    }

    @Test
    @DisplayName("editar_recepcionistaSobreCuentaAdministrativa_devuelve403")
    void editar_recepcionistaSobreCuentaAdministrativa_devuelve403() throws Exception {
        // Arrange
        UserAccount objetivo = QaFixtures.usuario(8L, "admin2@correo.mx", rolAdministrador, true);
        when(users.findById(8L)).thenReturn(Optional.of(objetivo));
        String cuerpo = """
                {"fullName":"Otro Nombre","email":"admin2@correo.mx"}
                """;

        // Act / Assert
        mvc.perform(patch("/api/admin/usuarios/8").with(csrf())
                        .with(user("recepcion@taller.mx").authorities(new SimpleGrantedAuthority(EDITAR)))
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Solo un administrador puede editar cuentas administrativas."));
    }

    @Test
    @DisplayName("editar_rolSinPermiso_devuelve403")
    void editar_rolSinPermiso_devuelve403() throws Exception {
        // Arrange
        String cuerpo = """
                {"fullName":"Otro Nombre","email":"otro@correo.mx"}
                """;

        // Act / Assert
        mvc.perform(patch("/api/admin/usuarios/7").with(csrf())
                        .with(user("mecanico@taller.mx").authorities(new SimpleGrantedAuthority("VEHICULOS_CONSULTAR")))
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("editar_correoDuplicado_devuelve409")
    void editar_correoDuplicado_devuelve409() throws Exception {
        // Arrange
        UserAccount objetivo = QaFixtures.usuario(7L, "cliente@correo.mx", rolCliente, true);
        when(users.findById(7L)).thenReturn(Optional.of(objetivo));
        when(users.existsByEmail("ocupado@correo.mx")).thenReturn(true);
        String cuerpo = """
                {"fullName":"Cliente","email":"ocupado@correo.mx"}
                """;

        // Act / Assert
        mvc.perform(patch("/api/admin/usuarios/7").with(csrf())
                        .with(user("recepcion@taller.mx").authorities(new SimpleGrantedAuthority(EDITAR)))
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("suspender_recepcionistaSobreCuentaNormal_suspendeCon200")
    void suspender_recepcionistaSobreCuentaNormal_suspendeCon200() throws Exception {
        // Arrange
        UserAccount objetivo = QaFixtures.usuario(7L, "cliente@correo.mx", rolCliente, true);
        when(users.findById(7L)).thenReturn(Optional.of(objetivo));

        // Act / Assert
        mvc.perform(patch("/api/admin/usuarios/7/suspender").with(csrf())
                        .with(user("recepcion@taller.mx").authorities(new SimpleGrantedAuthority(SUSPENDER))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false));
        verify(users).save(objetivo);
        verify(sesiones).expirarSesiones("cliente@correo.mx");
    }

    @Test
    @DisplayName("suspender_recepcionistaSobreCuentaAdministrativa_devuelve403")
    void suspender_recepcionistaSobreCuentaAdministrativa_devuelve403() throws Exception {
        // Arrange
        UserAccount objetivo = QaFixtures.usuario(8L, "admin2@correo.mx", rolAdministrador, true);
        when(users.findById(8L)).thenReturn(Optional.of(objetivo));

        // Act / Assert
        mvc.perform(patch("/api/admin/usuarios/8/suspender").with(csrf())
                        .with(user("recepcion@taller.mx").authorities(new SimpleGrantedAuthority(SUSPENDER))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message")
                        .value("Solo un administrador puede suspender o reactivar cuentas administrativas."));
    }

    @Test
    @DisplayName("suspender_rolSinPermiso_devuelve403")
    void suspender_rolSinPermiso_devuelve403() throws Exception {
        // Arrange / Act / Assert
        mvc.perform(patch("/api/admin/usuarios/7/suspender").with(csrf())
                        .with(user("mecanico@taller.mx").authorities(new SimpleGrantedAuthority("VEHICULOS_CONSULTAR"))))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("suspender_cuentaPropia_devuelve409")
    void suspender_cuentaPropia_devuelve409() throws Exception {
        // Arrange
        UserAccount objetivo = QaFixtures.usuario(9L, "admin@taller.mx", rolCliente, true);
        when(users.findById(9L)).thenReturn(Optional.of(objetivo));

        // Act / Assert
        mvc.perform(patch("/api/admin/usuarios/9/suspender").with(csrf())
                        .with(user("admin@taller.mx").authorities(new SimpleGrantedAuthority(SUSPENDER))))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("listar_conPermisoConsulta_devuelveCuentasCon200")
    void listar_conPermisoConsulta_devuelveCuentasCon200() throws Exception {
        // Arrange
        when(users.findAllByOrderByFullNameAsc())
                .thenReturn(List.of(QaFixtures.usuario(7L, "cliente@correo.mx", rolCliente, true)));

        // Act / Assert
        mvc.perform(get("/api/admin/usuarios")
                        .with(user("admin@taller.mx").authorities(new SimpleGrantedAuthority(CONSULTAR))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].email").value("cliente@correo.mx"));
    }

    @Test
    @DisplayName("listar_sinPermisoConsulta_devuelve403")
    void listar_sinPermisoConsulta_devuelve403() throws Exception {
        // Arrange / Act / Assert
        mvc.perform(get("/api/admin/usuarios")
                        .with(user("mecanico@taller.mx").authorities(new SimpleGrantedAuthority("CLIENTES_CONSULTAR"))))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("crear_sinPermisoRolesAsignar_devuelve403")
    void crear_sinPermisoRolesAsignar_devuelve403() throws Exception {
        // Arrange
        String cuerpo = """
                {"email":"nuevo@taller.mx","fullName":"Nuevo Usuario","password":"ClaveSegura123!",
                 "confirmPassword":"ClaveSegura123!","recoveryPhone":"","rolId":1}
                """;

        // Act / Assert
        mvc.perform(post("/api/admin/usuarios").with(csrf())
                        .with(user("recepcion@taller.mx").authorities(new SimpleGrantedAuthority(EDITAR)))
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("asignarRol_administrador_cambiaRolYExpiraSesiones")
    void asignarRol_administrador_cambiaRolYExpiraSesiones() throws Exception {
        // Arrange
        UserAccount objetivo = QaFixtures.usuario(7L, "cliente@correo.mx", rolCliente, true);
        Rol nuevo = QaFixtures.rol(3L, "Recepcionista", Permiso.CLIENTES_CONSULTAR);
        when(users.findById(7L)).thenReturn(Optional.of(objetivo));
        when(roles.findById(3L)).thenReturn(Optional.of(nuevo));
        String cuerpo = """
                {"rolId":3}
                """;

        // Act / Assert
        mvc.perform(patch("/api/admin/usuarios/7/rol").with(csrf())
                        .with(user("admin@taller.mx").authorities(new SimpleGrantedAuthority(ROLES_ASIGNAR)))
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rol").value("Recepcionista"));
        verify(users).save(objetivo);
        verify(sesiones).expirarSesiones("cliente@correo.mx");
    }

    @Test
    @DisplayName("crear_administrador_delegaEnEstrategiaDeRol")
    void crear_administrador_delegaEnEstrategiaDeRol() throws Exception {
        // Arrange
        UserAccount creado = QaFixtures.usuario(20L, "nuevo@taller.mx", rolCliente, true);
        when(userCreation.createForRole(any(), any(), any(), any(), any(), any())).thenReturn(creado);
        String cuerpo = """
                {"email":"nuevo@taller.mx","fullName":"Nuevo Usuario","password":"ClaveSegura123!",
                 "confirmPassword":"ClaveSegura123!","recoveryPhone":"","rolId":1}
                """;

        // Act / Assert
        mvc.perform(post("/api/admin/usuarios").with(csrf())
                        .with(user("admin@taller.mx").authorities(new SimpleGrantedAuthority(ROLES_ASIGNAR)))
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("nuevo@taller.mx"));
    }
}
