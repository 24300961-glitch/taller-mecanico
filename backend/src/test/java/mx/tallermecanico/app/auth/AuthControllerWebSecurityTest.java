package mx.tallermecanico.app.auth;

import mx.tallermecanico.app.audit.AuditService;
import mx.tallermecanico.app.auth.strategy.AutenticacionStrategy;
import mx.tallermecanico.app.auth.strategy.EstrategiaPasswordPorRol;
import mx.tallermecanico.app.auth.strategy.StrategyAuthenticationProvider;
import mx.tallermecanico.app.config.SecurityConfig;
import mx.tallermecanico.app.qa.QaFixtures;
import mx.tallermecanico.app.seguridad.Permiso;
import mx.tallermecanico.app.seguridad.Rol;
import mx.tallermecanico.app.seguridad.SeguridadProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Pruebas de extremo a extremo del módulo HTTP de autenticación: cadena real de Spring Security
 * configurada en SecurityConfig, CSRF, login por formulario y perfil de sesión.
 * No usa base de datos: repositorios y auditoría están mockeados.
 */
@WebMvcTest(AuthController.class)
@Import({SecurityConfig.class, AuthControllerWebSecurityTest.ProveedorReal.class})
@DisplayName("Autenticación HTTP: login, CSRF y perfil")
class AuthControllerWebSecurityTest {

    private static final String CLAVE = "ClaveSegura123!";
    private static final String CORREO_ADMIN = "admin@taller.mx";

    @Autowired MockMvc mvc;
    @Autowired PasswordEncoder encoder;

    @MockitoBean AuthService authService;
    @MockitoBean UserRepository users;
    @MockitoBean SeguridadProperties seguridad;
    @MockitoBean AuditService audit;
    @MockitoBean RateLimitService rateLimit;
    @MockitoBean JdbcOperations jdbcOperations;
    @MockitoBean CodigoAccesoService codigosAcceso;
    @MockitoBean CodigoRespaldoService codigosRespaldo;
    @MockitoBean PasskeyMfaService passkeyMfa;

    private UserAccount admin;

    @BeforeEach
    void preparar() {
        Rol rolAdmin = QaFixtures.rol(1L, "Administrador de taller", Permiso.ROLES_ASIGNAR, Permiso.USUARIOS_CONSULTAR);
        admin = QaFixtures.usuario(10L, CORREO_ADMIN, rolAdmin, true);
        admin.updatePasswordHash(encoder.encode(CLAVE));
        when(users.findByEmail(CORREO_ADMIN)).thenReturn(Optional.of(admin));
    }

    @Test
    @DisplayName("csrf_sinSesion_devuelveTokenYCabecera")
    void csrf_sinSesion_devuelveTokenYCabecera() throws Exception {
        // Arrange / Act / Assert
        mvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.header").value("X-CSRF-TOKEN"));
    }

    @Test
    @DisplayName("register_sinTokenCsrf_esRechazadoCon403")
    void register_sinTokenCsrf_esRechazadoCon403() throws Exception {
        // Arrange
        String cuerpo = """
                {"email":"nuevo@taller.mx","fullName":"Ana Lopez","password":"%s","confirmPassword":"%s","recoveryPhone":""}
                """.formatted(CLAVE, CLAVE);

        // Act / Assert
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("register_conTokenCsrf_creaCuentaCon201")
    void register_conTokenCsrf_creaCuentaCon201() throws Exception {
        // Arrange
        String cuerpo = """
                {"email":"nuevo@taller.mx","fullName":"Ana Lopez","password":"%s","confirmPassword":"%s","recoveryPhone":"+525512345678"}
                """.formatted(CLAVE, CLAVE);

        // Act / Assert
        mvc.perform(post("/api/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.redirect").value("/login?registro=ok"));
        verify(authService).registrar("nuevo@taller.mx", "Ana Lopez", CLAVE, CLAVE, "+525512345678");
    }

    @Test
    @DisplayName("register_sinTelefono_esRechazadoCon400")
    void register_sinTelefono_esRechazadoCon400() throws Exception {
        // Arrange
        String cuerpo = """
                {"email":"sin.telefono@taller.mx","fullName":"Ana Lopez","password":"%s","confirmPassword":"%s","recoveryPhone":""}
                """.formatted(CLAVE, CLAVE);

        // Act / Assert
        mvc.perform(post("/api/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isBadRequest());
        verify(authService, never()).registrar(anyString(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    @DisplayName("login_credencialesCorrectas_pideWindowsHello")
    void login_credencialesCorrectas_pideWindowsHello() throws Exception {
        // Arrange / Act / Assert
        mvc.perform(post("/login").param("email", CORREO_ADMIN).param("password", CLAVE).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?windowsHello=true"));
        verify(rateLimit).limpiar(CORREO_ADMIN, "EMAIL");
        verify(rateLimit).limpiar(anyString(), eq("IP"));
    }

    @Test
    @DisplayName("login_contrasenaIncorrecta_redirigeConErrorDeCredenciales")
    void login_contrasenaIncorrecta_redirigeConErrorDeCredenciales() throws Exception {
        // Arrange / Act / Assert
        mvc.perform(post("/login").param("email", CORREO_ADMIN).param("password", "ClaveEquivocada123!").with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?error=credenciales"));
        verify(rateLimit).registrarFallido(CORREO_ADMIN, "EMAIL");
        verify(rateLimit).registrarFallido(anyString(), eq("IP"));
    }

    @Test
    @DisplayName("login_quintoIntentoFallido_bloqueaDuranteTreintaMinutos")
    void login_quintoIntentoFallido_bloqueaDuranteTreintaMinutos() throws Exception {
        when(rateLimit.registrarFallido(CORREO_ADMIN, "EMAIL")).thenReturn(true);

        mvc.perform(post("/login").param("email", CORREO_ADMIN).param("password", "ClaveEquivocada123!").with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?error=bloqueada"));
    }

    @Test
    @DisplayName("login_cuentaSuspendida_redirigeConErrorDesactivada")
    void login_cuentaSuspendida_redirigeConErrorDesactivada() throws Exception {
        // Arrange
        UserAccount suspendida = QaFixtures.usuario(11L, "suspendida@taller.mx", admin.getRol(), false);
        suspendida.updatePasswordHash(encoder.encode(CLAVE));
        when(users.findByEmail("suspendida@taller.mx")).thenReturn(Optional.of(suspendida));

        // Act / Assert
        mvc.perform(post("/login").param("email", "suspendida@taller.mx").param("password", CLAVE).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?error=desactivada"));
    }

    @Test
    @DisplayName("me_conSesion_devuelvePerfilYPermisosSinPrefijoRole")
    void me_conSesion_devuelvePerfilYPermisosSinPrefijoRole() throws Exception {
        // Arrange / Act / Assert
        mvc.perform(get("/api/auth/me").with(user(CORREO_ADMIN)
                        .authorities(new SimpleGrantedAuthority("ROLE_ADMINISTRADOR_DE_TALLER"),
                                new SimpleGrantedAuthority("USUARIOS_CONSULTAR"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(CORREO_ADMIN))
                .andExpect(jsonPath("$.rol").value("Administrador de taller"))
                .andExpect(jsonPath("$.permisos[0]").value("USUARIOS_CONSULTAR"));
    }

    @Test
    @DisplayName("me_sinSesion_devuelve401Json")
    void me_sinSesion_devuelve401Json() throws Exception {
        // Arrange / Act / Assert
        mvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON));
    }

    /** Proveedor de autenticación real con la estrategia BCrypt para el rol administrador. */
    @TestConfiguration
    static class ProveedorReal {

        @Bean
        StrategyAuthenticationProvider strategyAuthenticationProvider(UserDetailsService userDetailsService,
                                                                     PasswordEncoder encoder) {
            List<AutenticacionStrategy> base =
                    List.of(new EstrategiaPasswordPorRol("ROLE_ADMINISTRADOR_DE_TALLER", encoder));
            return new StrategyAuthenticationProvider(userDetailsService, base, new ProveedorVacio());
        }
    }

    /** ObjectProvider sin estrategias adicionales para el proveedor de prueba. */
    static class ProveedorVacio implements ObjectProvider<AutenticacionStrategy> {
        @Override public AutenticacionStrategy getObject() { throw new NoSuchElementException(); }
        @Override public AutenticacionStrategy getIfAvailable() { return null; }
        @Override public AutenticacionStrategy getIfUnique() { return null; }
        @Override public Iterator<AutenticacionStrategy> iterator() { return Collections.emptyIterator(); }
        @Override public java.util.stream.Stream<AutenticacionStrategy> stream() { return java.util.stream.Stream.empty(); }
    }
}
