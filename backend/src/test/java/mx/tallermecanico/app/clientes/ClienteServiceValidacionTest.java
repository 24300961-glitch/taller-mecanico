package mx.tallermecanico.app.clientes;

import mx.tallermecanico.app.audit.AuditService;
import mx.tallermecanico.app.error.NegocioException;
import mx.tallermecanico.app.qa.QaFixtures;
import mx.tallermecanico.app.sepomex.CodigoPostalRepository;
import mx.tallermecanico.app.taller.TallerService;
import mx.tallermecanico.app.vehiculos.VehiculoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Reglas de negocio de clientes sin base de datos: normalización, duplicados y paginación. */
@ExtendWith(MockitoExtension.class)
@DisplayName("ClienteService: validaciones y reglas de negocio")
class ClienteServiceValidacionTest {

    @Mock ClienteRepository clientes;
    @Mock VehiculoRepository vehiculos;
    @Mock TallerService taller;
    @Mock AuditService audit;
    @Mock CodigoPostalRepository sepomex;

    private ClienteService service;

    @BeforeEach
    void preparar() {
        service = new ClienteService(clientes, vehiculos, taller, audit, sepomex);
    }

    private ClienteRequest request(String telefono, String telefonoAlterno, String nombreContacto,
                                   String telefonoContacto, List<Long> tallerIds) {
        return new ClienteRequest("Ana", "Lopez", "Garcia", telefono, telefonoAlterno, null, null,
                nombreContacto, telefonoContacto, "Ana@Correo.MX", null, null, "Calle 1", "12", "Centro",
                "01000", "Alvaro Obregon", "Ciudad de Mexico", false, tallerIds);
    }

    @Test
    @DisplayName("normalizar_datosValidos_normalizaTelefonoCorreoYNombre")
    void normalizar_datosValidos_normalizaTelefonoCorreoYNombre() {
        // Arrange
        ClienteRequest r = request("55 1234 5678", null, null, null, List.of(1L));

        // Act
        DatosCliente d = service.normalizar(r);

        // Assert
        assertEquals("5512345678", d.telefono());
        assertEquals("ana@correo.mx", d.email());
        assertEquals("ana", d.nombre());
        assertEquals("01000", d.codigoPostal());
    }

    @Test
    @DisplayName("normalizar_telefonoCorto_lanza400ConErrorDeTelefono")
    void normalizar_telefonoCorto_lanza400ConErrorDeTelefono() {
        // Arrange
        ClienteRequest r = request("12345", null, null, null, List.of(1L));

        // Act
        NegocioException ex = assertThrows(NegocioException.class, () -> service.normalizar(r));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertTrue(errores(ex).containsKey("telefono"));
    }

    @Test
    @DisplayName("normalizar_telefonosRepetidos_lanza400")
    void normalizar_telefonosRepetidos_lanza400() {
        // Arrange
        ClienteRequest r = request("5512345678", "55 1234 5678", null, null, List.of(1L));

        // Act
        NegocioException ex = assertThrows(NegocioException.class, () -> service.normalizar(r));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertTrue(errores(ex).containsKey("telefonoContacto"));
    }

    @Test
    @DisplayName("normalizar_contactoConNombreSinTelefono_lanza400")
    void normalizar_contactoConNombreSinTelefono_lanza400() {
        // Arrange
        ClienteRequest r = request("5512345678", null, "Contacto", null, List.of(1L));

        // Act
        NegocioException ex = assertThrows(NegocioException.class, () -> service.normalizar(r));

        // Assert
        assertTrue(errores(ex).containsKey("nombreContacto"));
        assertTrue(errores(ex).containsKey("telefonoContacto"));
    }

    @Test
    @DisplayName("normalizar_sinCorreo_lanza400")
    void normalizar_sinCorreo_lanza400() {
        // Arrange
        ClienteRequest r = new ClienteRequest("Ana", "Lopez", null, "5512345678", null, null, null,
                null, null, "   ", null, null, "Calle 1", "12", "Centro", "01000",
                "Alvaro Obregon", "Ciudad de Mexico", false, List.of(1L));

        // Act
        NegocioException ex = assertThrows(NegocioException.class, () -> service.normalizar(r));

        // Assert
        assertTrue(errores(ex).containsKey("email"));
    }

    @Test
    @DisplayName("registrar_sinTalleres_lanza400SinPersistir")
    void registrar_sinTalleres_lanza400SinPersistir() {
        // Arrange
        ClienteRequest r = request("5512345678", null, null, null, List.of());

        // Act
        NegocioException ex = assertThrows(NegocioException.class, () -> service.registrar(r));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        verify(clientes, never()).save(any());
    }

    @Test
    @DisplayName("registrar_correoDuplicado_lanza409ConCodigoClienteDuplicado")
    void registrar_correoDuplicado_lanza409ConCodigoClienteDuplicado() {
        // Arrange
        ClienteRequest r = request("5512345678", null, null, null, List.of(1L));
        when(taller.obtenerActivo(1L)).thenReturn(QaFixtures.taller(1L, "Taller Centro", true));
        when(clientes.findFirstByEmailIgnoreCase("ana@correo.mx"))
                .thenReturn(Optional.of(QaFixtures.cliente(9L, "ana@correo.mx")));

        // Act
        NegocioException ex = assertThrows(NegocioException.class, () -> service.registrar(r));

        // Assert
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("CLIENTE_DUPLICADO", ex.getDatos().get("codigo"));
        verify(clientes, never()).save(any());
    }

    @Test
    @DisplayName("registrar_datosValidos_persisteClienteConTalleres")
    void registrar_datosValidos_persisteClienteConTalleres() {
        // Arrange
        ClienteRequest r = request("5512345678", null, null, null, List.of(1L));
        when(taller.obtenerActivo(1L)).thenReturn(QaFixtures.taller(1L, "Taller Centro", true));
        when(clientes.findFirstByEmailIgnoreCase("ana@correo.mx")).thenReturn(Optional.empty());
        when(clientes.save(any(Cliente.class))).thenAnswer(inv -> inv.getArgument(0));

        // Act
        Cliente creado = service.registrar(r);

        // Assert
        assertEquals("ana@correo.mx", creado.getEmail());
        assertEquals(1, creado.getTalleres().size());
        assertTrue(creado.isActivo());
        verify(audit).record(eq("CLIENTE"), any(), eq("CLIENTE_REGISTRADO"), anyString());
    }

    @Test
    @DisplayName("desactivar_clienteActivo_softDeleteConMotivo")
    void desactivar_clienteActivo_softDeleteConMotivo() {
        // Arrange
        Cliente cliente = QaFixtures.cliente(5L, "ana@correo.mx");
        when(clientes.findById(5L)).thenReturn(Optional.of(cliente));

        // Act
        Cliente resultado = service.desactivar(5L, "Cliente moroso");

        // Assert
        assertFalse(resultado.isActivo());
        assertEquals("Cliente moroso", resultado.getMotivoDesactivacion());
        verify(clientes).save(cliente);
        verify(clientes, never()).delete(any());
    }

    @Test
    @DisplayName("desactivar_clienteYaInactivo_lanza409")
    void desactivar_clienteYaInactivo_lanza409() {
        // Arrange
        when(clientes.findById(5L)).thenReturn(Optional.of(QaFixtures.clienteInactivo(5L, "ana@correo.mx")));

        // Act
        NegocioException ex = assertThrows(NegocioException.class, () -> service.desactivar(5L, "motivo"));

        // Assert
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
    }

    @Test
    @DisplayName("reactivar_correoUsadoPorOtro_lanza409")
    void reactivar_correoUsadoPorOtro_lanza409() {
        // Arrange
        Cliente inactivo = QaFixtures.clienteInactivo(5L, "ana@correo.mx");
        when(clientes.findById(5L)).thenReturn(Optional.of(inactivo));
        when(clientes.findFirstByEmailIgnoreCase("ana@correo.mx"))
                .thenReturn(Optional.of(QaFixtures.cliente(6L, "ana@correo.mx")));

        // Act
        NegocioException ex = assertThrows(NegocioException.class, () -> service.reactivar(5L));

        // Assert
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
    }

    @Test
    @DisplayName("reactivar_clienteInactivo_loActivaYGuarda")
    void reactivar_clienteInactivo_loActivaYGuarda() {
        // Arrange
        Cliente inactivo = QaFixtures.clienteInactivo(5L, "ana@correo.mx");
        when(clientes.findById(5L)).thenReturn(Optional.of(inactivo));
        when(clientes.findFirstByEmailIgnoreCase("ana@correo.mx")).thenReturn(Optional.of(inactivo));

        // Act
        Cliente resultado = service.reactivar(5L);

        // Assert
        assertTrue(resultado.isActivo());
        verify(clientes).save(inactivo);
    }

    @Test
    @DisplayName("consultarPagina_tamanoMenorAlMinimo_seAjustaACinco")
    void consultarPagina_tamanoMenorAlMinimo_seAjustaACinco() {
        // Arrange
        when(clientes.consultar(any(), any(), any(), any(), anyBoolean(), any(Pageable.class)))
                .thenReturn(List.of());
        when(clientes.contar(any(), any(), any(), any(), anyBoolean())).thenReturn(0L);

        // Act
        service.consultarPagina(null, false, -3, 1);

        // Assert
        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(clientes).consultar(any(), any(), any(), any(), anyBoolean(), captor.capture());
        assertEquals(5, captor.getValue().getPageSize());
        assertEquals(0, captor.getValue().getPageNumber());
    }

    @Test
    @DisplayName("consultarPagina_tamanoMayorAlMaximo_seAjustaACienYReportaTotal")
    void consultarPagina_tamanoMayorAlMaximo_seAjustaACienYReportaTotal() {
        // Arrange
        when(clientes.consultar(any(), any(), any(), any(), anyBoolean(), any(Pageable.class)))
                .thenReturn(List.of(QaFixtures.cliente(5L, "ana@correo.mx")));
        when(clientes.contar(any(), any(), any(), any(), anyBoolean())).thenReturn(420L);

        // Act
        Page<Cliente> pagina = service.consultarPagina(null, false, 0, 1000);

        // Assert
        assertEquals(100, pagina.getSize());
        // PageImpl solo conserva el total si cabe más de una página; con 420 > 100 se reporta tal cual.
        assertEquals(420, pagina.getTotalElements());
        assertEquals(1, pagina.getContent().size());
    }

    @Test
    @DisplayName("buscarCoincidencias_mismoCorreo_esBloqueante")
    void buscarCoincidencias_mismoCorreo_esBloqueante() {
        // Arrange
        DatosCliente d = QaFixtures.datosCliente("ana@correo.mx");
        when(clientes.findFirstByEmailIgnoreCase("ana@correo.mx"))
                .thenReturn(Optional.of(QaFixtures.cliente(9L, "ana@correo.mx")));

        // Act
        List<ClienteService.Coincidencia> coincidencias = service.buscarCoincidencias(d, null);

        // Assert
        assertEquals(1, coincidencias.size());
        assertTrue(coincidencias.get(0).bloqueante());
        assertEquals(List.of("Mismo correo electrónico"), coincidencias.get(0).motivos());
    }

    @SuppressWarnings("unchecked")
    private static Map<String, String> errores(NegocioException ex) {
        return (Map<String, String>) ex.getDatos().get("errores");
    }
}
