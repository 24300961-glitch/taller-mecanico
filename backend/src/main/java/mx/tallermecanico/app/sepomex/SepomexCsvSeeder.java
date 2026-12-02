package mx.tallermecanico.app.sepomex;

import mx.tallermecanico.app.common.Texto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Carga una vez el archivo oficial delimitado o CSV en la tabla postal local. */
@Component
public class SepomexCsvSeeder implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(SepomexCsvSeeder.class);
    private static final int BATCH_SIZE = 500;
    private static final String INSERT_PREFIX =
            "INSERT INTO catalogo_codigos_postales (codigo_postal, colonia, municipio, estado) VALUES ";

    private final JdbcTemplate jdbcTemplate;
    private final CodigoPostalRepository repository;
    private final String archivo;
    private final boolean importar;

    /** Configura el seeder sin asumir una ubicación de archivo ni cargarlo por defecto.
     * @param jdbcTemplate inserción masiva por lotes SQL
     * @param repository conteo del catálogo
     * @param archivo ruta local configurada del archivo
     * @param importar habilitación explícita de carga inicial
     */
    public SepomexCsvSeeder(JdbcTemplate jdbcTemplate, CodigoPostalRepository repository,
                            @Value("${app.sepomex.archivo:}") String archivo,
                            @Value("${app.sepomex.importar:false}") boolean importar) {
        this.jdbcTemplate = jdbcTemplate;
        this.repository = repository;
        this.archivo = archivo;
        this.importar = importar;
    }

    /** Importa el catálogo cuando se habilita y la tabla aún está vacía.
     * @param args argumentos de inicio de Spring
     * @throws Exception si el archivo configurado no se puede leer o falla la inserción
     */
    @Override
    @Transactional
    public void run(ApplicationArguments args) throws Exception {
        if (!importar) {
            log.info("[SEPOMEX] Importación omitida (app.sepomex.importar=false).");
            return;
        }
        if (archivo == null || archivo.isBlank()) {
            log.warn("[SEPOMEX] Importación habilitada, pero app.sepomex.archivo está vacío; se omite.");
            return;
        }
        if (repository.count() > 0) {
            log.info("[SEPOMEX] Catálogo ya poblado; se omite la importación para evitar duplicados.");
            return;
        }
        Path path = Path.of(archivo).toAbsolutePath().normalize();
        if (!Files.isRegularFile(path)) {
            log.warn("[SEPOMEX] No se encontró el archivo local configurado: {}", path);
            return;
        }
        log.info("[SEPOMEX] Iniciando importación desde {}", path);
        long inserted = importarArchivo(path);
        log.info("[SEPOMEX] Importación terminada: {} filas cargadas desde {}", inserted, path.getFileName());
    }

    /** Lee TXT oficial SEPOMEX delimitado por `|` o CSV delimitado por coma e inserta por lotes SQL.
     * @param path archivo local con encabezado SEPOMEX o columnas oficiales en orden
     * @return número de filas persistidas
     * @throws Exception si falta una columna necesaria o falla la lectura
     */
    private long importarArchivo(Path path) throws Exception {
        List<String> lines = leerLineas(path);
        if (lines.isEmpty()) return 0;
        int inicio = 0;
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).toLowerCase(Locale.ROOT).contains("d_codigo")) { inicio = i; break; }
        }
        String first = lines.get(inicio);
        char delimiter = first.chars().filter(c -> c == '|').count() >= first.chars().filter(c -> c == ',').count() ? '|' : ',';
        String[] initial = split(first, delimiter);
        int[] columns = columnIndexes(initial);
        boolean hasHeader = columns != null;
        int[] activeColumns = hasHeader ? columns : columnsOfficial();

        long rows = 0;
        long nextProgressLog = 25_000;
        Set<String> seen = new HashSet<>();
        List<String[]> chunk = new ArrayList<>(BATCH_SIZE);

        if (!hasHeader) {
            rows += collectRow(initial, activeColumns, seen, chunk);
        }
        for (int i = inicio + 1; i < lines.size(); i++) {
            String line = lines.get(i);
            if (line == null || line.isBlank()) continue;
            rows += collectRow(split(line, delimiter), activeColumns, seen, chunk);
            if (chunk.size() >= BATCH_SIZE) {
                flushChunk(chunk);
                if (rows >= nextProgressLog) {
                    log.info("[SEPOMEX] Progreso: {} filas insertadas...", rows);
                    nextProgressLog += 25_000;
                }
            }
        }
        if (!chunk.isEmpty()) {
            flushChunk(chunk);
        }
        return rows;
    }

    private void flushChunk(List<String[]> chunk) {
        String placeholders = String.join(", ", Collections.nCopies(chunk.size(), "(?, ?, ?, ?)"));
        Object[] params = new Object[chunk.size() * 4];
        int p = 0;
        for (String[] row : chunk) {
            params[p++] = row[0];
            params[p++] = row[1];
            params[p++] = row[2];
            params[p++] = row[3];
        }
        jdbcTemplate.update(INSERT_PREFIX + placeholders, params);
        chunk.clear();
    }

    /** Lee todas las líneas en ISO-8859-1 para conservar acentos del archivo oficial SEPOMEX.
     * @param path archivo local del catálogo SEPOMEX
     * @return líneas del archivo sin finales de línea
     * @throws java.io.IOException si el archivo no se puede leer
     */
    private static List<String> leerLineas(Path path) throws java.io.IOException {
        byte[] bytes = Files.readAllBytes(path);
        String contenido = new String(bytes, StandardCharsets.ISO_8859_1);
        String limpio = contenido.replace("\uFEFF", "");
        return Arrays.asList(limpio.split("\r?\n"));
    }

    /** Valida y agrega una fila SEPOMEX al lote actual filtrando duplicados exactos en el archivo.
     * @param fields valores separados de una línea
     * @param indexes posiciones de CP, colonia, municipio y estado
     * @param seen claves ya procesadas para evitar duplicados
     * @param chunk acumulador del lote actual
     * @return 1 si se agregó al lote, 0 en caso contrario
     */
    private static long collectRow(String[] fields, int[] indexes, Set<String> seen, List<String[]> chunk) {
        int max = Arrays.stream(indexes).max().orElse(Integer.MAX_VALUE);
        if (fields.length <= max) return 0;
        String cp = clean(fields[indexes[0]]);
        String colonia = lower(fields[indexes[1]]);
        String municipio = lower(fields[indexes[2]]);
        String estado = lower(fields[indexes[3]]);
        if (cp == null || !cp.matches("\\d{5}") || colonia == null || municipio == null || estado == null) return 0;
        String key = cp + "|" + colonia + "|" + municipio + "|" + estado;
        if (!seen.add(key)) return 0;
        chunk.add(new String[]{cp, colonia, municipio, estado});
        return 1;
    }

    /** Identifica las cuatro columnas requeridas en una fila encabezado.
     * @param header nombres originales de columna
     * @return posiciones CP/colonia/municipio/estado o null si no es encabezado
     */
    private int[] columnIndexes(String[] header) {
        String[] names = Arrays.stream(header).map(SepomexCsvSeeder::headerName).toArray(String[]::new);
        int cp = find(names, "d_codigo", "codigo_postal", "codigo postal");
        int colonia = find(names, "d_asenta", "colonia", "asentamiento");
        int municipio = find(names, "d_mnpio", "d_munipio", "municipio");
        int estado = find(names, "d_estado", "estado");
        return cp >= 0 && colonia >= 0 && municipio >= 0 && estado >= 0 ? new int[]{cp, colonia, municipio, estado} : null;
    }

    /** Devuelve las posiciones oficiales del archivo SEPOMEX sin encabezado.
     * @return columnas cero-based d_codigo, d_asenta, D_mnpio y d_estado
     */
    private static int[] columnsOfficial() { return new int[]{0, 1, 3, 4}; }

    /** Busca un encabezado por cualquiera de sus nombres admitidos.
     * @param names nombres normalizados
     * @param candidates opciones de nombre
     * @return posición o -1
     */
    private static int find(String[] names, String... candidates) {
        for (int i = 0; i < names.length; i++) for (String candidate : candidates)
            if (names[i].equals(candidate)) return i;
        return -1;
    }

    /** Divide una fila CSV sencilla respetando delimitador del catálogo descargado.
     * @param line línea original
     * @param delimiter pipe oficial o coma CSV
     * @return columnas limpias de comillas externas y BOM
     */
    private static String[] split(String line, char delimiter) {
        ArrayList<String> parts = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean quoted = false;
        String cleanLine = line.replace("\uFEFF", "");
        for (int i = 0; i < cleanLine.length(); i++) {
            char c = cleanLine.charAt(i);
            if (c == '"') {
                if (quoted && i + 1 < cleanLine.length() && cleanLine.charAt(i + 1) == '"') { current.append('"'); i++; }
                else quoted = !quoted;
            } else if (c == delimiter && !quoted) {
                parts.add(current.toString().trim()); current.setLength(0);
            } else current.append(c);
        }
        parts.add(current.toString().trim());
        return parts.toArray(String[]::new);
    }

    /** Normaliza etiquetas de encabezado para tolerar mayúsculas y acentos.
     * @param value etiqueta original
     * @return etiqueta normalizada
     */
    private static String headerName(String value) { return Texto.normalizar(value).replace(" ", "_"); }

    /** Limpia un campo sin cambiar códigos.
     * @param value valor de origen
     * @return valor normalizado o null
     */
    private static String clean(String value) { return Texto.limpiar(value); }

    /** Convierte datos de texto del catálogo a minúsculas.
     * @param value valor de origen
     * @return valor limpio en minúsculas o null
     */
    private static String lower(String value) {
        String result = Texto.limpiar(value);
        return result == null ? null : result.toLowerCase(Locale.ROOT);
    }
}
