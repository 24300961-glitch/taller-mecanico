package mx.tallermecanico.app.clientes;

import com.fasterxml.jackson.databind.ObjectMapper;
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
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Pruebas HTTP del módulo de clientes: alta, validaciones, duplicado y permisos. */
@WebMvcTest(ClienteController.class)
@Import(SecurityConfig.class)
@DisplayName("Clientes HTTP: alta, validaciones y permisos")
class ClienteControllerWebTest {

    private static final String REGISTRAR = "CLIENTES_REGISTRAR";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    @MockitoBean ClienteService service;
    @MockitoBean UserRepository users;
    @MockitoBean RateLimitService rateLimit;
    @MockitoBean mx.tallermecanico.app.auth.CodigoRespaldoService codigosRespaldo;
    @MockitoBean JdbcOperations jdbcOperations;
    @MockitoBean AuditService audit;
    @MockitoBean StrategyAuthenticationProvider provider;

    @Test
    @DisplayName("registrar_datosValidos_devuelve201")
    void registrar_datosValidos_devuelve201() throws Exception {
        // Arrange
        Cliente creado = QaFixtures.cliente(5L, "ana@correo.mx");
        when(service.registrar(any(ClienteRequest.class))).thenReturn(creado);
        String cuerpo = json.writeValueAsString(QaFixtures.requestCliente("ana@correo.mx"));

        // Act / Assert
        mvc.perform(post("/api/clientes").with(csrf())
                        .with(user("recepcion@taller.mx").authorities(new SimpleGrantedAuthority(REGISTRAR)))
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(5))
                .andExpect(jsonPath("$.email").value("ana@correo.mx"))
                .andExpect(jsonPath("$.activo").value(true));
        verify(service).registrar(any(ClienteRequest.class));
    }

    @Test
    @DisplayName("registrar_nombreVacio_devuelve400ConErrores")
    void registrar_nombreVacio_devuelve400ConErrores() throws Exception {
        // Arrange
        ClienteRequest invalido = new ClienteRequest("", "Lopez", "Garcia", "55 1234 5678", null, null, null,
                null, null, "ana@correo.mx", null, null, "Calle 1", "12", "Centro", "01000",
                "Alvaro Obregon", "Ciudad de Mexico", false, List.of(1L));
        String cuerpo = json.writeValueAsString(invalido);

        // Act / Assert
        mvc.perform(post("/api/clientes").with(csrf())
                        .with(user("recepcion@taller.mx").authorities(new SimpleGrantedAuthority(REGISTRAR)))
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.nombre").exists());
    }

    @Test
    @DisplayName("registrar_correoDuplicado_devuelve409ConCodigo")
    void registrar_correoDuplicado_devuelve409ConCodigo() throws Exception {
        // Arrange
        when(service.registrar(any(ClienteRequest.class))).thenThrow(new NegocioException(
                HttpStatus.CONFLICT, "Ya existe un cliente con el correo electrónico ana@correo.mx.",
                Map.of("codigo", "CLIENTE_DUPLICADO", "clienteExistente", Map.of("id", 9, "nombreCompleto", "Ana Lopez"))));
        String cuerpo = json.writeValueAsString(QaFixtures.requestCliente("ana@correo.mx"));

        // Act / Assert
        mvc.perform(post("/api/clientes").with(csrf())
                        .with(user("recepcion@taller.mx").authorities(new SimpleGrantedAuthority(REGISTRAR)))
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("CLIENTE_DUPLICADO"));
    }

    @Test
    @DisplayName("alta_sinTalleresActivos_devuelve409")
    void alta_sinTalleresActivos_devuelve409() throws Exception {
        // Arrange
        when(service.talleresActivos()).thenReturn(List.of());

        // Act / Assert
        mvc.perform(get("/api/clientes/alta")
                        .with(user("recepcion@taller.mx").authorities(new SimpleGrantedAuthority(REGISTRAR))))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("alta_conTalleresActivos_devuelveOpcionesCon200")
    void alta_conTalleresActivos_devuelveOpcionesCon200() throws Exception {
        // Arrange
        when(service.talleresActivos()).thenReturn(List.of(QaFixtures.taller(1L, "Taller Centro", true)));

        // Act / Assert
        mvc.perform(get("/api/clientes/alta")
                        .with(user("recepcion@taller.mx").authorities(new SimpleGrantedAuthority(REGISTRAR))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.permitido").value(true))
                .andExpect(jsonPath("$.talleres[0].nombre").value("Taller Centro"));
    }

    @Test
    @DisplayName("consultar_conRolRecepcionista_devuelveListadoCon200")
    void consultar_conRolRecepcionista_devuelveListadoCon200() throws Exception {
        // Arrange
        when(service.consultar(isNull(), eq(false)))
                .thenReturn(List.of(QaFixtures.cliente(5L, "ana@correo.mx")));

        // Act / Assert
        mvc.perform(get("/api/clientes")
                        .with(user("recepcion@taller.mx")
                                .authorities(new SimpleGrantedAuthority("ROLE_RECEPCIONISTA"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].nombreCompleto").value("ana lopez garcia"));
    }

    @Test
    @DisplayName("consultar_conPermisoRegistrarSolamente_devuelve403")
    void consultar_conPermisoRegistrarSolamente_devuelve403() throws Exception {
        // Arrange / Act / Assert
        mvc.perform(get("/api/clientes")
                        .with(user("recepcion@taller.mx").authorities(new SimpleGrantedAuthority(REGISTRAR))))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("pagina_sinParametros_usaPaginaCeroYTamanoDiez")
    void pagina_sinParametros_usaPaginaCeroYTamanoDiez() throws Exception {
        // Arrange
        when(service.consultarPagina(isNull(), eq(false), eq(0), eq(10)))
                .thenReturn(new PageImpl<>(List.of(QaFixtures.cliente(5L, "ana@correo.mx")),
                        PageRequest.of(0, 10), 1));

        // Act / Assert
        mvc.perform(get("/api/clientes/pagina")
                        .with(user("admin@taller.mx")
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMINISTRADOR_DE_TALLER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElementos").value(1))
                .andExpect(jsonPath("$.tamano").value(10))
                .andExpect(jsonPath("$.contenido[0].id").value(5));
    }

    @Test
    @DisplayName("desactivar_motivoCorto_devuelve400")
    void desactivar_motivoCorto_devuelve400() throws Exception {
        // Arrange / Act / Assert
        mvc.perform(patch("/api/clientes/5/desactivar").with(csrf())
                        .with(user("recepcion@taller.mx")
                                .authorities(new SimpleGrantedAuthority("ROLE_RECEPCIONISTA")))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"abc\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("desactivar_motivoValido_devuelve200SinBorrarCliente")
    void desactivar_motivoValido_devuelve200SinBorrarCliente() throws Exception {
        // Arrange
        when(service.desactivar(5L, "Cliente moroso")).thenReturn(QaFixtures.clienteInactivo(5L, "ana@correo.mx"));

        // Act / Assert
        mvc.perform(patch("/api/clientes/5/desactivar").with(csrf())
                        .with(user("recepcion@taller.mx")
                                .authorities(new SimpleGrantedAuthority("ROLE_RECEPCIONISTA")))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"Cliente moroso\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(false));
        verify(service).desactivar(5L, "Cliente moroso");
    }
}
