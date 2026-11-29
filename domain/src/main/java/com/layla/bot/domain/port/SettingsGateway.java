package com.layla.bot.domain.port;

/**
 * Contrato para leer los ajustes del bot (claves, auto_activo, etc.).
 * :app implementa este puerto con SecurePrefs.
 */
public interface SettingsGateway {

    /** ¿La respuesta automática está activada? */
    boolean autoActivo();

    /** Cuenta de Cloudflare. */
    String cfAccount();

    /** Token de Cloudflare. */
    String cfToken();
}