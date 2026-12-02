package mx.tallermecanico.app.taller;

import mx.tallermecanico.app.audit.AuditService;
import mx.tallermecanico.app.error.NegocioException;
import mx.tallermecanico.app.qa.QaFixtures;
import mx.tallermecanico.app.sepomex.CodigoPostalRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Reglas de negocio de talleres sin base de datos: normalización, duplicados y soft-delete. */
@ExtendWith(MockitoExtension.class)
@DisplayName("TallerService: validaciones y borrado bloqueado")
class TallerServiceValidacionTest {

    @Mock TallerRepository talleres;
    @Mock FotoTallerStorage fotos;
    @Mock AuditService audit;
    @Mock CodigoPostalRepository sepomex;

    private TallerService service;

    @BeforeEach
    void preparar() {
        service = new TallerService(talleres, fotos, audit, sepomex);
    }

    @Test
    @DisplayName("normalizar_datosValidos_bajaTextosAMinusculasYRespetaRfcMayusculas")
    void normalizar_datosValidos_bajaTextosAMinusculasYRespetaRfcMayusculas() {
        // Arrange
        TallerRequest r = new TallerRequest("Taller CENTRO", "abc010101ab1", "Taller@Correo.MX",
                "55 1234 5678", "Calle 1", "12", "Centro", "01000", "Alvaro Obregon",
                "Ciudad de Mexico", true);

        // Act
        DatosTaller d = service.normalizar(r);

        // Assert
        assertEquals("taller centro", d.nombre());
        assertEquals("ABC010101AB1", d.rfc());
        assertEquals("taller@correo.mx", d.email());
        assertTrue(d.activo());
    }

    @Test
    @DisplayName("normalizar_telefonoSinDigitos_lanza400")
    void normalizar_telefonoSinDigitos_lanza400() {
        // Arrange
        TallerRequest r = new TallerRequest("Taller Centro", "ABC010101AB1", "taller@correo.mx",
                "sin numeros", "Calle 1", "12", "Centro", "01000", "Alvaro Obregon",
                "Ciudad de Mexico", true);

        // Act
        NegocioException ex = assertThrows(NegocioException.class, () -> service.normalizar(r));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
    }

    @Test
    @DisplayName("registrar_rfcDuplicado_lanza409ConCodigoTallerDuplicado")
    void registrar_rfcDuplicado_lanza409ConCodigoTallerDuplicado() {
        // Arrange
        when(talleres.findFirstByRfc("ABC010101AB1"))
                .thenReturn(Optional.of(QaFixtures.taller(3L, "taller existente", true)));

        // Act
        NegocioException ex = assertThrows(NegocioException.class,
                () -> service.registrar(QaFixtures.requestTaller(), null));

        // Assert
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("TALLER_DUPLICADO", ex.getDatos().get("codigo"));
        verify(talleres, never()).save(any());
    }

    @Test
    @DisplayName("registrar_emailDuplicado_lanza409ConCodigoTallerDuplicado")
    void registrar_emailDuplicado_lanza409ConCodigoTallerDuplicado() {
        // Arrange
        when(talleres.findFirstByRfc("ABC010101AB1")).thenReturn(Optional.empty());
        when(talleres.findFirstByEmail("taller@correo.mx"))
                .thenReturn(Optional.of(QaFixtures.taller(4L, "taller con ese correo", true)));

        // Act
        NegocioException ex = assertThrows(NegocioException.class,
                () -> service.registrar(QaFixtures.requestTaller(), null));

        // Assert
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("TALLER_DUPLICADO", ex.getDatos().get("codigo"));
        verify(talleres, never()).save(any());
    }

    @Test
    @DisplayName("registrar_datosValidos_persisteYAudita")
    void registrar_datosValidos_persisteYAudita() {
        // Arrange
        when(talleres.findFirstByRfc("ABC010101AB1")).thenReturn(Optional.empty());
        when(talleres.findByNombreAndCalleAndNumeroAndColoniaAndCodigoPostalAndMunicipioAndEstado(
                any(), any(), any(), any(), any(), any(), any())).thenReturn(List.of());
        when(fotos.guardar(null)).thenReturn(null);
        when(talleres.save(any(Taller.class))).thenAnswer(inv -> inv.getArgument(0));

        // Act
        Taller creado = service.registrar(QaFixtures.requestTaller(), null);

        // Assert
        assertEquals("taller centro", creado.getNombre());
        verify(talleres).save(any(Taller.class));
        verify(audit).record(eq("TALLER"), any(), eq("TALLER_REGISTRADO"), any());
    }

    @Test
    @DisplayName("registrar_fotoInvalida_noPersisteTaller")
    void registrar_fotoInvalida_noPersisteTaller() {
        // Arrange
        when(talleres.findFirstByRfc("ABC010101AB1")).thenReturn(Optional.empty());
        when(talleres.findByNombreAndCalleAndNumeroAndColoniaAndCodigoPostalAndMunicipioAndEstado(
                any(), any(), any(), any(), any(), any(), any())).thenReturn(List.of());
        when(fotos.guardar(null)).thenThrow(new NegocioException(HttpStatus.BAD_REQUEST,
                "La foto solo acepta extensiones jpg, jpeg, png o webp."));

        // Act
        assertThrows(NegocioException.class, () -> service.registrar(QaFixtures.requestTaller(), null));

        // Assert
        verify(talleres, never()).save(any());
    }

    @Test
    @DisplayName("eliminar_tallerExistente_lanza409SinBorradoFisico")
    void eliminar_tallerExistente_lanza409SinBorradoFisico() {
        // Arrange
        when(talleres.findById(3L)).thenReturn(Optional.of(QaFixtures.taller(3L, "taller centro", true)));

        // Act
        NegocioException ex = assertThrows(NegocioException.class, () -> service.eliminar(3L));

        // Assert
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        verify(talleres, never()).delete(any());
        verify(talleres, never()).deleteById(any());
    }

    @Test
    @DisplayName("obtenerActivo_tallerInactivo_lanza409")
    void obtenerActivo_tallerInactivo_lanza409() {
        // Arrange
        when(talleres.findById(3L)).thenReturn(Optional.of(QaFixtures.taller(3L, "taller centro", false)));

        // Act
        NegocioException ex = assertThrows(NegocioException.class, () -> service.obtenerActivo(3L));

        // Assert
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
    }

    @Test
    @DisplayName("obtenerActivo_tallerConDatosIncompletos_lanza409")
    void obtenerActivo_tallerConDatosIncompletos_lanza409() {
        // Arrange
        when(talleres.findById(3L)).thenReturn(Optional.of(QaFixtures.taller(3L, "taller centro", true)));

        // Act
        NegocioException ex = assertThrows(NegocioException.class, () -> service.obtenerActivo(3L));

        // Assert
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertTrue(ex.getMessage().contains("datos históricos incompletos"));
    }

    @Test
    @DisplayName("desactivar_tallerActivo_softDeleteYGuarda")
    void desactivar_tallerActivo_softDeleteYGuarda() {
        // Arrange
        Taller taller = QaFixtures.taller(3L, "taller centro", true);
        when(talleres.findById(3L)).thenReturn(Optional.of(taller));
        when(talleres.save(taller)).thenReturn(taller);

        // Act
        Taller resultado = service.desactivar(3L);

        // Assert
        assertFalse(resultado.isActivo());
        verify(talleres).save(taller);
    }
}
