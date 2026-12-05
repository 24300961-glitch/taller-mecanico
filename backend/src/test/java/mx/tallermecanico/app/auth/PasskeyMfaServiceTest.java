package mx.tallermecanico.app.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.webauthn.api.Bytes;
import org.springframework.security.web.webauthn.api.CredentialRecord;
import org.springframework.security.web.webauthn.api.PublicKeyCredentialUserEntity;
import org.springframework.security.web.webauthn.management.PublicKeyCredentialUserEntityRepository;
import org.springframework.security.web.webauthn.management.UserCredentialRepository;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

class PasskeyMfaServiceTest {
    private final PublicKeyCredentialUserEntityRepository users = mock(PublicKeyCredentialUserEntityRepository.class);
    private final UserCredentialRepository credentials = mock(UserCredentialRepository.class);
    private final PasskeyMfaService service = new PasskeyMfaService(users, credentials);

    @Test
    void iniciar_marcaAltaCuandoLaCuentaNoTienePasskey() {
        HttpServletRequest request = mock(HttpServletRequest.class);
        HttpSession session = mock(HttpSession.class);
        when(request.getSession(true)).thenReturn(session);
        when(users.findByUsername("ana@taller.mx")).thenReturn(null);

        assertTrue(service.iniciar("ana@taller.mx", request));

        verify(session).setAttribute(PasskeyMfaService.SESION_PENDIENTE, true);
        verify(session).setAttribute(PasskeyMfaService.USUARIO_PENDIENTE, "ana@taller.mx");
        verify(session).setAttribute(PasskeyMfaService.REGISTRO_PENDIENTE, true);
    }

    @Test
    void iniciar_noPermiteReenrolamientoCuandoYaHayPasskey() {
        HttpServletRequest request = mock(HttpServletRequest.class);
        HttpSession session = mock(HttpSession.class);
        PublicKeyCredentialUserEntity user = mock(PublicKeyCredentialUserEntity.class);
        Bytes userId = mock(Bytes.class);
        when(request.getSession(true)).thenReturn(session);
        when(users.findByUsername("ana@taller.mx")).thenReturn(user);
        when(user.getId()).thenReturn(userId);
        when(credentials.findByUserId(userId)).thenReturn(List.of(mock(CredentialRecord.class)));

        assertFalse(service.iniciar("ana@taller.mx", request));

        verify(session).setAttribute(PasskeyMfaService.REGISTRO_PENDIENTE, false);
    }

    @Test
    void exigirParaSesionExistente_llevaSesionesPreviasAlAltaObligatoria() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        var session = request.getSession();
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new UsernamePasswordAuthenticationToken(
                "ana@taller.mx", "password", List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));
        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, context);
        when(users.findByUsername("ana@taller.mx")).thenReturn(null);

        service.exigirParaSesionExistente(request);

        assertTrue(service.estaPendiente(session));
        assertTrue(service.requiereRegistro(session));
    }
}
