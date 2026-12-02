package mx.tallermecanico.app.vehiculos;

import mx.tallermecanico.app.audit.AuditService;
import mx.tallermecanico.app.clientes.ClienteRepository;
import mx.tallermecanico.app.error.NegocioException;
import mx.tallermecanico.app.taller.TallerService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.time.Year;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Pruebas de validaci�n y normalizaci�n de vehículos (sin base de datos). */
@ExtendWith(MockitoExtension.class)
class VehiculoServiceTest {

    @Mock VehiculoRepository vehiculos;
    @Mock ClienteRepository clientes;
    @Mock TallerService taller;
    @Mock AuditService audit;
    @Mock HistorialVehiculoRepository historial;

    private VehiculoService servicio() {
        return new VehiculoService(vehiculos, clientes, taller, audit, historial);
    }

    private VehiculoRequest requestValido() {
        return new VehiculoRequest(1L, 1L, "Toyota", "Corolla", Year.now().getValue(),
                "LE", 10000, "ABC-1234", "1HGCM82633A123456", "Rojo", "Fotos del auto");
    }

    @Test
    void normalizar_aceptaVehiculoValido() {
        // Arrange
        VehiculoService svc = servicio();

        // Act
        DatosVehiculo datos = svc.normalizar(requestValido());

        // Assert
        assertEquals("ABC-1234", datos.placa());
        assertEquals("1HGCM82633A123456", datos.vin());
        assertEquals("Toyota", datos.marca());
        assertEquals("Corolla", datos.modelo());
        assertEquals(Year.now().getValue(), datos.anio());
        assertEquals(Integer.valueOf(10000), datos.kilometraje());
    }

    @Test
    void normalizar_placaSinGuionEsInvalida() {
        // Arrange
        VehiculoService svc = servicio();
        VehiculoRequest base = requestValido();
        final VehiculoRequest r = new VehiculoRequest(base.clienteId(), base.tallerId(), base.marca(), base.modelo(),
                base.anio(), base.version(), base.kilometraje(), "ABC1234", base.vin(), base.color(), base.fotos());

        // Act & Assert
        NegocioException ex = assertThrows(NegocioException.class, () -> svc.normalizar(r));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertTrue(((Map<String, String>) ex.getDatos().get("errores")).containsKey("placa"));
    }

    @Test
    void normalizar_vinConIOQDemasiadoCortoEsInvalido() {
        // Arrange
        VehiculoService svc = servicio();
        VehiculoRequest base = requestValido();
        final VehiculoRequest r = new VehiculoRequest(base.clienteId(), base.tallerId(), base.marca(), base.modelo(),
                base.anio(), base.version(), base.kilometraje(), base.placa(), "ABCDEFGHIJKLMNOPQ",
                base.color(), base.fotos());

        // Act & Assert
        NegocioException ex = assertThrows(NegocioException.class, () -> svc.normalizar(r));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertTrue(((Map<String, String>) ex.getDatos().get("errores")).containsKey("vin"));
    }

    @Test
    void normalizar_anioFueraDeRangoEsInvalido() {
        // Arrange
        VehiculoService svc = servicio();
        int maximo = Year.now().getValue() + 1;
        VehiculoRequest base = requestValido();

        final VehiculoRequest demasiadoAntiguo = new VehiculoRequest(base.clienteId(), base.tallerId(),
                base.marca(), base.modelo(), 1899, base.version(), base.kilometraje(),
                base.placa(), base.vin(), base.color(), base.fotos());
        final VehiculoRequest demasiadoNuevo = new VehiculoRequest(base.clienteId(), base.tallerId(),
                base.marca(), base.modelo(), maximo + 1, base.version(), base.kilometraje(),
                base.placa(), base.vin(), base.color(), base.fotos());
        final VehiculoRequest limiteValido = new VehiculoRequest(base.clienteId(), base.tallerId(),
                base.marca(), base.modelo(), maximo, base.version(), base.kilometraje(),
                base.placa(), base.vin(), base.color(), base.fotos());

        // Act & Assert
        assertThrows(NegocioException.class, () -> svc.normalizar(demasiadoAntiguo));
        assertThrows(NegocioException.class, () -> svc.normalizar(demasiadoNuevo));
        assertDoesNotThrow(() -> svc.normalizar(limiteValido));
    }

    @Test
    void normalizar_kilometrajeNegativoEsInvalido() {
        // Arrange
        VehiculoService svc = servicio();
        VehiculoRequest base = requestValido();
        final VehiculoRequest r = new VehiculoRequest(base.clienteId(), base.tallerId(), base.marca(), base.modelo(),
                base.anio(), base.version(), -1, base.placa(), base.vin(), base.color(), base.fotos());

        // Act & Assert
        NegocioException ex = assertThrows(NegocioException.class, () -> svc.normalizar(r));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertTrue(((Map<String, String>) ex.getDatos().get("errores")).containsKey("kilometraje"));
    }

    @Test
    void normalizar_versionOMuyLargaEsInvalida() {
        // Arrange
        VehiculoService svc = servicio();
        VehiculoRequest base = requestValido();
        String versionLarga = "a".repeat(31);
        final VehiculoRequest r = new VehiculoRequest(base.clienteId(), base.tallerId(), base.marca(), base.modelo(),
                base.anio(), versionLarga, base.kilometraje(), base.placa(), base.vin(),
                base.color(), base.fotos());

        // Act & Assert
        NegocioException ex = assertThrows(NegocioException.class, () -> svc.normalizar(r));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertTrue(((Map<String, String>) ex.getDatos().get("errores")).containsKey("version"));
    }
}
