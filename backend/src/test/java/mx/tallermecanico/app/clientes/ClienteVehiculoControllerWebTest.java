package mx.tallermecanico.app.clientes;

import mx.tallermecanico.app.audit.AuditService;
import mx.tallermecanico.app.auth.UserRepository;
import mx.tallermecanico.app.auth.RateLimitService;
import mx.tallermecanico.app.auth.strategy.StrategyAuthenticationProvider;
import mx.tallermecanico.app.config.SecurityConfig;
import mx.tallermecanico.app.qa.QaFixtures;
import mx.tallermecanico.app.vehiculos.Vehiculo;
import mx.tallermecanico.app.vehiculos.VehiculoService;
import org.junit.jupiter.api.BeforeEach;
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

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Pruebas HTTP de asociación y desvinculación de vehículos desde la ficha del cliente. */
@WebMvcTest(ClienteVehiculoController.class)
@Import(SecurityConfig.class)
@DisplayName("Cliente-vehículo HTTP: asociar, listar y desvincular")
class ClienteVehiculoControllerWebTest {

    @Autowired MockMvc mvc;

    @MockitoBean VehiculoService service;
    @MockitoBean UserRepository users;
    @MockitoBean RateLimitService rateLimit;
    @MockitoBean mx.tallermecanico.app.auth.CodigoRespaldoService codigosRespaldo;
    @MockitoBean JdbcOperations jdbcOperations;
    @MockitoBean AuditService audit;
    @MockitoBean StrategyAuthenticationProvider provider;

    private Vehiculo vehiculo;

    @BeforeEach
    void preparar() {
        vehiculo = QaFixtures.vehiculo(7L, QaFixtures.cliente(1L, "ana@correo.mx"),
                QaFixtures.taller(1L, "Taller Centro", true), "XYZ-9876");
    }

    @Test
    @DisplayName("listar_clienteConVehiculos_devuelve200YPlaca")
    void listar_clienteConVehiculos_devuelve200YPlaca() throws Exception {
        when(service.deCliente(1L)).thenReturn(List.of(vehiculo));

        mvc.perform(get("/api/clientes/1/vehiculos").with(user("recepcion@taller.mx")
                        .authorities(new SimpleGrantedAuthority("CLIENTES_EDITAR"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].placa").value("XYZ-9876"));
    }

    @Test
    @DisplayName("asociar_vehiculoExistente_devuelve201YMensaje")
    void asociar_vehiculoExistente_devuelve201YMensaje() throws Exception {
        when(service.asociar(1L, 7L, null)).thenReturn(vehiculo);

        mvc.perform(post("/api/clientes/1/vehiculos").with(csrf())
                        .with(user("recepcion@taller.mx")
                                .authorities(new SimpleGrantedAuthority("CLIENTES_EDITAR")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vehiculoId\":7}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.placa").value("XYZ-9876"))
                .andExpect(jsonPath("$.message").value("Vehículo con placa XYZ-9876 asociado al cliente."));
    }

    @Test
    @DisplayName("desvincular_vehiculoDelCliente_devuelve200YMensaje")
    void desvincular_vehiculoDelCliente_devuelve200YMensaje() throws Exception {
        when(service.desvincular(1L, 7L, "Cambio de dueño")).thenReturn(vehiculo);

        mvc.perform(delete("/api/clientes/1/vehiculos/7").param("motivo", "Cambio de dueño").with(csrf())
                        .with(user("recepcion@taller.mx")
                                .authorities(new SimpleGrantedAuthority("CLIENTES_EDITAR"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Vehículo con placa XYZ-9876 desvinculado del cliente."));
    }

    @Test
    @DisplayName("asociar_sinPermisoDeEdicion_devuelve403")
    void asociar_sinPermisoDeEdicion_devuelve403() throws Exception {
        mvc.perform(post("/api/clientes/1/vehiculos").with(csrf())
                        .with(user("consulta@taller.mx")
                                .authorities(new SimpleGrantedAuthority("CLIENTES_CONSULTAR")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vehiculoId\":7}"))
                .andExpect(status().isForbidden());
    }
}
