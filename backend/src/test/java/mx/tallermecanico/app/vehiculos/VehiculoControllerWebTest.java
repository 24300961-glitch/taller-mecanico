package mx.tallermecanico.app.vehiculos;

import com.fasterxml.jackson.databind.ObjectMapper;
import mx.tallermecanico.app.audit.AuditService;
import mx.tallermecanico.app.auth.UserRepository;
import mx.tallermecanico.app.auth.RateLimitService;
import mx.tallermecanico.app.auth.strategy.StrategyAuthenticationProvider;
import mx.tallermecanico.app.clientes.Cliente;
import mx.tallermecanico.app.config.SecurityConfig;
import mx.tallermecanico.app.error.NegocioException;
import mx.tallermecanico.app.qa.QaFixtures;
import mx.tallermecanico.app.taller.Taller;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Pruebas HTTP de vehículos: validación de alta, listado, permisos e historial. */
@WebMvcTest(VehiculoController.class)
@Import(SecurityConfig.class)
@DisplayName("Vehículos HTTP: alta, listado, permisos e historial")
class VehiculoControllerWebTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    @MockitoBean VehiculoService service;
    @MockitoBean UserRepository users;
    @MockitoBean RateLimitService rateLimit;
    @MockitoBean mx.tallermecanico.app.auth.CodigoRespaldoService codigosRespaldo;
    @MockitoBean JdbcOperations jdbcOperations;
    @MockitoBean AuditService audit;
    @MockitoBean StrategyAuthenticationProvider provider;

    private Cliente cliente;
    private Taller taller;

    @BeforeEach
    void preparar() {
        cliente = QaFixtures.cliente(1L, "ana@correo.mx");
        taller = QaFixtures.taller(1L, "Taller Centro", true);
    }

    @Test
    @DisplayName("registrar_datosValidos_devuelve201ConPlaca")
    void registrar_datosValidos_devuelve201ConPlaca() throws Exception {
        // Arrange
        Vehiculo creado = QaFixtures.vehiculo(4L, cliente, taller, "ABC-1234");
        when(service.registrar(any(VehiculoRequest.class))).thenReturn(creado);
        String cuerpo = json.writeValueAsString(QaFixtures.requestVehiculo(1L, 1L));

        // Act / Assert
        mvc.perform(post("/api/vehiculos").with(csrf())
                        .with(user("recepcion@taller.mx")
                                .authorities(new SimpleGrantedAuthority("VEHICULOS_REGISTRAR")))
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.placa").value("ABC-1234"))
                .andExpect(jsonPath("$.clienteId").value(1));
    }

    @Test
    @DisplayName("registrar_placaSinGuion_devuelve400")
    void registrar_placaSinGuion_devuelve400() throws Exception {
        // Arrange
        VehiculoRequest invalido = new VehiculoRequest(1L, 1L, "Toyota", "Corolla", 2020, "LE", 45000,
                "ABC1234", "1HGCM82633A004352", "Rojo", null);
        String cuerpo = json.writeValueAsString(invalido);

        // Act / Assert
        mvc.perform(post("/api/vehiculos").with(csrf())
                        .with(user("recepcion@taller.mx")
                                .authorities(new SimpleGrantedAuthority("VEHICULOS_REGISTRAR")))
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.placa").exists());
    }

    @Test
    @DisplayName("registrar_anioAnteriorA1900_devuelve400")
    void registrar_anioAnteriorA1900_devuelve400() throws Exception {
        // Arrange
        VehiculoRequest invalido = new VehiculoRequest(1L, 1L, "Toyota", "Corolla", 1800, "LE", 45000,
                "ABC-1234", "1HGCM82633A004352", "Rojo", null);
        String cuerpo = json.writeValueAsString(invalido);

        // Act / Assert
        mvc.perform(post("/api/vehiculos").with(csrf())
                        .with(user("recepcion@taller.mx")
                                .authorities(new SimpleGrantedAuthority("VEHICULOS_REGISTRAR")))
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.anio").exists());
    }

    @Test
    @DisplayName("registrar_sinKilometraje_devuelve400")
    void registrar_sinKilometraje_devuelve400() throws Exception {
        // Arrange
        VehiculoRequest invalido = new VehiculoRequest(1L, 1L, "Toyota", "Corolla", 2020, "LE", null,
                "ABC-1234", "1HGCM82633A004352", "Rojo", null);
        String cuerpo = json.writeValueAsString(invalido);

        // Act / Assert
        mvc.perform(post("/api/vehiculos").with(csrf())
                        .with(user("recepcion@taller.mx")
                                .authorities(new SimpleGrantedAuthority("VEHICULOS_REGISTRAR")))
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.kilometraje").exists());
    }

    @Test
    @DisplayName("registrar_sinPermiso_devuelve403")
    void registrar_sinPermiso_devuelve403() throws Exception {
        // Arrange
        String cuerpo = json.writeValueAsString(QaFixtures.requestVehiculo(1L, 1L));

        // Act / Assert
        mvc.perform(post("/api/vehiculos").with(csrf())
                        .with(user("consulta@taller.mx")
                                .authorities(new SimpleGrantedAuthority("VEHICULOS_CONSULTAR")))
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("consultar_conPermiso_devuelveListadoCon200")
    void consultar_conPermiso_devuelveListadoCon200() throws Exception {
        // Arrange
        when(service.consultar(any(), any(), any(), any(), anyBoolean()))
                .thenReturn(List.of(QaFixtures.vehiculo(4L, cliente, taller, "ABC-1234")));

        // Act / Assert
        mvc.perform(get("/api/vehiculos")
                        .with(user("consulta@taller.mx")
                                .authorities(new SimpleGrantedAuthority("VEHICULOS_CONSULTAR"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].placa").value("ABC-1234"))
                .andExpect(jsonPath("$[0].taller").value("Taller Centro"));
    }

    @Test
    @DisplayName("consultar_conPermisoClientes_devuelve403")
    void consultar_conPermisoClientes_devuelve403() throws Exception {
        // Arrange / Act / Assert
        mvc.perform(get("/api/vehiculos")
                        .with(user("recepcion@taller.mx")
                                .authorities(new SimpleGrantedAuthority("CLIENTES_CONSULTAR"))))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("historial_conPermiso_devuelveMovimientosCon200")
    void historial_conPermiso_devuelveMovimientosCon200() throws Exception {
        // Arrange
        Vehiculo vehiculo = QaFixtures.vehiculo(4L, cliente, taller, "ABC-1234");
        when(service.historial(isNull())).thenReturn(List.of(QaFixtures.historial(vehiculo)));

        // Act / Assert
        mvc.perform(get("/api/vehiculos/historial")
                        .with(user("consulta@taller.mx")
                                .authorities(new SimpleGrantedAuthority("VEHICULOS_CONSULTAR"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].placa").value("ABC-1234"))
                .andExpect(jsonPath("$[0].tipo").value("REGISTRO"))
                .andExpect(jsonPath("$[0].detalle").value("Alta de vehículo"));
    }

    @Test
    @DisplayName("obtener_inexistente_devuelve404")
    void obtener_inexistente_devuelve404() throws Exception {
        // Arrange
        when(service.obtener(99L)).thenThrow(new NegocioException(HttpStatus.NOT_FOUND,
                "No existe un vehículo con ID 99"));

        // Act / Assert
        mvc.perform(get("/api/vehiculos/99")
                        .with(user("consulta@taller.mx")
                                .authorities(new SimpleGrantedAuthority("VEHICULOS_CONSULTAR"))))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("misVehiculos_conRolCliente_devuelveSoloPropiosCon200")
    void misVehiculos_conRolCliente_devuelveSoloPropiosCon200() throws Exception {
        // Arrange
        when(service.misVehiculos("cliente@correo.mx"))
                .thenReturn(List.of(QaFixtures.vehiculo(4L, cliente, taller, "ABC-1234")));

        // Act / Assert
        mvc.perform(get("/api/vehiculos/mis")
                        .with(user("cliente@correo.mx")
                                .authorities(new SimpleGrantedAuthority("ROLE_CLIENTE"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].placa").value("ABC-1234"));
    }

    @Test
    @DisplayName("desactivar_motivoCorto_devuelve400")
    void desactivar_motivoCorto_devuelve400() throws Exception {
        // Arrange / Act / Assert
        mvc.perform(patch("/api/vehiculos/4/desactivar").with(csrf())
                        .with(user("mecanico@taller.mx")
                                .authorities(new SimpleGrantedAuthority("VEHICULOS_DESACTIVAR")))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"x\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("desactivar_motivoValido_devuelve200SinBorrar")
    void desactivar_motivoValido_devuelve200SinBorrar() throws Exception {
        // Arrange
        Vehiculo inactivo = QaFixtures.vehiculo(4L, cliente, taller, "ABC-1234");
        inactivo.desactivar("Vendido", "qa");
        when(service.desactivar(4L, "Vendido")).thenReturn(inactivo);

        // Act / Assert
        mvc.perform(patch("/api/vehiculos/4/desactivar").with(csrf())
                        .with(user("mecanico@taller.mx")
                                .authorities(new SimpleGrantedAuthority("VEHICULOS_DESACTIVAR")))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"Vendido\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(false));
    }
}
