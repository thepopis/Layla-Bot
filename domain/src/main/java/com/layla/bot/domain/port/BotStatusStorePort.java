package com.layla.bot.domain.port;

import com.layla.bot.domain.BotStatus;

/**
 * Contrato para el "sitio donde vive la foto del estado".
 * :app implementa este puerto con BotStatusStore (el que ya tienes).
 */
public interface BotStatusStorePort {

    /** Devuelve la foto actual. */
    BotStatus actual();

    /** Aplica un cambio y publica la nueva foto. */
    void mutar(Mutador mutador);

    interface Mutador {
        void aplicar(BotStatus.Builder builder);
    }
}