package mx.tallermecanico.app.auth;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.ArrayList;
import java.util.List;
import mx.tallermecanico.app.seguridad.Rol;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

class CodigoRespaldoServiceTest {
    @Test void generaOchoCodigosYCadaUnoSeAceptaUnaSolaVez() {
        CodigoRespaldoRepository repo = mock(CodigoRespaldoRepository.class);
        List<CodigoRespaldo> guardados = new ArrayList<>();
        when(repo.save(any())).thenAnswer(inv -> { var c = inv.getArgument(0, CodigoRespaldo.class); guardados.add(c); return c; });
        when(repo.findByUserAndUsadoEnIsNull(any())).thenAnswer(inv -> guardados.stream().filter(c -> !c.isUsado()).toList());
        CodigoRespaldoService service = new CodigoRespaldoService(repo, new BCryptPasswordEncoder(4));
        UserAccount user = new UserAccount("qa@example.test", "QA User", "hash", (Rol) null);
        List<String> raw = service.generar(user);
        assertEquals(8, raw.size());
        assertTrue(user.isBackupCodeMfaEnabled());
        assertTrue(service.consumir(user, raw.get(0).toLowerCase()));
        assertFalse(service.consumir(user, raw.get(0)));
        assertEquals(7, service.restantes(user));
    }
}
