package com.aegis.gateway.filter;

import com.aegis.gateway.security.AuthenticatedUser;
import com.aegis.gateway.security.JwtValidator;
import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;

@Component
@RequiredArgsConstructor
@Slf4j
public class JwtAuthGlobalFilter implements GlobalFilter, Ordered {

    private static final String BEARER_PREFIX = "Bearer ";
    private static final String HEADER_USER_ID = "X-User-Id";
    private static final String HEADER_USER_ROLE = "X-User-Role";
    private static final String HEADER_USER_EMAIL = "X-User-Email";
    private static final String HEADER_USER_FULLNAME = "X-User-FullName";

    private static final List<String> PUBLIC_PATH_PREFIXES = List.of(
            "/api/auth/",
            "/actuator/health",
            "/actuator/info",
            "/ws",
            "/ws-sockjs");

    private static final Set<String> AUDIT_ALLOWED_ROLES = Set.of("COMMANDER", "SUPER_ADMIN");

    private final JwtValidator jwtValidator;

    @Override
    public int getOrder() {
        // Eseguito prima dei filtri di routing, dopo la gestione CORS
        return -100;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        HttpMethod method = request.getMethod();
        String path = request.getURI().getPath();

        // 1) Preflight CORS sempre consentito
        if (HttpMethod.OPTIONS.equals(method)) {
            return chain.filter(exchange);
        }

        // 2) Anti-spoofing: rimuove sempre eventuali header X-User-* inviati dal client
        ServerHttpRequest sanitizedRequest = stripInternalIdentityHeaders(request);

        // 3) Percorsi pubblici (login/register, health check, handshake WebSocket
        // STOMP)
        if (isPublicPath(path)) {
            return chain.filter(exchange.mutate().request(sanitizedRequest).build());
        }

        // 4) Estrazione e validazione JWT Bearer
        String authHeader = sanitizedRequest.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (authHeader == null || !authHeader.startsWith(BEARER_PREFIX)) {
            return writeJsonError(exchange, HttpStatus.UNAUTHORIZED, "Token JWT mancante o formato non valido");
        }

        String token = authHeader.substring(BEARER_PREFIX.length()).trim();
        AuthenticatedUser user;
        try {
            user = jwtValidator.validateAndExtract(token);
        } catch (JwtException | IllegalArgumentException ex) {
            log.warn("JWT rifiutato su {} {}: {}", method, path, ex.getMessage());
            return writeJsonError(exchange, HttpStatus.UNAUTHORIZED, "Token JWT non valido o scaduto");
        }

        // 5) Controllo RBAC centralizzato sulle rotte protette per ruolo
        String forbiddenReason = checkRoleAuthorization(method, path, user.role());
        if (forbiddenReason != null) {
            log.warn("RBAC 403 per utente {} ({}) su {} {}", user.email(), user.role(), method, path);
            return writeJsonError(exchange, HttpStatus.FORBIDDEN, forbiddenReason);
        }

        // 6) Propagazione header verificati verso i microservizi downstream
        ServerHttpRequest enrichedRequest = sanitizedRequest.mutate()
                .header(HEADER_USER_ID, String.valueOf(user.userId()))
                .header(HEADER_USER_ROLE, user.role())
                .header(HEADER_USER_EMAIL, user.email())
                .header(HEADER_USER_FULLNAME, user.fullName())
                .build();

        return chain.filter(exchange.mutate().request(enrichedRequest).build());
    }

    private boolean isPublicPath(String path) {
        return PUBLIC_PATH_PREFIXES.stream().anyMatch(path::startsWith);
    }

    private ServerHttpRequest stripInternalIdentityHeaders(ServerHttpRequest request) {
        return request.mutate()
                .headers(headers -> {
                    headers.remove(HEADER_USER_ID);
                    headers.remove(HEADER_USER_ROLE);
                    headers.remove(HEADER_USER_EMAIL);
                    headers.remove(HEADER_USER_FULLNAME);
                })
                .build();
    }

    /**
     * Restituisce null se autorizzato, oppure il messaggio di errore 403 se il
     * ruolo non ha i permessi.
     */
    private String checkRoleAuthorization(HttpMethod method, String path, String role) {
        // Solo COMMANDER può autorizzare intercettazioni o cambiare stato alle missioni
        if (HttpMethod.POST.equals(method) && path.equals("/api/missions/intercept")) {
            if (!"COMMANDER".equals(role)) {
                return "Accesso negato: l'autorizzazione di intercettazioni è riservata al ruolo COMMANDER";
            }
        }
        if (HttpMethod.PUT.equals(method) && path.startsWith("/api/missions/") && path.endsWith("/status")) {
            if (!"COMMANDER".equals(role)) {
                return "Accesso negato: l'aggiornamento stato missioni è riservato al ruolo COMMANDER";
            }
        }

        // Solo COMMANDER e SUPER_ADMIN possono accedere all'audit log
        if (path.equals("/api/audit") || path.startsWith("/api/audit/")) {
            if (!AUDIT_ALLOWED_ROLES.contains(role)) {
                return "Accesso negato: il registro di audit è riservato a COMMANDER e SUPER_ADMIN";
            }
        }

        return null;
    }

    private Mono<Void> writeJsonError(ServerWebExchange exchange, HttpStatus status, String message) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(status);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);

        String body = """
                {"status":%d,"error":"%s","timestamp":"%s"}"""
                .formatted(status.value(), escapeJson(message), LocalDateTime.now(ZoneOffset.UTC));

        DataBuffer buffer = response.bufferFactory().wrap(body.getBytes(StandardCharsets.UTF_8));
        return response.writeWith(Mono.just(buffer));
    }

    private String escapeJson(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}