package com.layla.bot.accessibility;

public final class Config {
    private Config() {}

    public static final String LAYLA_PKG = "com.layla.chat";
    public static final long DEBOUNCE_MS = 800;
    public static final long DELAY_CLICK_A_PASTE_MS = 400;
    public static final long DELAY_PASTE_A_ENVIAR_MS = 800;
    public static final long DELAY_PRUEBA_MS = 6000;
    public static final long TIMEOUT_LECTURA_MS = 5000;
    public static final int LIMITE_VOLCADO_CHARS = 20000;

    /** Tiempo que se espera a que el usuario responda antes de saltar al siguiente chat. */
    public static final long DELAY_ESPERA_RESPUESTA_MS = 15000;

    /** Tiempo máximo que el bot puede estar "respondiendo" antes de liberarse. */
    public static final long MAX_RESPONDIENDO_MS = 90000;

    // ---- Manitos (saludos a usuarios nuevos) ----

    /** Cuántas manitos se tocan por ronda (3 a 5). */
    public static final int MANITOS_POR_RONDA = 4;

    /** Tiempo entre manito y manito. */
    public static final long ESPERA_ENTRE_MANITOS_MS = 3000;

    /** Tiempo que se espera con ll_next_unread ausente antes de lanzar la ronda. */
    public static final long ESPERA_ANTES_DE_MANITOS_MS = 10000;

    /** Tiempo que se espera tras una ronda antes de volver a verificar el chat. */
    public static final long ESPERA_DESPUES_DE_RONDA_MS = 5000;

    // ---- Modo espía (volcado de árbol para descubrir ids) ----

    /** Si true, el servicio solo vuelca el árbol de accesibilidad, nunca actúa. */
    public static final String K_MODO_ESPIA = "modo_espia";

    /** Nombre del archivo interno donde se guardan los volcados. */
    public static final String ARCHIVO_DUMP = "layla_dump.txt";

    /** Tamaño máximo del archivo de volcado antes de rotar. */
    public static final int MAX_BYTES_DUMP = 256 * 1024;

    // ---- Ids de navegación (se llenan tras el volcado) ----

    /** Id del tab/botón que abre la bandeja de manitos. PENDIENTE de confirmar. */
    public static final String ID_BANDEJA_MANITOS = "PENDIENTE";

    /** Id del tab/botón que abre la bandeja de mensajes. PENDIENTE de confirmar. */
    public static final String ID_BANDEJA_MENSAJES = "PENDIENTE";
}