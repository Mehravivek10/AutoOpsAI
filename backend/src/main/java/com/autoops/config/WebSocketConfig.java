package com.autoops.config;

import com.autoops.constants.WebSocketConstants;
import com.autoops.security.SessionAuthenticator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private static final Set<String> SUBSCRIPTIONS = Set.of(
            WebSocketConstants.USER_DEST_PREFIX + WebSocketConstants.TOPIC_DASHBOARD_PROGRESS,
            WebSocketConstants.USER_DEST_PREFIX + WebSocketConstants.TOPIC_DASHBOARD_STATUS,
            WebSocketConstants.USER_DEST_PREFIX + WebSocketConstants.TOPIC_RESOURCE_STATUS,
            WebSocketConstants.USER_DEST_PREFIX + WebSocketConstants.TOPIC_MONITORING_EVENTS);

    private final SessionAuthenticator authenticator;
    private final Map<String, UsernamePasswordAuthenticationToken> connections = new ConcurrentHashMap<>();
    private final List<String> allowedOrigins;

    public WebSocketConfig(
            SessionAuthenticator authenticator,
            @Value("#{'${app.cors.allowed-origins:http://localhost:5173,http://127.0.0.1:5173,http://localhost:4173,http://127.0.0.1:4173}'.split(',')}")
            List<String> allowedOrigins) {
        this.authenticator = authenticator;
        this.allowedOrigins = allowedOrigins.stream()
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .toList();
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint(WebSocketConstants.CONNECT_ENDPOINT)
                .setAllowedOrigins(allowedOrigins.toArray(String[]::new))
                .withSockJS();
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker(WebSocketConstants.TOPIC_PREFIX, WebSocketConstants.QUEUE_PREFIX);
        registry.setApplicationDestinationPrefixes(WebSocketConstants.APP_PREFIX);
        registry.setUserDestinationPrefix(WebSocketConstants.USER_DEST_PREFIX);
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(new ChannelInterceptor() {
            @Override
            public Message<?> preSend(Message<?> message, MessageChannel channel) {
                StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
                if (accessor == null) {
                    throw forbidden();
                }

                StompCommand command = accessor.getCommand();
                if (command == StompCommand.CONNECT || command == StompCommand.STOMP) {
                    var authentication = authenticator.authenticate(accessor.getFirstNativeHeader("Authorization"))
                            .filter(auth -> auth.getAuthorities().stream()
                                    .anyMatch(role -> role.getAuthority().equals("ROLE_USER")))
                            .orElseThrow(WebSocketConfig::forbidden);
                    accessor.removeNativeHeader("Authorization");
                    if (connections.putIfAbsent(accessor.getSessionId(), authentication) != null) {
                        throw forbidden();
                    }
                    accessor.setUser(authentication);
                    return message;
                }

                // The broker handles connection cleanup and heartbeats without application data.
                if (command == StompCommand.DISCONNECT || command == StompCommand.UNSUBSCRIBE
                        || accessor.getMessageType() == SimpMessageType.HEARTBEAT) {
                    return message;
                }

                if (command == StompCommand.SUBSCRIBE && accessor.getDestination() != null
                        && SUBSCRIPTIONS.contains(accessor.getDestination())
                        && isActive(accessor.getSessionId())) {
                    return message;
                }
                throw forbidden();
            }
        });
    }

    @Override
    public void configureClientOutboundChannel(ChannelRegistration registration) {
        registration.interceptors(new ChannelInterceptor() {
            @Override
            public Message<?> preSend(Message<?> message, MessageChannel channel) {
                var headers = message.getHeaders();
                if (SimpMessageHeaderAccessor.getMessageType(headers) == SimpMessageType.MESSAGE
                        && !isActive(SimpMessageHeaderAccessor.getSessionId(headers))) {
                    return null;
                }
                return message;
            }
        });
    }

    @EventListener
    public void disconnected(SessionDisconnectEvent event) {
        connections.remove(event.getSessionId());
    }

    private boolean isActive(String socketId) {
        var authentication = socketId == null ? null : connections.get(socketId);
        return authentication != null && authenticator.isActive(authentication);
    }

    private static AccessDeniedException forbidden() {
        return new AccessDeniedException("Forbidden STOMP operation");
    }
}
