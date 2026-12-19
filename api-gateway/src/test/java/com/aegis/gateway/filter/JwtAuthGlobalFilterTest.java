package com.aegis.gateway.filter;

import com.aegis.gateway.security.AuthenticatedUser;
import com.aegis.gateway.security.JwtValidator;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JwtAuthGlobalFilterTest {

    @Mock
    private JwtValidator jwtValidator;

    @Mock
    private GatewayFilterChain chain;

    private JwtAuthGlobalFilter filter;

    @BeforeEach
    void setUp() {
        filter = new JwtAuthGlobalFilter(jwtValidator);
        lenient().when(chain.filter(any(ServerWebExchange.class))).thenReturn(Mono.empty());
    }

    @Test
    void publicAuthRouteShouldPassThroughAndStripSpoofedHeaders() {
        MockServerHttpRequest request = MockServerHttpRequest.post("/api/auth/login")
                .header("X-User-Role", "COMMANDER")
                .header("X-User-Id", "999")
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        filter.filter(exchange, chain).block();

        ArgumentCaptor<ServerWebExchange> captor = ArgumentCaptor.forClass(ServerWebExchange.class);
        verify(chain).filter(captor.capture());
        HttpHeaders forwardedHeaders = captor.getValue().getRequest().getHeaders();
        assertThat(forwardedHeaders.containsHeader("X-User-Role")).isFalse();
        assertThat(forwardedHeaders.containsHeader("X-User-Id")).isFalse();
    }

    @Test
    void optionsPreflightShouldPassThroughWithoutToken() {
        MockServerHttpRequest request = MockServerHttpRequest.options("/api/missions/intercept").build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        filter.filter(exchange, chain).block();

        verify(chain).filter(any(ServerWebExchange.class));
    }

    @Test
    void protectedRouteShouldReturn401WhenTokenMissing() {
        MockServerHttpRequest request = MockServerHttpRequest.get("/api/vessels").build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        filter.filter(exchange, chain).block();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        verify(chain, never()).filter(any());
    }

    @Test
    void protectedRouteShouldReturn401WhenTokenInvalid() {
        when(jwtValidator.validateAndExtract("bad-token")).thenThrow(new JwtException("invalid"));
        MockServerHttpRequest request = MockServerHttpRequest.get("/api/vessels")
                .header(HttpHeaders.AUTHORIZATION, "Bearer bad-token")
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        filter.filter(exchange, chain).block();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        verify(chain, never()).filter(any());
    }

    @Test
    void interceptRouteShouldReturn403ForOperator() {
        when(jwtValidator.validateAndExtract("op-token"))
                .thenReturn(new AuthenticatedUser(2L, "op@aegis.mil", "OPERATOR", "Luigi Bianchi"));

        MockServerHttpRequest request = MockServerHttpRequest.post("/api/missions/intercept")
                .header(HttpHeaders.AUTHORIZATION, "Bearer op-token")
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        filter.filter(exchange, chain).block();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        verify(chain, never()).filter(any());
    }

    @Test
    void interceptRouteShouldForwardAndPropagateVerifiedHeadersForCommander() {
        when(jwtValidator.validateAndExtract("cmd-token"))
                .thenReturn(new AuthenticatedUser(1L, "cmd@aegis.mil", "COMMANDER", "Mario Rossi"));

        MockServerHttpRequest request = MockServerHttpRequest.post("/api/missions/intercept")
                .header(HttpHeaders.AUTHORIZATION, "Bearer cmd-token")
                .header("X-User-Role", "FAKE_ROLE")
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        filter.filter(exchange, chain).block();

        ArgumentCaptor<ServerWebExchange> captor = ArgumentCaptor.forClass(ServerWebExchange.class);
        verify(chain).filter(captor.capture());
        HttpHeaders forwarded = captor.getValue().getRequest().getHeaders();
        assertThat(forwarded.getFirst("X-User-Id")).isEqualTo("1");
        assertThat(forwarded.getFirst("X-User-Role")).isEqualTo("COMMANDER");
        assertThat(forwarded.getFirst("X-User-Email")).isEqualTo("cmd@aegis.mil");
        assertThat(forwarded.getFirst("X-User-FullName")).isEqualTo("Mario Rossi");
    }

    @Test
    void auditRouteShouldReturn403ForOperator() {
        when(jwtValidator.validateAndExtract("op-token"))
                .thenReturn(new AuthenticatedUser(2L, "op@aegis.mil", "OPERATOR", "Luigi Bianchi"));

        MockServerHttpRequest request = MockServerHttpRequest.get("/api/audit")
                .header(HttpHeaders.AUTHORIZATION, "Bearer op-token")
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        filter.filter(exchange, chain).block();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        verify(chain, never()).filter(any());
    }

    @Test
    void auditRouteShouldPassForSuperAdmin() {
        when(jwtValidator.validateAndExtract("admin-token"))
                .thenReturn(new AuthenticatedUser(9L, "admin@aegis.mil", "SUPER_ADMIN", "Admin"));

        MockServerHttpRequest request = MockServerHttpRequest.get("/api/audit")
                .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token")
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        filter.filter(exchange, chain).block();

        verify(chain).filter(any(ServerWebExchange.class));
    }

    @Test
    void vesselsRouteShouldPassForOperator() {
        when(jwtValidator.validateAndExtract("op-token"))
                .thenReturn(new AuthenticatedUser(2L, "op@aegis.mil", "OPERATOR", "Luigi Bianchi"));

        MockServerHttpRequest request = MockServerHttpRequest.get("/api/vessels")
                .header(HttpHeaders.AUTHORIZATION, "Bearer op-token")
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        filter.filter(exchange, chain).block();

        verify(chain).filter(any(ServerWebExchange.class));
    }
}