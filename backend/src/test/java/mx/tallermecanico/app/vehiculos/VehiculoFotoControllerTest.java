package mx.tallermecanico.app.vehiculos;

import mx.tallermecanico.app.error.NegocioException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Pruebas del controlador de fotos de vehículos con almacenamiento mockeado. */
@ExtendWith(MockitoExtension.class)
class VehiculoFotoControllerTest {

    @Mock VehiculoFotoStorage almacenamiento;

    private VehiculoFotoController controlador() {
        return new VehiculoFotoController(almacenamiento);
    }

    @Test
    void subir_devuelveRutaPublicaYMensaje() {
        // Arrange
        MultipartFile foto = mock(MultipartFile.class);
        when(almacenamiento.guardar(foto)).thenReturn("/storage/vehiculos/uuid-foto.jpg");

        // Act
        Map<String, Object> resultado = controlador().subir(foto);

        // Assert
        assertEquals("/storage/vehiculos/uuid-foto.jpg", resultado.get("ruta"));
        assertEquals("Foto agregada correctamente.", resultado.get("message"));
        verify(almacenamiento).guardar(foto);
    }

    @Test
    void subir_propagaExcepcionDelAlmacenamiento() {
        // Arrange
        MultipartFile foto = mock(MultipartFile.class);
        when(almacenamiento.guardar(foto))
                .thenThrow(new NegocioException(HttpStatus.BAD_REQUEST, "Selecciona una imagen para subir."));

        // Act & Assert
        NegocioException ex = assertThrows(NegocioException.class, () -> controlador().subir(foto));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
    }

    @Test
    void ver_devuelve200ConLaImagenCuandoElArchivoExiste() throws Exception {
        // Arrange
        Path archivo = java.nio.file.Files.createTempFile("foto", ".jpg");
        archivo.toFile().deleteOnExit();
        java.nio.file.Files.write(archivo, new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF});
        when(almacenamiento.recurso("uuid-foto.jpg")).thenReturn(archivo);

        // Act
        ResponseEntity<Resource> respuesta = controlador().ver("uuid-foto.jpg");

        // Assert
        assertEquals(HttpStatus.OK, respuesta.getStatusCode());
        assertNotNull(respuesta.getBody());
        archivo.toFile().delete();
    }

    @Test
    void ver_lanza404CuandoArchivoNoExiste() {
        // Arrange
        when(almacenamiento.recurso("no-existe.jpg")).thenReturn(null);

        // Act & Assert
        NegocioException ex = assertThrows(NegocioException.class, () -> controlador().ver("no-existe.jpg"));
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
    }
}
