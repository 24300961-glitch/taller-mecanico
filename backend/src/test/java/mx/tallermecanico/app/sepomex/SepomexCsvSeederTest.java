package mx.tallermecanico.app.sepomex;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Pruebas del seeder SEPOMEX contra H2 en memoria (sin tocar la base real). */
@DataJpaTest
@DisplayName("SepomexCsvSeeder: carga por lotes e idempotencia")
class SepomexCsvSeederTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private CodigoPostalRepository repository;

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Carga archivo oficial ISO-8859-1 con múltiples lotes, acentos y deduplicación")
    void cargaArchivoOficialPorLotes() throws Exception {
        Path archivo = tempDir.resolve("CPdescarga.txt");
        StringBuilder sb = new StringBuilder();
        sb.append("El Catálogo Nacional de Códigos Postales, es elaborado por Correos de México...\n");
        sb.append("d_codigo|d_asenta|d_tipo_asenta|D_mnpio|d_estado|d_ciudad\n");
        sb.append("01000|San Ángel|Colonia|Álvaro Obregón|Ciudad de México|Ciudad de México\n");
        sb.append("01000|San Ángel|Colonia|Álvaro Obregón|Ciudad de México|Ciudad de México\n");
        for (int i = 1; i <= 1204; i++) {
            sb.append(String.format("%05d|Colonia %d|Colonia|Municipio %d|Estado Test|Ciudad\n",
                    10000 + (i / 10), i, i % 5));
        }
        Files.writeString(archivo, sb.toString(), StandardCharsets.ISO_8859_1);

        SepomexCsvSeeder seeder = new SepomexCsvSeeder(jdbcTemplate, repository, archivo.toString(), true);
        seeder.run(new DefaultApplicationArguments());

        assertEquals(1205L, repository.count());
        List<CodigoPostal> cp01000 = repository.findByCodigoPostalOrderByEstadoAscMunicipioAscColoniaAsc("01000");
        assertEquals(1, cp01000.size());
        assertEquals("san ángel", cp01000.getFirst().getColonia());
        assertEquals("álvaro obregón", cp01000.getFirst().getMunicipio());
        assertEquals("ciudad de méxico", cp01000.getFirst().getEstado());
    }

    @Test
    @DisplayName("Omite carga cuando importar=false o el catálogo ya tiene filas")
    void omiteSiDesactivadoOYaPoblado() throws Exception {
        Path archivo = tempDir.resolve("cp.txt");
        Files.writeString(archivo, "d_codigo|d_asenta|d_tipo_asenta|D_mnpio|d_estado\n01000|San Ángel|Colonia|Álvaro Obregón|Ciudad de México\n", StandardCharsets.ISO_8859_1);

        new SepomexCsvSeeder(jdbcTemplate, repository, archivo.toString(), false)
                .run(new DefaultApplicationArguments());
        assertEquals(0L, repository.count());

        new SepomexCsvSeeder(jdbcTemplate, repository, archivo.toString(), true)
                .run(new DefaultApplicationArguments());
        assertEquals(1L, repository.count());

        Files.writeString(archivo, "d_codigo|d_asenta|d_tipo_asenta|D_mnpio|d_estado\n01010|Los Alpes|Colonia|Álvaro Obregón|Ciudad de México\n", StandardCharsets.ISO_8859_1);
        new SepomexCsvSeeder(jdbcTemplate, repository, archivo.toString(), true)
                .run(new DefaultApplicationArguments());
        assertEquals(1L, repository.count());
    }
}
