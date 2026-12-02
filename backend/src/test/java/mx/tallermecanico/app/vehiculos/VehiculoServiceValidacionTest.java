package mx.tallermecanico.app.vehiculos;

import mx.tallermecanico.app.audit.AuditService;
import mx.tallermecanico.app.clientes.Cliente;
import mx.tallermecanico.app.clientes.ClienteRepository;
import mx.tallermecanico.app.error.NegocioException;
import mx.tallermecanico.app.qa.QaFixtures;
import mx.tallermecanico.app.taller.Taller;
import mx.tallermecanico.app.taller.TallerService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;

import java.time.Year;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Reglas de negocio de vehículos sin base de datos: placa, VIN, año, duplicados e historial. */
@ExtendWith(MockitoExtension.class)
@DisplayName("VehiculoService: validaciones, duplicados e historial")
class VehiculoServiceValidacionTest {

    @Mock VehiculoRepository vehiculos;
    @Mock ClienteRepository clientes;
    @Mock TallerService taller;
    @Mock AuditService audit;
    @Mock HistorialVehiculoRepository historial;

    private VehiculoService service;
    private Cliente cliente;
    private Taller tallerCentro;

    @BeforeEach
    void preparar() {
        service = new VehiculoService(vehiculos, clientes, taller, audit, historial);
        cliente = QaFixtures.cliente(1L, "ana@correo.mx");
        tallerCentro = QaFixtures.taller(1L, "Taller Centro", true);
    }

    private VehiculoRequest request(String placa, String marca, Integer anio, String vin, Integer kilometraje) {
        return new VehiculoRequest(1L, 1L, marca, "Corolla", anio, "LE", kilometraje, placa, vin, "Rojo", null);
    }

    @Test
    @DisplayName("normalizar_placaConEspacios_normalizaAMayusculasConGuion")
    void normalizar_placaConEspacios_normalizaAMayusculasConGuion() {
        // Arrange
        VehiculoRequest r = request("abc 1234", "Toyota", 2020, "1HGCM82633A004352", 45000);

        // Act
        DatosVehiculo d = service.normalizar(r);

        // Assert
        assertEquals("ABC-1234", d.placa());
        assertEquals("1HGCM82633A004352", d.vin());
    }

    @Test
    @DisplayName("normalizar_placaSinGuion_lanza400")
    void normalizar_placaSinGuion_lanza400() {
        // Arrange
        VehiculoRequest r = request("ABC1234", "Toyota", 2020, null, 45000);

        // Act
        NegocioException ex = assertThrows(NegocioException.class, () -> service.normalizar(r));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertTrue(errores(ex).containsKey("placa"));
    }

    @Test
    @DisplayName("normalizar_marcaVacia_lanza400")
    void normalizar_marcaVacia_lanza400() {
        // Arrange
        VehiculoRequest r = request("ABC-1234", "   ", 2020, null, 45000);

        // Act
        NegocioException ex = assertThrows(NegocioException.class, () -> service.normalizar(r));

        // Assert
        assertTrue(errores(ex).containsKey("marca"));
    }

    @Test
    @DisplayName("normalizar_anioAnteriorA1900_lanza400")
    void normalizar_anioAnteriorA1900_lanza400() {
        // Arrange
        VehiculoRequest r = request("ABC-1234", "Toyota", 1899, null, 45000);

        // Act
        NegocioException ex = assertThrows(NegocioException.class, () -> service.normalizar(r));

        // Assert
        assertTrue(errores(ex).containsKey("anio"));
    }

    @Test
    @DisplayName("normalizar_anioMayorAlSiguiente_lanza400")
    void normalizar_anioMayorAlSiguiente_lanza400() {
        // Arrange
        VehiculoRequest r = request("ABC-1234", "Toyota", Year.now().getValue() + 2, null, 45000);

        // Act
        NegocioException ex = assertThrows(NegocioException.class, () -> service.normalizar(r));

        // Assert
        assertTrue(errores(ex).containsKey("anio"));
    }

    @Test
    @DisplayName("normalizar_anioSiguiente_esValido")
    void normalizar_anioSiguiente_esValido() {
        // Arrange
        VehiculoRequest r = request("ABC-1234", "Toyota", Year.now().getValue() + 1, null, 0);

        // Act
        DatosVehiculo d = service.normalizar(r);

        // Assert
        assertEquals(Year.now().getValue() + 1, d.anio());
        assertEquals(0, d.kilometraje());
    }

    @Test
    @DisplayName("normalizar_vinConLetraI_lanza400")
    void normalizar_vinConLetraI_lanza400() {
        // Arrange
        VehiculoRequest r = request("ABC-1234", "Toyota", 2020, "1HGCM82633A00435I", 45000);

        // Act
        NegocioException ex = assertThrows(NegocioException.class, () -> service.normalizar(r));

        // Assert
        assertTrue(errores(ex).containsKey("vin"));
    }

    @Test
    @DisplayName("normalizar_kilometrajeNegativo_lanza400")
    void normalizar_kilometrajeNegativo_lanza400() {
        // Arrange
        VehiculoRequest r = request("ABC-1234", "Toyota", 2020, null, -1);

        // Act
        NegocioException ex = assertThrows(NegocioException.class, () -> service.normalizar(r));

        // Assert
        assertTrue(errores(ex).containsKey("kilometraje"));
    }

    @Test
    @DisplayName("registrar_placaDuplicada_lanza409ConCodigoDuplicado")
    void registrar_placaDuplicada_lanza409ConCodigoDuplicado() {
        // Arrange
        VehiculoRequest r = QaFixtures.requestVehiculo(1L, 1L);
        when(taller.obtenerActivo(1L)).thenReturn(tallerCentro);
        when(clientes.findById(1L)).thenReturn(Optional.of(cliente));
        when(vehiculos.buscarCoincidencias(nullable(Long.class), anyString(), anyString()))
                .thenReturn(List.of(QaFixtures.vehiculo(3L, cliente, tallerCentro, "ABC-1234")));

        // Act
        NegocioException ex = assertThrows(NegocioException.class, () -> service.registrar(r));

        // Assert
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("DUPLICADO", ex.getDatos().get("codigo"));
        verify(vehiculos, never()).save(any());
    }

    @Test
    @DisplayName("registrar_clienteInactivo_lanza409")
    void registrar_clienteInactivo_lanza409() {
        // Arrange
        VehiculoRequest r = QaFixtures.requestVehiculo(1L, 1L);
        when(taller.obtenerActivo(1L)).thenReturn(tallerCentro);
        when(clientes.findById(1L)).thenReturn(Optional.of(QaFixtures.clienteInactivo(1L, "ana@correo.mx")));

        // Act
        NegocioException ex = assertThrows(NegocioException.class, () -> service.registrar(r));

        // Assert
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        verify(vehiculos, never()).save(any());
    }

    @Test
    @DisplayName("registrar_clienteInexistente_lanza404")
    void registrar_clienteInexistente_lanza404() {
        // Arrange
        VehiculoRequest r = QaFixtures.requestVehiculo(99L, 1L);
        when(taller.obtenerActivo(1L)).thenReturn(tallerCentro);
        when(clientes.findById(99L)).thenReturn(Optional.empty());

        // Act
        NegocioException ex = assertThrows(NegocioException.class, () -> service.registrar(r));

        // Assert
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
    }

    @Test
    @DisplayName("registrar_datosValidos_guardaVehiculoYMovimientoDeRegistro")
    void registrar_datosValidos_guardaVehiculoYMovimientoDeRegistro() {
        // Arrange
        VehiculoRequest r = QaFixtures.requestVehiculo(1L, 1L);
        when(taller.obtenerActivo(1L)).thenReturn(tallerCentro);
        when(clientes.findById(1L)).thenReturn(Optional.of(cliente));
        when(vehiculos.buscarCoincidencias(nullable(Long.class), anyString(), anyString())).thenReturn(List.of());
        when(vehiculos.save(any(Vehiculo.class))).thenAnswer(inv -> inv.getArgument(0));

        // Act
        Vehiculo creado = service.registrar(r);

        // Assert
        assertEquals("ABC-1234", creado.getPlaca());
        verify(historial).save(org.mockito.ArgumentMatchers.argThat(
                h -> h.getTipo() == HistorialVehiculo.Tipo.REGISTRO && "ABC-1234".equals(h.getPlaca())));
    }

    @Test
    @DisplayName("consultar_sinTexto_delegaEnRepositorioConPaginacion")
    void consultar_sinTexto_delegaEnRepositorioConPaginacion() {
        // Arrange
        when(vehiculos.consultar(any(), any(), any(), any(), any(), any(), anyBoolean(), any(Pageable.class)))
                .thenReturn(List.of(QaFixtures.vehiculo(4L, cliente, tallerCentro, "ABC-1234")));

        // Act
        List<Vehiculo> resultado = service.consultar(null, false);

        // Assert
        assertEquals(1, resultado.size());
        verify(vehiculos).consultar(isNull(), isNull(), isNull(), isNull(), isNull(), isNull(),
                eq(false), any(Pageable.class));
    }

    @Test
    @DisplayName("historial_sinTexto_consultaMovimientosRecientes")
    void historial_sinTexto_consultaMovimientosRecientes() {
        // Arrange
        Vehiculo v = QaFixtures.vehiculo(4L, cliente, tallerCentro, "ABC-1234");
        when(historial.recientes(any(Pageable.class))).thenReturn(List.of(QaFixtures.historial(v)));

        // Act
        List<HistorialVehiculo> resultado = service.historial("  ");

        // Assert
        assertEquals(1, resultado.size());
        verify(historial).recientes(any(Pageable.class));
        verify(historial, never()).buscarPorClienteOPlaca(any(), any());
    }

    @Test
    @DisplayName("historial_conTexto_buscaPorClienteOPlaca")
    void historial_conTexto_buscaPorClienteOPlaca() {
        // Arrange
        when(historial.buscarPorClienteOPlaca(eq("ABC-1234"), any(Pageable.class))).thenReturn(List.of());

        // Act
        service.historial("ABC-1234");

        // Assert
        verify(historial).buscarPorClienteOPlaca(eq("ABC-1234"), any(Pageable.class));
        verify(historial, never()).recientes(any());
    }

    @Test
    @DisplayName("desactivar_vehiculoYaInactivo_lanza409")
    void desactivar_vehiculoYaInactivo_lanza409() {
        // Arrange
        Vehiculo v = QaFixtures.vehiculo(4L, cliente, tallerCentro, "ABC-1234");
        v.desactivar("Vendido", "qa");
        when(vehiculos.findById(4L)).thenReturn(Optional.of(v));

        // Act
        NegocioException ex = assertThrows(NegocioException.class, () -> service.desactivar(4L, "otro motivo"));

        // Assert
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
    }

    @Test
    @DisplayName("reactivar_clienteInactivo_lanza409")
    void reactivar_clienteInactivo_lanza409() {
        // Arrange
        Cliente inactivo = QaFixtures.clienteInactivo(1L, "ana@correo.mx");
        Vehiculo v = QaFixtures.vehiculo(4L, inactivo, tallerCentro, "ABC-1234");
        v.desactivar("Vendido", "qa");
        when(vehiculos.findById(4L)).thenReturn(Optional.of(v));

        // Act
        NegocioException ex = assertThrows(NegocioException.class, () -> service.reactivar(4L));

        // Assert
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
    }

    @Test
    @DisplayName("asociar_vehiculoSinPropietario_loAsignaYRegistraHistorial")
    void asociar_vehiculoSinPropietario_loAsignaYRegistraHistorial() {
        // Arrange
        Vehiculo v = QaFixtures.vehiculo(7L, null, tallerCentro, "XYZ-9876");
        when(clientes.findById(1L)).thenReturn(Optional.of(cliente));
        when(vehiculos.findById(7L)).thenReturn(Optional.of(v));

        // Act
        Vehiculo asociado = service.asociar(1L, 7L, "Cambio de propietario");

        // Assert
        assertEquals(cliente, asociado.getCliente());
        verify(vehiculos).save(v);
        verify(historial).save(any(HistorialVehiculo.class));
    }

    @Test
    @DisplayName("asociar_vehiculoDeOtroCliente_lanza409")
    void asociar_vehiculoDeOtroCliente_lanza409() {
        // Arrange
        Cliente otro = QaFixtures.cliente(2L, "otro@correo.mx");
        Vehiculo v = QaFixtures.vehiculo(7L, otro, tallerCentro, "XYZ-9876");
        when(clientes.findById(1L)).thenReturn(Optional.of(cliente));
        when(vehiculos.findById(7L)).thenReturn(Optional.of(v));

        // Act
        NegocioException ex = assertThrows(NegocioException.class, () -> service.asociar(1L, 7L, null));

        // Assert
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        verify(vehiculos, never()).save(any());
    }

    @Test
    @DisplayName("desvincular_vehiculoPropio_loDejaSinPropietarioYRegistraHistorial")
    void desvincular_vehiculoPropio_loDejaSinPropietarioYRegistraHistorial() {
        // Arrange
        Vehiculo v = QaFixtures.vehiculo(7L, cliente, tallerCentro, "XYZ-9876");
        when(vehiculos.findById(7L)).thenReturn(Optional.of(v));

        // Act
        Vehiculo desvinculado = service.desvincular(1L, 7L, "Cambio de dueño");

        // Assert
        assertNull(desvinculado.getCliente());
        verify(vehiculos).save(v);
        verify(historial).save(any(HistorialVehiculo.class));
    }

    @Test
    @DisplayName("desvincular_vehiculoDeOtroCliente_lanza409")
    void desvincular_vehiculoDeOtroCliente_lanza409() {
        // Arrange
        Cliente otro = QaFixtures.cliente(2L, "otro@correo.mx");
        Vehiculo v = QaFixtures.vehiculo(7L, otro, tallerCentro, "XYZ-9876");
        when(vehiculos.findById(7L)).thenReturn(Optional.of(v));

        // Act
        NegocioException ex = assertThrows(NegocioException.class, () -> service.desvincular(1L, 7L, null));

        // Assert
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        verify(vehiculos, never()).save(any());
    }

    @SuppressWarnings("unchecked")
    private static Map<String, String> errores(NegocioException ex) {
        return (Map<String, String>) ex.getDatos().get("errores");
    }
}
