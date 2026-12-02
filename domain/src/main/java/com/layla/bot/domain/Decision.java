package com.layla.bot.domain;

/**
 * Lo que el bot ha decidido hacer. Solo datos, sin lógica de Android.
 */
public final class Decision {

    public enum Tipo {
        NADA,
        ESPERAR,
        SALTAR,
        ABRIR,
        RESPONDER,
        IR_A_MANITOS,        // ← NUEVO
        VOLVER_A_MENSAJES    // ← NUEVO
    }

    public final Tipo tipo;
    public final String estado;
    public final String aviso;
    public final String textoEntrante;

    private Decision(Tipo tipo, String estado, String aviso, String textoEntrante) {
        this.tipo = tipo;
        this.estado = estado;
        this.aviso = aviso;
        this.textoEntrante = textoEntrante;
    }

    static Decision nada(String estado, String aviso) {
        return new Decision(Tipo.NADA, estado, aviso, null);
    }

    static Decision esperar(String estado, String aviso) {
        return new Decision(Tipo.ESPERAR, estado, aviso, null);
    }

    static Decision saltar(String estado, String aviso) {
        return new Decision(Tipo.SALTAR, estado, aviso, null);
    }

    static Decision abrir(String estado, String aviso) {
        return new Decision(Tipo.ABRIR, estado, aviso, null);
    }

    static Decision responder(String estado, String aviso, String textoEntrante) {
        return new Decision(Tipo.RESPONDER, estado, aviso, textoEntrante);
    }

    static Decision irAManitos(String estado, String aviso) {
        return new Decision(Tipo.IR_A_MANITOS, estado, aviso, null);
    }

    static Decision volverAMensajes(String estado, String aviso) {
        return new Decision(Tipo.VOLVER_A_MENSAJES, estado, aviso, null);
    }
}