package com.faster360.rabbitadminservice.security;

import java.security.PublicKey;

/** Origen de las claves públicas con las que se verifican las firmas de los JWT. */
public interface JwksProvider {
    /** Devuelve la clave pública del 'kid' indicado, o null si no existe o no se pudo obtener. */
    PublicKey find(String kid);
}
