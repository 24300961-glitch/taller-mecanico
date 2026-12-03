package mx.tallermecanico.app.ordenes;

import mx.tallermecanico.app.error.NegocioException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Valida y guarda la evidencia fotográfica de las órdenes como archivos fuera de MySQL.
 * Solo asocia el archivo a la orden cuando el almacenamiento terminó con éxito. */
@Component
public class OrdenEvidenciaStorage {
    private static final Logger log = LoggerFactory.getLogger(OrdenEvidenciaStorage.class);
    private static final long MAX_BYTES = 15L * 1024 * 1024;
    private static final String RUTA_PUBLICA = "/storage/ordenes/";
    private final Path storage;

    /** Inicializa la raíz persistente de la evidencia de órdenes.
     * @param storage ruta configurable de almacenamiento local
     */
    public OrdenEvidenciaStorage(@Value("${app.ordenes.storage:storage/ordenes}") String storage) {
        this.storage = preparar(Path.of(storage).toAbsolutePath().normalize());
    }

    /** Garantiza una carpeta escribible; si la configurada no lo es, usa una temporal.
     * @param base carpeta configurada para la evidencia
     * @return carpeta lista para escribir
     */
    private static Path preparar(Path base) {
        try {
            Files.createDirectories(base);
            if (Files.isWritable(base)) return base;
            log.warn("[Órdenes] La carpeta {} no es escribible; se usará una temporal.", base);
        } catch (IOException e) {
            log.warn("[Órdenes] No se pudo preparar {}: {}. Se usará una temporal.", base, e.getMessage());
        }
        String nombre = base.getFileName() == null ? "ordenes" : base.getFileName().toString();
        Path alterna = Path.of(System.getProperty("java.io.tmpdir"), "taller-mecanico", nombre)
                .toAbsolutePath().normalize();
        try {
            Files.createDirectories(alterna);
            log.warn("[Órdenes] Almacenamiento temporal activo: {}", alterna);
        } catch (IOException e) {
            log.error("[Órdenes] Tampoco se pudo crear el almacenamiento temporal {}", alterna, e);
        }
        return alterna;
    }

    /** Valida extensión, peso y firma binaria, y persiste la evidencia con un nombre aleatorio.
     * @param file archivo enviado por el formulario
     * @return ruta pública `/storage/ordenes/&lt;uuid&gt;.&lt;ext&gt;`
     * @throws NegocioException si no es JPG/PNG/WebP, excede 15 MiB o no puede escribirse
     */
    public String guardar(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "Selecciona una imagen para subir.");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "La imagen no debe exceder 15 MB.",
                    Map.of("errores", Map.of("archivo", "La imagen no debe exceder 15 MB.")));
        }
        String original = file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
        String ext = original.contains(".") ? original.substring(original.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT) : "";
        if (!ext.equals("jpg") && !ext.equals("jpeg") && !ext.equals("png") && !ext.equals("webp")) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "La evidencia solo acepta extensiones jpg, jpeg, png o webp.",
                    Map.of("errores", Map.of("archivo", "La evidencia solo acepta extensiones jpg, jpeg, png o webp.")));
        }
        try {
            byte[] bytes = file.getBytes();
            boolean jpeg = bytes.length >= 3 && (bytes[0] & 0xff) == 0xff && (bytes[1] & 0xff) == 0xd8 && (bytes[2] & 0xff) == 0xff;
            boolean png = bytes.length >= 8 && (bytes[0] & 0xff) == 0x89 && bytes[1] == 0x50 && bytes[2] == 0x4e && bytes[3] == 0x47
                    && bytes[4] == 0x0d && bytes[5] == 0x0a && bytes[6] == 0x1a && bytes[7] == 0x0a;
            boolean webp = bytes.length >= 12
                    && bytes[0] == 0x52 && bytes[1] == 0x49 && bytes[2] == 0x46 && bytes[3] == 0x46
                    && bytes[8] == 0x57 && bytes[9] == 0x45 && bytes[10] == 0x42 && bytes[11] == 0x50;
            boolean firmaValida = (ext.equals("png") && png)
                    || ((ext.equals("jpg") || ext.equals("jpeg")) && jpeg)
                    || (ext.equals("webp") && webp);
            if (!firmaValida) {
                throw new NegocioException(HttpStatus.BAD_REQUEST, "El contenido de la imagen no coincide con su extensión (jpg, jpeg, png o webp).",
                        Map.of("errores", Map.of("archivo", "El contenido no coincide con un archivo JPG, PNG o WebP válido.")));
            }
            Files.createDirectories(storage);
            String filename = UUID.randomUUID() + "." + ext;
            Path destination = storage.resolve(filename).normalize();
            if (!destination.startsWith(storage)) {
                throw new NegocioException(HttpStatus.BAD_REQUEST, "La ruta de la evidencia no es válida.");
            }
            Files.write(destination, bytes, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
            return RUTA_PUBLICA + filename;
        } catch (IOException ex) {
            log.error("[Órdenes] No se pudo guardar la evidencia en storage", ex);
            throw new NegocioException(HttpStatus.INTERNAL_SERVER_ERROR, "No se pudo guardar la evidencia de la orden.",
                    Map.of("errores", Map.of("archivo", "No se pudo guardar la imagen en storage.")));
        }
    }

    /** Resuelve un archivo de evidencia guardado para su descarga controlada.
     * @param archivo nombre del archivo `uuid.extensión`
     * @return ruta absoluta del archivo o null si el nombre no es válido
     */
    public Path recurso(String archivo) {
        if (archivo == null || !archivo.matches("^[A-Za-z0-9-]+\\.(?i)(jpg|jpeg|png|webp)$")) return null;
        Path candidate = storage.resolve(archivo).normalize();
        if (!candidate.startsWith(storage)) return null;
        return candidate;
    }

    /** Lee los bytes de una evidencia a partir de su ruta pública, para incrustarla en el PDF de cierre.
     * @param rutaPublica ruta `/storage/ordenes/&lt;uuid&gt;.&lt;ext&gt;`
     * @return bytes de la imagen o null si la ruta no es válida o el archivo no existe
     */
    public byte[] leer(String rutaPublica) {
        if (rutaPublica == null || !rutaPublica.startsWith(RUTA_PUBLICA)) return null;
        Path ruta = recurso(rutaPublica.substring(RUTA_PUBLICA.length()));
        if (ruta == null) return null;
        try {
            return Files.isRegularFile(ruta) ? Files.readAllBytes(ruta) : null;
        } catch (IOException e) {
            log.warn("[Órdenes] No se pudo leer la evidencia {}: {}", rutaPublica, e.getMessage());
            return null;
        }
    }
}
