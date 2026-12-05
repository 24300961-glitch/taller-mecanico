package mx.tallermecanico.app.config;

import jakarta.servlet.FilterChain;
import mx.tallermecanico.app.auth.PasskeyMfaService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class SegundoFactorFilterTest {
    private final PasskeyMfaService mfa = mock(PasskeyMfaService.class);
    private final SegundoFactorFilter filter = new SegundoFactorFilter();

    SegundoFactorFilterTest() {
        filter.setPasskeyMfaService(mfa);
    }

    @Test
    void sesionPendiente_bloqueaAccesoAlPanel() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/dashboard");
        when(mfa.estaPendiente(request.getSession(false))).thenReturn(true);
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        assertEquals(302, response.getStatus());
        assertEquals("/login?windowsHello=true", response.getRedirectedUrl());
        verifyNoInteractions(chain);
    }

    @Test
    void sesionSinPasskey_puedeAbrirSoloElAltaDeWindowsHello() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/webauthn/register");
        var session = request.getSession();
        when(mfa.estaPendiente(session)).thenReturn(true);
        when(mfa.requiereRegistro(session)).thenReturn(true);
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
        assertEquals(false, session.getAttribute(PasskeyMfaService.REGISTRO_PENDIENTE));
    }
}
