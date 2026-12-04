package mx.tallermecanico.app.auth;

import mx.tallermecanico.app.audit.AuditService;
import mx.tallermecanico.app.error.NegocioException;
import org.springframework.http.HttpStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RateLimitServiceTest {

    @Mock IntentosAccesoRepository intentos;
    @Mock AuditService audit;

    @Test
    void bloqueaAlQuintoIntentoFallidoDuranteTreintaMinutos() {
        AtomicReference<IntentosAcceso> estado = new AtomicReference<>();
        when(intentos.findByIdentificadorAndTipo("persona@taller.mx", "EMAIL"))
                .thenAnswer(ignored -> Optional.ofNullable(estado.get()));
        when(intentos.save(any(IntentosAcceso.class))).thenAnswer(invocation -> {
            IntentosAcceso guardado = invocation.getArgument(0);
            estado.set(guardado);
            return guardado;
        });
        RateLimitService servicio = new RateLimitService(intentos, audit);

        for (int intento = 1; intento < 5; intento++) {
            assertFalse(servicio.registrarFallido("persona@taller.mx", "EMAIL"));
        }
        Instant antesDelQuinto = Instant.now();

        assertTrue(servicio.registrarFallido("persona@taller.mx", "EMAIL"));
        IntentosAcceso registro = estado.get();
        assertEquals(5, registro.getIntentosFallidos());
        assertNotNull(registro.getBloqueadoHasta());
        assertFalse(registro.getBloqueadoHasta().isBefore(antesDelQuinto.plusSeconds(30 * 60)));
        NegocioException bloqueo = assertThrows(NegocioException.class,
                () -> servicio.verificarAcceso("persona@taller.mx", "EMAIL"));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, bloqueo.getStatus());
        verify(audit).record("SEGURIDAD", null, "ACCESO_BLOQUEADO", "persona@taller.mx",
                "tipo=EMAIL intentos=5");
    }
}
