package mx.tallermecanico.app.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import mx.tallermecanico.app.auth.RateLimitService;
import mx.tallermecanico.app.error.NegocioException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockFilterChain;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.*;

class RateLimitFilterTest {

    @Test
    void accesoBloqueadoDevuelve429JsonYSinContinuarLaCadena() throws Exception {
        RateLimitService rateLimit = mock(RateLimitService.class);
        doThrow(new NegocioException(HttpStatus.TOO_MANY_REQUESTS, "Acceso bloqueado.",
                Map.of("codigo", "ACCESO_BLOQUEADO")))
                .when(rateLimit).verificarAcceso("persona@taller.mx", "EMAIL");
        RateLimitFilter filter = new RateLimitFilter(rateLimit, new ObjectMapper());
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/login");
        request.setParameter("email", "persona@taller.mx");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertEquals(429, response.getStatus());
        assertTrue(response.getContentType().startsWith("application/json"));
        assertFalse(response.getContentAsString().isBlank());
        assertEquals(null, chain.getRequest());
        verify(rateLimit, never()).verificarAcceso("127.0.0.1", "IP");
    }
}
