package com.layla.bot.domain;

/**
 * Lo que el bot ha decidido hacer. Solo datos, sin lógica de Android.
 */
public final class Decision {

    public enum Tipo { NADA, ESPERAR, SALTAR, ABRIR, RESPONDER }

    public final Tipo tipo;
    /** Texto de estado para mostrar en la UI. */
    public final String estado;
    /** Aviso previo opcional (por ejemplo "Nuevo chat detectado"). Puede ser null. */
    public final String aviso;
    /** Solo en RESPONDER: el mensaje de EL al que hay que contestar. */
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
}