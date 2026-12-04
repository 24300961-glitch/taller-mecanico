package mx.tallermecanico.app.taller;

import mx.tallermecanico.app.audit.AuditService;
import mx.tallermecanico.app.auth.UserRepository;
import mx.tallermecanico.app.auth.RateLimitService;
import mx.tallermecanico.app.auth.strategy.StrategyAuthenticationProvider;
import mx.tallermecanico.app.config.SecurityConfig;
import mx.tallermecanico.app.error.NegocioException;
import mx.tallermecanico.app.qa.QaFixtures;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Pruebas HTTP de talleres: alta multipart, validaciones, borrado bloqueado y permisos. */
@WebMvcTest(TallerController.class)
@Import(SecurityConfig.class)
@DisplayName("Talleres HTTP: alta, validaciones y borrado bloqueado")
class TallerControllerWebTest {

    @Autowired MockMvc mvc;

    @MockitoBean TallerService service;
    @MockitoBean UserRepository users;
    @MockitoBean RateLimitService rateLimit;
    @MockitoBean mx.tallermecanico.app.auth.CodigoRespaldoService codigosRespaldo;
    @MockitoBean JdbcOperations jdbcOperations;
    @MockitoBean AuditService audit;
    @MockitoBean StrategyAuthenticationProvider provider;

    private MockMultipartHttpServletRequestBuilder alta(String rfc) {
        return (MockMultipartHttpServletRequestBuilder) multipart("/api/talleres")
                .param("nombre", "Taller Centro")
                .param("rfc", rfc)
                .param("email", "taller@correo.mx")
                .param("telefono", "5512345678")
                .param("calle", "Calle 1")
                .param("numero", "12")
                .param("colonia", "Centro")
                .param("codigoPostal", "01000")
                .param("municipio", "Alvaro Obregon")
                .param("estado", "Ciudad de Mexico")
                .param("activo", "true");
    }

    @Test
    @DisplayName("registrar_multipartValido_devuelve201")
    void registrar_multipartValido_devuelve201() throws Exception {
        // Arrange
        when(service.registrar(any(TallerRequest.class), nullable(org.springframework.web.multipart.MultipartFile.class)))
                .thenReturn(QaFixtures.taller(3L, "taller centro", true));

        // Act / Assert
        mvc.perform(alta("ABC010101AB1").with(csrf())
                        .with(user("admin@taller.mx")
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMINISTRADOR_DE_TALLER"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(3))
                .andExpect(jsonPath("$.nombre").value("taller centro"))
                .andExpect(jsonPath("$.insertado").value(true));
    }

    @Test
    @DisplayName("registrar_multipartConFoto_entregaArchivoAlServicio")
    void registrar_multipartConFoto_entregaArchivoAlServicio() throws Exception {
        // Arrange
        when(service.registrar(any(TallerRequest.class), any(org.springframework.web.multipart.MultipartFile.class)))
                .thenReturn(QaFixtures.taller(3L, "taller centro", true));
        MockMultipartFile foto = new MockMultipartFile("foto", "taller.png", "image/png",
                new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A});

        // Act / Assert
        mvc.perform(alta("ABC010101AB1").file(foto).with(csrf())
                        .with(user("admin@taller.mx")
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMINISTRADOR_DE_TALLER"))))
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("registrar_rfcInvalido_devuelve400")
    void registrar_rfcInvalido_devuelve400() throws Exception {
        // Arrange / Act / Assert
        mvc.perform(alta("ABC").with(csrf())
                        .with(user("admin@taller.mx")
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMINISTRADOR_DE_TALLER"))))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("registrar_sinRolAdministrador_devuelve403")
    void registrar_sinRolAdministrador_devuelve403() throws Exception {
        // Arrange / Act / Assert
        mvc.perform(alta("ABC010101AB1").with(csrf())
                        .with(user("recepcion@taller.mx")
                                .authorities(new SimpleGrantedAuthority("CLIENTES_REGISTRAR"))))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("listar_administrador_incluyeInactivosCon200")
    void listar_administrador_incluyeInactivosCon200() throws Exception {
        // Arrange
        when(service.consultar(true)).thenReturn(List.of(QaFixtures.taller(3L, "taller centro", false)));

        // Act / Assert
        mvc.perform(get("/api/talleres")
                        .with(user("admin@taller.mx")
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMINISTRADOR_DE_TALLER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].activo").value(false));
    }

    @Test
    @DisplayName("listar_sinRolAdministrador_devuelve403")
    void listar_sinRolAdministrador_devuelve403() throws Exception {
        // Arrange / Act / Assert
        mvc.perform(get("/api/talleres")
                        .with(user("recepcion@taller.mx")
                                .authorities(new SimpleGrantedAuthority("CLIENTES_CONSULTAR"))))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("activos_conPermisoClientesRegistrar_devuelveOpcionesCon200")
    void activos_conPermisoClientesRegistrar_devuelveOpcionesCon200() throws Exception {
        // Arrange
        when(service.consultar(false)).thenReturn(List.of(QaFixtures.taller(3L, "taller centro", true)));

        // Act / Assert
        mvc.perform(get("/api/talleres/activos")
                        .with(user("recepcion@taller.mx")
                                .authorities(new SimpleGrantedAuthority("CLIENTES_REGISTRAR"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].nombre").value("taller centro"));
    }

    @Test
    @DisplayName("eliminar_tallerExistente_devuelve409SinBorradoFisico")
    void eliminar_tallerExistente_devuelve409SinBorradoFisico() throws Exception {
        // Arrange
        doThrow(new NegocioException(HttpStatus.CONFLICT,
                "El taller \"Taller Centro\" no se puede borrar. Cambia su estatus a inactivo."))
                .when(service).eliminar(3L);

        // Act / Assert
        mvc.perform(delete("/api/talleres/3").with(csrf())
                        .with(user("admin@taller.mx")
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMINISTRADOR_DE_TALLER"))))
                .andExpect(status().isConflict());
    }
}
