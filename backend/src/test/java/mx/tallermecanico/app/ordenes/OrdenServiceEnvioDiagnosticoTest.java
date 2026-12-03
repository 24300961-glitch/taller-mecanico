package mx.tallermecanico.app.ordenes;

import mx.tallermecanico.app.audit.AuditService;
import mx.tallermecanico.app.auth.UserAccount;
import mx.tallermecanico.app.auth.UserRepository;
import mx.tallermecanico.app.clientes.Cliente;
import mx.tallermecanico.app.clientes.ClienteRepository;
import mx.tallermecanico.app.error.NegocioException;
import mx.tallermecanico.app.taller.Taller;
import mx.tallermecanico.app.taller.TallerService;
import mx.tallermecanico.app.vehiculos.HistorialVehiculoRepository;
import mx.tallermecanico.app.vehiculos.Vehiculo;
import mx.tallermecanico.app.vehiculos.VehiculoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Precondiciones de la entrega interna a diagnóstico (UC-OR-06) sin base de datos. */
@ExtendWith(MockitoExtension.class)
@DisplayName("OrdenService: enviar a diagnóstico exige evidencia de ingreso")
class OrdenServiceEnvioDiagnosticoTest {

    @Mock OrdenReparacionRepository ordenes;
    @Mock OrdenRefaccionRepository refacciones;
    @Mock OrdenEvidenciaRepository evidencias;
    @Mock OrdenAsignacionRepository asignaciones;
    @Mock OrdenBitacoraRepository bitacora;
    @Mock ClienteRepository clientes;
    @Mock VehiculoRepository vehiculos;
    @Mock UserRepository usuarios;
    @Mock TallerService taller;
    @Mock OrdenEvidenciaStorage evidenciaStorage;
    @Mock OrdenFirmaStorage firmaStorage;
    @Mock OrdenPdfService pdf;
    @Mock HistorialVehiculoRepository historialVehiculos;
    @Mock AuditService audit;

    private OrdenService service;

    @BeforeEach
    void preparar() {
        service = new OrdenService(ordenes, refacciones, evidencias, asignaciones, bitacora, clientes, vehiculos,
                usuarios, taller, evidenciaStorage, firmaStorage, pdf, historialVehiculos, audit);
    }

    /** Construye una orden real en estado Recibida con sus colaboradores simulados. */
    private OrdenReparacion orden(boolean recepcionCompleta) {
        return new OrdenReparacion("TMP-TEST", mock(Cliente.class), mock(Vehiculo.class), mock(Taller.class),
                mock(UserAccount.class), Instant.now(), 1000, NivelCombustible.MEDIO,
                "Ruido al frenar", null, recepcionCompleta);
    }

    private static <T> T mock(Class<T> tipo) {
        return org.mockito.Mockito.mock(tipo);
    }

    @Test
    @DisplayName("enviarDiagnostico_sinFotoIngreso_lanza409ConCodigoSinEvidencia")
    void enviarDiagnostico_sinFotoIngreso_lanza409ConCodigoSinEvidencia() {
        // Arrange
        OrdenReparacion orden = orden(true);
        when(ordenes.findById(1L)).thenReturn(Optional.of(orden));
        when(evidencias.countByOrdenIdAndTipo(any(), eq(OrdenEvidencia.Tipo.INGRESO))).thenReturn(0L);

        // Act
        NegocioException ex = assertThrows(NegocioException.class, () -> service.enviarDiagnostico(1L, "asesor@x.mx"));

        // Assert
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("SIN_EVIDENCIA", ex.getDatos().get("codigo"));
        assertEquals(EstadoOrden.RECIBIDA, orden.getEstado());
        verify(ordenes, never()).save(any());
    }

    @Test
    @DisplayName("enviarDiagnostico_recepcionIncompleta_lanza409RecepcionIncompleta")
    void enviarDiagnostico_recepcionIncompleta_lanza409RecepcionIncompleta() {
        // Arrange
        OrdenReparacion orden = orden(false);
        when(ordenes.findById(1L)).thenReturn(Optional.of(orden));

        // Act
        NegocioException ex = assertThrows(NegocioException.class, () -> service.enviarDiagnostico(1L, "asesor@x.mx"));

        // Assert
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("RECEPCION_INCOMPLETA", ex.getDatos().get("codigo"));
        assertEquals(EstadoOrden.RECIBIDA, orden.getEstado());
    }

    @Test
    @DisplayName("enviarDiagnostico_conEvidenciaSinResponsable_lanza409SinResponsable")
    void enviarDiagnostico_conEvidenciaSinResponsable_lanza409SinResponsable() {
        // Arrange
        OrdenReparacion orden = orden(true);
        when(ordenes.findById(1L)).thenReturn(Optional.of(orden));
        when(evidencias.countByOrdenIdAndTipo(any(), eq(OrdenEvidencia.Tipo.INGRESO))).thenReturn(1L);

        // Act
        NegocioException ex = assertThrows(NegocioException.class, () -> service.enviarDiagnostico(1L, "asesor@x.mx"));

        // Assert
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("SIN_RESPONSABLE", ex.getDatos().get("codigo"));
        assertEquals(EstadoOrden.RECIBIDA, orden.getEstado());
    }

    @Test
    @DisplayName("enviarDiagnostico_recepcionCompletaConEvidenciaYResponsable_cambiaEstadoYAudita")
    void enviarDiagnostico_recepcionCompletaConEvidenciaYResponsable_cambiaEstadoYAudita() {
        // Arrange
        OrdenReparacion orden = orden(true);
        orden.asignarTecnico(mock(UserAccount.class));
        when(ordenes.findById(1L)).thenReturn(Optional.of(orden));
        when(evidencias.countByOrdenIdAndTipo(any(), eq(OrdenEvidencia.Tipo.INGRESO))).thenReturn(1L);

        // Act
        Map<String, Object> resultado = service.enviarDiagnostico(1L, "asesor@x.mx");

        // Assert
        assertEquals(EstadoOrden.PENDIENTE_DIAGNOSTICO, orden.getEstado());
        assertEquals(EstadoOrden.PENDIENTE_DIAGNOSTICO.name(), resultado.get("estado"));
        verify(ordenes).save(orden);
        verify(bitacora).save(any(OrdenBitacora.class));
        verify(audit).record(eq("ORDEN_REPARACION"), any(), eq("ORDEN_ENVIADA_DIAGNOSTICO"), contains("folio="));
    }
}
