package com.layla.bot.domain;

/** Constantes de tiempo del dominio. Independiente de Config (que vive en :app). */
public final class TiemposBot {
    private TiemposBot() {}

    /** Cooldown entre navegaciones a manitos. */
    public static final long COOLDOWN_NAV_MANITOS_MS = 8000L;

    /** Cooldown entre rondas completas de manitos. */
    public static final long COOLDOWN_RONDA_MANITOS_MS = 45000L;

    /** Confirmación antes de considerar agotada la bandeja de mensajes. */
    public static final long ESPERA_ANTES_DE_MANITOS_MS = 10000L;

    /** Espera tras una ronda antes de volver a mensajes. */
    public static final long ESPERA_DESPUES_DE_RONDA_MS = 5000L;
}