package com.faster360.orderservice.security;

/** Roles de la plataforma: ADMIN gestiona todo, OPERADOR gestiona pedidos, CLIENTE compra. */
public enum Role {
    ADMIN, OPERADOR, CLIENTE;

    public boolean atLeast(Role required) {
        return this.ordinal() <= required.ordinal();
    }
}
