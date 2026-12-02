package mx.tallermecanico.app.ordenes;

import mx.tallermecanico.app.error.NegocioException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Base64;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Valida y guarda las firmas (cliente y taller) como imágenes JPEG fuera de MySQL.
 * Acepta el resultado de un canvas digital o una firma autógrafa escaneada, en formato
 * data URL o base64 plano, y solo devuelve la ruta pública cuando el almacenamiento terminó con éxito. */
@Component
public class OrdenFirmaStorage {
    private static final Logger log = LoggerFactory.getLogger(OrdenFirmaStorage.class);
    private static final long MAX_BYTES = 2L * 1024 * 1024;
    private static final String RUTA_PUBLICA = "/storage/ordenes/firmas/";
    private final Path storage;

    /** Inicializa la raíz persistente de las firmas.
     * @param storage ruta configurable de almacenamiento de órdenes
     */
    public OrdenFirmaStorage(@Value("${app.ordenes.storage:storage/ordenes}") String storage) {
        this.storage = preparar(Path.of(storage).toAbsolutePath().normalize().resolve("firmas"));
    }

    /** Garantiza una carpeta escribible; si la configurada no lo es, usa una temporal.
     * @param base carpeta configurada para las firmas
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
        Path alterna = Path.of(System.getProperty("java.io.tmpdir"), "taller-mecanico", "firmas")
                .toAbsolutePath().normalize();
        try {
            Files.createDirectories(alterna);
            log.warn("[Órdenes] Almacenamiento temporal de firmas activo: {}", alterna);
        } catch (IOException e) {
            log.error("[Órdenes] Tampoco se pudo crear el almacenamiento temporal de firmas {}", alterna, e);
        }
        return alterna;
    }

    /** Valida el formato y el peso de la firma, y la persiste con un nombre aleatorio.
     * @param dataUrl imagen de la firma en data URL o base64 plano (JPEG)
     * @param etiqueta nombre del firmante para los mensajes de error (cliente/taller)
     * @return ruta pública `/storage/ordenes/firmas/&lt;uuid&gt;.jpg`
     * @throws NegocioException si la firma no es JPEG, excede 2 MB o no puede escribirse
     */
    public String guardar(String dataUrl, String etiqueta) {
        if (dataUrl == null || dataUrl.isBlank()) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "Captura la firma del " + etiqueta + ".",
                    Map.of("errores", Map.of("firma" + capitalizar(etiqueta) + "Imagen", "Captura la firma del " + etiqueta + ".")));
        }
        byte[] bytes = decodificar(dataUrl, etiqueta);
        if (bytes.length > MAX_BYTES) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "La firma del " + etiqueta + " no debe exceder 2 MB.",
                    Map.of("errores", Map.of("firma" + capitalizar(etiqueta) + "Imagen", "La firma no debe exceder 2 MB.")));
        }
        if (!esJpeg(bytes)) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "La firma del " + etiqueta + " debe ser una imagen JPG.",
                    Map.of("errores", Map.of("firma" + capitalizar(etiqueta) + "Imagen", "La firma debe ser JPG.")));
        }
        try {
            Files.createDirectories(storage);
            String filename = UUID.randomUUID() + ".jpg";
            Path destino = storage.resolve(filename).normalize();
            if (!destino.startsWith(storage)) {
                throw new NegocioException(HttpStatus.BAD_REQUEST, "La ruta de la firma no es válida.");
            }
            Files.write(destino, bytes, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
            return RUTA_PUBLICA + filename;
        } catch (IOException ex) {
            log.error("[Órdenes] No se pudo guardar la firma del {} en storage", etiqueta, ex);
            throw new NegocioException(HttpStatus.INTERNAL_SERVER_ERROR, "No se pudo guardar la firma del " + etiqueta + ".");
        }
    }

    /** Resuelve una imagen de firma guardada para su descarga controlada.
     * @param archivo nombre del archivo `uuid.jpg`
     * @return ruta absoluta del archivo o null si el nombre no es válido
     */
    public Path recurso(String archivo) {
        if (archivo == null || !archivo.matches("^[A-Za-z0-9-]+\\.jpg$")) return null;
        Path candidate = storage.resolve(archivo).normalize();
        if (!candidate.startsWith(storage)) return null;
        return candidate;
    }

    /** Lee los bytes de una firma a partir de su ruta pública, para estamparla en el PDF.
     * @param rutaPublica ruta `/storage/ordenes/firmas/&lt;uuid&gt;.jpg`
     * @return bytes de la imagen o null si la ruta no es válida o el archivo no existe
     */
    public byte[] leer(String rutaPublica) {
        if (rutaPublica == null || !rutaPublica.startsWith(RUTA_PUBLICA)) return null;
        Path ruta = recurso(rutaPublica.substring(RUTA_PUBLICA.length()));
        if (ruta == null) return null;
        try {
            return Files.isRegularFile(ruta) ? Files.readAllBytes(ruta) : null;
        } catch (IOException e) {
            log.warn("[Órdenes] No se pudo leer la firma {}: {}", rutaPublica, e.getMessage());
            return null;
        }
    }

    /** Decodifica el data URL o base64 plano verificando que sea JPEG declarado.
     * @param dataUrl contenido de la firma
     * @param etiqueta firmante para los mensajes de error
     * @return bytes decodificados
     */
    private static byte[] decodificar(String dataUrl, String etiqueta) {
        String base64 = dataUrl.trim();
        if (base64.regionMatches(true, 0, "data:", 0, 5)) {
            int coma = base64.indexOf(',');
            if (coma < 0) {
                throw new NegocioException(HttpStatus.BAD_REQUEST, "La firma del " + etiqueta + " no tiene un formato válido.");
            }
            String cabecera = base64.substring(5, coma).toLowerCase(Locale.ROOT);
            if (!cabecera.contains("jpeg") && !cabecera.contains("jpg")) {
                throw new NegocioException(HttpStatus.BAD_REQUEST, "La firma del " + etiqueta + " debe ser una imagen JPG.");
            }
            base64 = base64.substring(coma + 1);
        }
        try {
            return Base64.getMimeDecoder().decode(base64);
        } catch (IllegalArgumentException e) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "La firma del " + etiqueta + " no tiene un formato válido.");
        }
    }

    private static boolean esJpeg(byte[] b) {
        return b.length >= 3 && (b[0] & 0xff) == 0xff && (b[1] & 0xff) == 0xd8 && (b[2] & 0xff) == 0xff;
    }

    private static String capitalizar(String texto) {
        if (texto == null || texto.isEmpty()) return "";
        return texto.substring(0, 1).toUpperCase(Locale.ROOT) + texto.substring(1);
    }
}
