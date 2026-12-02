package com.layla.bot.accessibility.flujo;

/** Acción atómica que el servicio debe ejecutar tras decidir. */
public enum AccionBot {
    NINGUNA,
    PROCESAR_CHAT,
    PULSAR_SIGUIENTE,
    IR_A_MANITOS,
    LANZAR_RONDA_MANITOS,
    VOLVER_A_MENSAJES,
    VOLCAR_ARBOL,
    ESPERAR
}