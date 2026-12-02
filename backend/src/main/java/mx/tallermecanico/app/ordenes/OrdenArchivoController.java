package mx.tallermecanico.app.ordenes;

import mx.tallermecanico.app.error.NegocioException;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.nio.file.Files;
import java.nio.file.Path;

/** Sirve la evidencia fotográfica y los PDF de cierre de las órdenes a usuarios autenticados. */
@RestController
public class OrdenArchivoController {

    private final OrdenEvidenciaStorage evidencia;
    private final OrdenFirmaStorage firmas;
    private final OrdenPdfService pdf;

    /** Construye el controlador de archivos de órdenes.
     * @param evidencia almacenamiento de evidencia
     * @param firmas almacenamiento de firmas
     * @param pdf generador y localizador de PDFs de cierre
     */
    public OrdenArchivoController(OrdenEvidenciaStorage evidencia, OrdenFirmaStorage firmas, OrdenPdfService pdf) {
        this.evidencia = evidencia;
        this.firmas = firmas;
        this.pdf = pdf;
    }

    /** Devuelve una imagen de evidencia de orden.
     * @param archivo nombre del archivo `uuid.extensión`
     * @return bytes de la imagen con su tipo de contenido
     */
    @GetMapping("/storage/ordenes/{archivo}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Resource> verEvidencia(@PathVariable String archivo) {
        Path ruta = evidencia.recurso(archivo);
        if (ruta == null || !Files.isRegularFile(ruta)) {
            throw new NegocioException(HttpStatus.NOT_FOUND, "La evidencia solicitada no existe.");
        }
        MediaType tipo = MediaTypeFactory.getMediaType(ruta.getFileName().toString())
                .orElse(MediaType.APPLICATION_OCTET_STREAM);
        return ResponseEntity.ok().contentType(tipo).body(new FileSystemResource(ruta));
    }

    /** Devuelve una imagen de firma de orden.
     * @param archivo nombre del archivo `uuid.jpg`
     * @return bytes de la imagen con su tipo de contenido
     */
    @GetMapping("/storage/ordenes/firmas/{archivo}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Resource> verFirma(@PathVariable String archivo) {
        Path ruta = firmas.recurso(archivo);
        if (ruta == null || !Files.isRegularFile(ruta)) {
            throw new NegocioException(HttpStatus.NOT_FOUND, "La firma solicitada no existe.");
        }
        return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG).body(new FileSystemResource(ruta));
    }

    /** Devuelve el PDF de cierre de una orden.
     * @param archivo nombre del archivo `cierre-&lt;folio&gt;.pdf`
     * @return PDF con su tipo de contenido
     */
    @GetMapping("/storage/ordenes/cierres/{archivo}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Resource> verPdf(@PathVariable String archivo) {
        Path ruta = pdf.recurso(archivo);
        if (ruta == null || !Files.isRegularFile(ruta)) {
            throw new NegocioException(HttpStatus.NOT_FOUND, "El PDF de cierre solicitado no existe.");
        }
        return ResponseEntity.ok()
                .header("Content-Disposition", "inline; filename=\"" + ruta.getFileName() + "\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(new FileSystemResource(ruta));
    }
}
