package com.faster360.orderservice.security;

/** Usuario autenticado a partir de un JWT verificado. */
public record AuthenticatedUser(String email, String tenant, Role role) {
    public static final String REQUEST_ATTRIBUTE = "faster360.user";
}
