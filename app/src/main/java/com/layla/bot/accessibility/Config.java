package com.layla.bot.accessibility;

public final class Config {
    private Config() {}

    // --- Paquete y básicos ---
    public static final String LAYLA_PKG = "com.layla.chat";
    public static final long DEBOUNCE_MS = 800;
    public static final long DELAY_CLICK_A_PASTE_MS = 400;
    public static final long DELAY_PASTE_A_ENVIAR_MS = 800;
    public static final long DELAY_PRUEBA_MS = 6000;
    public static final long TIMEOUT_LECTURA_MS = 5000;
    public static final int LIMITE_VOLCADO_CHARS = 20000;

    // --- Tiempos del flujo (LO QUE ACABAMOS DE MOVER) ---
    public static final long ESPERA_RESPUESTA_MS = 15000;
    public static final long COOLDOWN_RONDA_MS = 45000;
    public static final long MAX_RONDA_MS = 60000;
    public static final long ESPERA_SIN_ACCION_MS = 10000;
    public static final long REINTENTO_NAV_MS = 8000;
    public static final long ESPERA_TRAS_FALLAR_NAV_MS = 12000;

    // --- Manitos ---
    public static final int MANITOS_POR_RONDA = 4;
    public static final long ESPERA_ENTRE_MANITOS_MS = 3000;
    public static final long ESPERA_ANTES_DE_MANITOS_MS = 10000;
    public static final long ESPERA_DESPUES_DE_RONDA_MS = 5000;

    // --- Navegación inferior ---
    public static final int INDICE_TAB_DESCUBRIR = 0;
    public static final int INDICE_TAB_MENSAJES = 3;
    public static final String ID_BOTTOM_NAV_CONTAINER = "bottom_navigation_bar_item_container";
    public static final long COOLDOWN_NAV_MANITOS_MS = 8000L;
    public static final long COOLDOWN_RONDA_MANITOS_MS = 45000L;

    // --- Ids de pantalla ---
    public static final String ID_RECYCLE_HOME = "recycleHome";
    public static final String ID_IV_SAYHI = "iv_sayhi";
    public static final String ID_CL_MSG_CONTENT = "cl_msg_content";
    public static final String ID_LL_NEXT_UNREAD = "ll_next_unread";

    // --- Modo espía ---
    public static final String K_MODO_ESPIA = "modo_espia";
    public static final String ARCHIVO_DUMP = "layla_dump.txt";
    public static final int MAX_BYTES_DUMP = 256 * 1024;

    // --- Textos de estado (Para que no queden hardcodeados en el cerebro) ---
    public static final String TXT_ESPERANDO_RESPUESTA = "Esperando respuesta...";
    public static final String TXT_SIN_RESPUESTA = "Sin respuesta. Saliendo del chat...";
    public static final String TXT_BANDEJA_VACIA = "Bandeja vacía. Yendo a manitos...";
    public static final String TXT_RONDA_EN_CURSO = "Ronda de manitos en curso...";
    public static final String TXT_VOLVIENDO_MENSAJES = "Ronda terminada, volviendo a mensajes...";
}