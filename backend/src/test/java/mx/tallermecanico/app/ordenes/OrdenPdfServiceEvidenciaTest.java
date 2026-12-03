package mx.tallermecanico.app.ordenes;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** El PDF de cierre incrusta la evidencia fotográfica del folio. */
@DisplayName("OrdenPdfService: evidencia fotográfica en el PDF de cierre")
class OrdenPdfServiceEvidenciaTest {

    @TempDir
    Path temp;

    private OrdenEvidenciaStorage evidencia;
    private OrdenPdfService pdf;

    @BeforeEach
    void preparar() {
        evidencia = new OrdenEvidenciaStorage(temp.toString());
        pdf = new OrdenPdfService(temp.toString(), new OrdenFirmaStorage(temp.toString()), evidencia);
    }

    /** Genera un PNG pequeño de prueba en el almacenamiento de evidencia. */
    private String guardarPng() throws Exception {
        BufferedImage img = new BufferedImage(80, 50, BufferedImage.TYPE_INT_RGB);
        img.setRGB(10, 10, 0x3366cc);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(img, "png", out));
        Files.write(temp.resolve("evidencia-test.png"), out.toByteArray());
        return "/storage/ordenes/evidencia-test.png";
    }

    private OrdenReparacion ordenMock() {
        OrdenReparacion orden = mock(OrdenReparacion.class);
        when(orden.getFolio()).thenReturn("ORD-TEST");
        when(orden.getEstado()).thenReturn(EstadoOrden.FINALIZADA);
        return orden;
    }

    @Test
    @DisplayName("generar_conEvidenciaIncrustaLaFotografiaEnElDocumento")
    void generar_conEvidenciaIncrustaLaFotografiaEnElDocumento() throws Exception {
        // Arrange
        String ruta = guardarPng();
        OrdenReparacion orden = ordenMock();
        OrdenEvidencia ev = new OrdenEvidencia(orden, OrdenEvidencia.Tipo.INGRESO, ruta,
                "evidencia-test.png", "image/png", Files.size(temp.resolve("evidencia-test.png")));

        // Act
        String rutaPdf = assertDoesNotThrow(() -> pdf.generar(orden, List.of(), List.of(ev)));

        // Assert
        assertEquals("/storage/ordenes/cierres/cierre-ORD-TEST.pdf", rutaPdf);
        byte[] bytes = Files.readAllBytes(temp.resolve("cierres").resolve("cierre-ORD-TEST.pdf"));
        String contenido = new String(bytes, StandardCharsets.ISO_8859_1);
        assertTrue(contenido.startsWith("%PDF-1.4"), "debe ser un PDF válido");
        assertTrue(contenido.contains("Evidencia"), "debe incluir la sección de evidencia");
        assertEquals(1, contenido.split("/Subtype /Image", -1).length - 1,
                "debe incrustar exactamente una fotografía (sin firmas)");
    }

    @Test
    @DisplayName("generar_sinEvidencia_emiteElDocumentoSinFotografias")
    void generar_sinEvidencia_emiteElDocumentoSinFotografias() {
        // Act
        String rutaPdf = pdf.generar(ordenMock(), List.of(), List.of());

        // Assert
        assertNotNull(rutaPdf);
        assertTrue(rutaPdf.endsWith("cierre-ORD-TEST.pdf"));
    }

    @Test
    @DisplayName("leer_rutaAjenaAlAlmacenamiento_devuelveNull")
    void leer_rutaAjenaAlAlmacenamiento_devuelveNull() {
        assertNull(evidencia.leer("/storage/taller/archivo.png"));
        assertNull(evidencia.leer(null));
        assertNull(evidencia.leer("/storage/ordenes/inexistente.png"));
    }
}
