package mx.tallermecanico.app.catalogos;

import mx.tallermecanico.app.audit.AuditService;
import mx.tallermecanico.app.auth.UserRepository;
import mx.tallermecanico.app.auth.RateLimitService;
import mx.tallermecanico.app.auth.strategy.StrategyAuthenticationProvider;
import mx.tallermecanico.app.config.SecurityConfig;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Pruebas HTTP del catálogo global de estatus y su alias. */
@WebMvcTest(EstatusCatalogoController.class)
@Import(SecurityConfig.class)
@DisplayName("Catálogo global de estatus HTTP")
class EstatusCatalogoControllerWebTest {

    @Autowired MockMvc mvc;

    @MockitoBean EstatusCatalogoService service;
    @MockitoBean UserRepository users;
    @MockitoBean RateLimitService rateLimit;
    @MockitoBean mx.tallermecanico.app.auth.CodigoRespaldoService codigosRespaldo;
    @MockitoBean JdbcOperations jdbcOperations;
    @MockitoBean AuditService audit;
    @MockitoBean StrategyAuthenticationProvider provider;

    @Test
    @DisplayName("listar_devuelveActivoYBajaEnOrden")
    void listar_devuelveActivoYBajaEnOrden() throws Exception {
        when(service.listar()).thenReturn(List.of(
                new EstatusCatalogo("ACTIVO", "Activo", "Disponible", 1),
                new EstatusCatalogo("BAJA", "Baja", "Inactivo", 2)));

        mvc.perform(get("/api/estatus").with(user("admin@taller.mx")
                        .authorities(new SimpleGrantedAuthority("ROLE_ADMINISTRADOR_DE_TALLER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].clave").value("ACTIVO"))
                .andExpect(jsonPath("$[1].clave").value("BAJA"));
    }

    @Test
    @DisplayName("aliasWorkshopStatuses_devuelveElMismoCatalogo")
    void aliasWorkshopStatuses_devuelveElMismoCatalogo() throws Exception {
        when(service.listar()).thenReturn(List.of(
                new EstatusCatalogo("ACTIVO", "Activo", "Disponible", 1)));

        mvc.perform(get("/api/workshop-statuses").with(user("admin@taller.mx")
                        .authorities(new SimpleGrantedAuthority("ROLE_ADMINISTRADOR_DE_TALLER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].clave").value("ACTIVO"));
    }
}
