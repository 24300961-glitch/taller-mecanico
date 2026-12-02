package mx.tallermecanico.app.vehiculos;

import mx.tallermecanico.app.error.NegocioException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Pruebas del almacenamiento de fotos de vehículos usando un directorio temporal (no la base de datos). */
class VehiculoFotoStorageTest {

    @TempDir Path storageDir;

    private VehiculoFotoStorage storage() {
        return new VehiculoFotoStorage(storageDir.toString());
    }

    private MultipartFile foto(String nombre, byte[] bytes, long size) {
        MultipartFile archivo = mock(MultipartFile.class);
        when(archivo.getOriginalFilename()).thenReturn(nombre);
        when(archivo.getSize()).thenReturn(size);
        try {
            when(archivo.getBytes()).thenReturn(bytes);
        } catch (java.io.IOException ex) {
            throw new java.io.UncheckedIOException(ex);
        }
        when(archivo.isEmpty()).thenReturn(false);
        return archivo;
    }

    @Test
    void guardar_aceptaJpgValidoYDevuelveRutaPublica() {
        // Arrange
        byte[] jpg = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x00};
        VehiculoFotoStorage fotos = storage();

        // Act
        String ruta = fotos.guardar(foto("imagen.jpg", jpg, jpg.length));

        // Assert
        assertNotNull(ruta);
        assertTrue(ruta.startsWith("/storage/vehiculos/"));
        assertTrue(ruta.endsWith(".jpg"));
        assertTrue(Files.exists(storageDir.resolve(ruta.substring(ruta.lastIndexOf('/') + 1))));
    }

    @Test
    void guardar_aceptaPngYWebPValidos() {
        // Arrange
        byte[] png = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00};
        byte[] webp = new byte[]{0x52, 0x49, 0x46, 0x46, 0x00, 0x00, 0x00, 0x00, 0x57, 0x45, 0x42, 0x50, 0x00};
        VehiculoFotoStorage fotos = storage();

        // Act
        String pngRuta = fotos.guardar(foto("imagen.png", png, png.length));
        String webpRuta = fotos.guardar(foto("imagen.webp", webp, webp.length));

        // Assert
        assertTrue(pngRuta.endsWith(".png"));
        assertTrue(webpRuta.endsWith(".webp"));
    }

    @Test
    void guardar_rechazaArchivoVacioONulo() {
        // Arrange
        VehiculoFotoStorage fotos = storage();
        MultipartFile vacio = mock(MultipartFile.class);
        when(vacio.isEmpty()).thenReturn(true);

        // Act & Assert
        NegocioException ex = assertThrows(NegocioException.class, () -> fotos.guardar(vacio));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());

        assertThrows(NegocioException.class, () -> fotos.guardar(null));
    }

    @Test
    void guardar_rechazaExtensionInvalida() {
        // Arrange
        VehiculoFotoStorage fotos = storage();
        MultipartFile txt = foto("documento.txt", new byte[]{1, 2, 3}, 3);

        // Act & Assert
        NegocioException ex = assertThrows(NegocioException.class, () -> fotos.guardar(txt));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
    }

    @Test
    void guardar_rechazaFirmaInvalida() {
        // Arrange
        VehiculoFotoStorage fotos = storage();
        byte[] falsoJpg = new byte[]{0x00, 0x01, 0x02};
        MultipartFile archivo = foto("falso.jpg", falsoJpg, falsoJpg.length);

        // Act & Assert
        NegocioException ex = assertThrows(NegocioException.class, () -> fotos.guardar(archivo));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
    }

    @Test
    void guardar_rechazaFotoDemasiadoGrande() {
        // Arrange
        VehiculoFotoStorage fotos = storage();
        long maximo = 15L * 1024 * 1024;
        byte[] grande = new byte[(int) (maximo + 1)];
        MultipartFile archivo = foto("grande.jpg", grande, grande.length);

        // Act & Assert
        NegocioException ex = assertThrows(NegocioException.class, () -> fotos.guardar(archivo));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
    }

    @Test
    void recurso_devuelveRutaParaNombresValidosYNullParaPeligrosos() {
        // Arrange
        VehiculoFotoStorage fotos = storage();

        // Act & Assert
        assertNull(fotos.recurso(null));
        assertNull(fotos.recurso("../etc/passwd"));
        assertNull(fotos.recurso("script.jsp"));
        assertNull(fotos.recurso(""));

        // Nombres que pasan el regex devuelven la ruta resuelta (independientemente de que existan).
        assertNotNull(fotos.recurso("uuid-foto.jpg"));
        assertNotNull(fotos.recurso("abc123-def456.webp"));
        assertNotNull(fotos.recurso("IMAGEN.JPG"));
    }
}
