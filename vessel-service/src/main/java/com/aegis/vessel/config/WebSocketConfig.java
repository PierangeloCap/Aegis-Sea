package com.aegis.vessel.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    @Override
    public void configureMessageBroker(MessageBrokerRegistry config) {
        // Broker in-memory per inviare aggiornamenti ai client iscritti su
        // /topic/vessels e /topic/alerts
        config.enableSimpleBroker("/topic");
        // Prefisso per eventuali messaggi inviati dal client verso @MessageMapping del
        // server
        config.setApplicationDestinationPrefixes("/app");
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        // Endpoint WebSocket nativo (usato da @stomp/stompjs moderno in Angular)
        registry.addEndpoint("/ws")
                .setAllowedOriginPatterns("*");

        // Fallback SockJS per client/browser che non usano WebSocket nativo
        registry.addEndpoint("/ws-sockjs")
                .setAllowedOriginPatterns("*")
                .withSockJS();
    }
}