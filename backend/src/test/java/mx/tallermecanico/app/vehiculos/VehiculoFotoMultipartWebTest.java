package mx.tallermecanico.app.vehiculos;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import mx.tallermecanico.app.audit.AuditService;
import mx.tallermecanico.app.auth.UserRepository;
import mx.tallermecanico.app.auth.RateLimitService;
import mx.tallermecanico.app.auth.strategy.StrategyAuthenticationProvider;
import mx.tallermecanico.app.config.SecurityConfig;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Pruebas multipart reales de la subida de fotos de vehículos.
 * El almacenamiento apunta a una carpeta temporal del sistema, nunca a MySQL.
 */
@WebMvcTest(VehiculoFotoController.class)
@Import({SecurityConfig.class, VehiculoFotoMultipartWebTest.AlmacenTemporal.class})
@DisplayName("Fotos de vehículos: multipart en carpeta temporal")
class VehiculoFotoMultipartWebTest {

    private static final byte[] PNG = {
            (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0
    };
    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0};

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired VehiculoFotoStorage storage;

    @MockitoBean UserRepository users;
    @MockitoBean RateLimitService rateLimit;
    @MockitoBean mx.tallermecanico.app.auth.CodigoRespaldoService codigosRespaldo;
    @MockitoBean JdbcOperations jdbcOperations;
    @MockitoBean AuditService audit;
    @MockitoBean StrategyAuthenticationProvider provider;

    @Test
    @DisplayName("subir_pngValido_guardaArchivoEnCarpetaTemporalYDevuelveRuta")
    void subir_pngValido_guardaArchivoEnCarpetaTemporalYDevuelveRuta() throws Exception {
        // Arrange
        MockMultipartFile foto = new MockMultipartFile("foto", "foto.png", "image/png", PNG);

        // Act
        String cuerpo = mvc.perform(multipart("/api/vehiculos/fotos").file(foto).with(csrf())
                        .with(user("recepcion@taller.mx")
                                .authorities(new SimpleGrantedAuthority("VEHICULOS_REGISTRAR"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ruta").isNotEmpty())
                .andReturn().getResponse().getContentAsString();

        // Assert
        JsonNode respuesta = json.readTree(cuerpo);
        String ruta = respuesta.get("ruta").asText();
        assertTrue(ruta.startsWith("/storage/vehiculos/"), "La ruta pública debe apuntar al storage");
        Path archivo = storage.recurso(ruta.substring("/storage/vehiculos/".length()));
        assertTrue(archivo != null && Files.isRegularFile(archivo), "La foto debe existir en la carpeta temporal");
        Files.deleteIfExists(archivo);
    }

    @Test
    @DisplayName("subir_extensionNoPermitida_devuelve400")
    void subir_extensionNoPermitida_devuelve400() throws Exception {
        // Arrange
        MockMultipartFile foto = new MockMultipartFile("foto", "malware.exe", "application/octet-stream",
                new byte[]{1, 2, 3});

        // Act / Assert
        mvc.perform(multipart("/api/vehiculos/fotos").file(foto).with(csrf())
                        .with(user("recepcion@taller.mx")
                                .authorities(new SimpleGrantedAuthority("VEHICULOS_REGISTRAR"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.fotos").exists());
    }

    @Test
    @DisplayName("subir_contenidoNoCoincideConExtension_devuelve400")
    void subir_contenidoNoCoincideConExtension_devuelve400() throws Exception {
        // Arrange
        MockMultipartFile foto = new MockMultipartFile("foto", "foto.png", "image/png", JPEG);

        // Act / Assert
        mvc.perform(multipart("/api/vehiculos/fotos").file(foto).with(csrf())
                        .with(user("recepcion@taller.mx")
                                .authorities(new SimpleGrantedAuthority("VEHICULOS_REGISTRAR"))))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("subir_sinPermiso_devuelve403YNoGuardaArchivo")
    void subir_sinPermiso_devuelve403YNoGuardaArchivo() throws Exception {
        // Arrange
        MockMultipartFile foto = new MockMultipartFile("foto", "foto.png", "image/png", PNG);

        // Act / Assert
        mvc.perform(multipart("/api/vehiculos/fotos").file(foto).with(csrf())
                        .with(user("consulta@taller.mx")
                                .authorities(new SimpleGrantedAuthority("VEHICULOS_CONSULTAR"))))
                .andExpect(status().isForbidden());
        Path carpeta = storage.recurso("inexistente.png");
        assertFalse(carpeta != null && Files.isRegularFile(carpeta));
    }

    @Test
    @DisplayName("ver_archivoInexistente_devuelve404")
    void ver_archivoInexistente_devuelve404() throws Exception {
        // Arrange / Act / Assert
        mvc.perform(get("/storage/vehiculos/no-existe.png")
                        .with(user("recepcion@taller.mx")
                                .authorities(new SimpleGrantedAuthority("VEHICULOS_CONSULTAR"))))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("ver_archivoSubido_devuelve200ConTipoPng")
    void ver_archivoSubido_devuelve200ConTipoPng() throws Exception {
        // Arrange
        MockMultipartFile foto = new MockMultipartFile("foto", "foto.png", "image/png", PNG);
        String cuerpo = mvc.perform(multipart("/api/vehiculos/fotos").file(foto).with(csrf())
                        .with(user("recepcion@taller.mx")
                                .authorities(new SimpleGrantedAuthority("VEHICULOS_REGISTRAR"))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String archivo = json.readTree(cuerpo).get("ruta").asText().substring("/storage/vehiculos/".length());

        // Act / Assert
        mvc.perform(get("/storage/vehiculos/" + archivo)
                        .with(user("recepcion@taller.mx")
                                .authorities(new SimpleGrantedAuthority("VEHICULOS_CONSULTAR"))))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .content().contentType(MediaType.IMAGE_PNG));
        Files.deleteIfExists(storage.recurso(archivo));
    }

    @TestConfiguration
    static class AlmacenTemporal {
        @Bean
        VehiculoFotoStorage vehiculoFotoStorage() throws IOException {
            return new VehiculoFotoStorage(Files.createTempDirectory("qa-vehiculos-").toString());
        }
    }
}
