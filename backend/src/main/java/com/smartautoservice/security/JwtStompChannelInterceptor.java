package com.smartautoservice.security;

import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.stereotype.Component;

@Component
public class JwtStompChannelInterceptor implements ChannelInterceptor {

    private final JwtDecoder jwtDecoder;
    private final JwtAuthenticationConverter authenticationConverter;

    public JwtStompChannelInterceptor(
            JwtDecoder jwtDecoder,
            JwtAuthenticationConverter authenticationConverter) {
        this.jwtDecoder = jwtDecoder;
        this.authenticationConverter = authenticationConverter;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null) {
            throw new MessageDeliveryException(message, "Missing STOMP headers");
        }

        StompCommand command = accessor.getCommand();
        if (command == StompCommand.CONNECT) {
            authenticate(accessor, message);
        } else if (command == StompCommand.SUBSCRIBE) {
            authorizeSubscription(accessor, message);
        } else if (command == StompCommand.SEND) {
            throw new MessageDeliveryException(message, "Client messages are not supported");
        }
        return message;
    }

    private void authenticate(StompHeaderAccessor accessor, Message<?> message) {
        String header = accessor.getFirstNativeHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            throw new MessageDeliveryException(message, "A bearer token is required");
        }
        try {
            Jwt jwt = jwtDecoder.decode(header.substring("Bearer ".length()));
            Authentication authentication = authenticationConverter.convert(jwt);
            if (authentication == null || !authentication.isAuthenticated()) {
                throw new MessageDeliveryException(message, "Invalid access token");
            }
            accessor.setUser(authentication);
        } catch (JwtException exception) {
            throw new MessageDeliveryException(message, "Invalid access token", exception);
        }
    }

    private void authorizeSubscription(StompHeaderAccessor accessor, Message<?> message) {
        Authentication authentication = (Authentication) accessor.getUser();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new MessageDeliveryException(message, "Authentication is required");
        }

        String destination = accessor.getDestination();
        boolean workshopTopic = "/topic/appointments".equals(destination)
                && (hasRole(authentication, "ROLE_ADMIN") || hasRole(authentication, "ROLE_MECHANIC"));
        boolean personalQueue = "/user/queue/notifications".equals(destination)
                && hasRole(authentication, "ROLE_CLIENT");
        if (!workshopTopic && !personalQueue) {
            throw new MessageDeliveryException(message, "Not authorized to subscribe to this destination");
        }
    }

    private static boolean hasRole(Authentication authentication, String role) {
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals(role));
    }
}
