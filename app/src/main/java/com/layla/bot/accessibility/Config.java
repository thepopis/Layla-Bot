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

    // ---- Navegación inferior (confirmado por volcado) ----

    /** Tab inferior de descubrir/manitos (casita). */
    public static final int INDICE_TAB_DESCUBRIR = 0;

    /** Tab inferior de mensajes (bocadillo de chat, confirmado por badge "5"). */
    public static final int INDICE_TAB_MENSAJES = 3;

    /** Contenedor de la barra de navegación inferior. */
    public static final String ID_BOTTOM_NAV_CONTAINER = "bottom_navigation_bar_item_container";

    /** Cooldown entre navegaciones a manitos (evita spam de taps si tarda en cargar). */
    public static final long COOLDOWN_NAV_MANITOS_MS = 8000L;

    /** Cooldown entre rondas completas de manitos (da tiempo a que respondan). */
    public static final long COOLDOWN_RONDA_MANITOS_MS = 45000L;

    // ---- Ids confirmados por volcado ----

    /** Contenedor de la lista de usuarios con manito. */
    public static final String ID_RECYCLE_HOME = "recycleHome";

    /** Botón de la manito (saludo) en cada fila. */
    public static final String ID_IV_SAYHI = "iv_sayhi";

    /** Fila de chat en la lista de mensajes. */
    public static final String ID_CL_MSG_CONTENT = "cl_msg_content";

    /** Botón "siguiente chat no leído". */
    public static final String ID_LL_NEXT_UNREAD = "ll_next_unread";

    // ---- Modo espía (volcado de árbol para descubrir ids) ----

    /** Si true, el servicio solo vuelca el árbol de accesibilidad, nunca actúa. */
    public static final String K_MODO_ESPIA = "modo_espia";

    /** Nombre del archivo interno donde se guardan los volcados. */
    public static final String ARCHIVO_DUMP = "layla_dump.txt";

    /** Tamaño máximo del archivo de volcado antes de rotar. */
    public static final int MAX_BYTES_DUMP = 256 * 1024;
}