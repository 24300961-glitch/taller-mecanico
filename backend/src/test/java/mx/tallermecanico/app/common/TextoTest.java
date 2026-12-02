package mx.tallermecanico.app.common;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Pruebas de las utilidades de texto compartidas. */
class TextoTest {

    @Test
    void limpiar_eliminaEspaciosYDevuelveNullCuandoVacio() {
        // Arrange
        String crudo = "  hola   mundo ";

        // Act
        String limpio = Texto.limpiar(crudo);

        // Assert
        assertEquals("hola mundo", limpio);
        assertNull(Texto.limpiar(null));
        assertNull(Texto.limpiar("   "));
    }

    @Test
    void normalizar_eliminaAcentosYpasaAMinusculas() {
        // Arrange
        String crudo = "Café";

        // Act
        String normalizado = Texto.normalizar(crudo);

        // Assert
        assertEquals("cafe", normalizado);
        assertNull(Texto.normalizar(null));
    }

    @Test
    void soloDigitos_mantieneSoloNumeros() {
        // Arrange
        String crudo = "+52 (55) 1234-5678";

        // Act
        String digitos = Texto.soloDigitos(crudo);

        // Assert
        // Hallazgo QA: soloDigitos conserva la lada internacional; no recorta a 10 dígitos.
        assertEquals("525512345678", digitos);
        assertNull(Texto.soloDigitos("abc"));
        assertNull(Texto.soloDigitos(null));
    }

    @Test
    void correo_pasaAMinusculas() {
        // Arrange
        String crudo = " Juan@Ejemplo.Com";

        // Act
        String correo = Texto.correo(crudo);

        // Assert
        assertEquals("juan@ejemplo.com", correo);
        assertNull(Texto.correo(null));
    }

    @Test
    void alfanumericoMayusculas_eliminaSimbolos() {
        // Arrange
        String crudo = "a b-c!123";

        // Act
        String resultado = Texto.alfanumericoMayusculas(crudo);

        // Assert
        assertEquals("ABC123", resultado);
        assertNull(Texto.alfanumericoMayusculas(null));
    }

    @Test
    void placa_pasaAMayusculasYReemplazaEspacios() {
        // Arrange
        String crudo = "abc 1234";

        // Act
        String placa = Texto.placa(crudo);

        // Assert
        assertEquals("ABC-1234", placa);
        assertNull(Texto.placa(null));
    }
}
