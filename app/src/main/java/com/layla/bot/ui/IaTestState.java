package com.layla.bot.ui;

/** Estado inmutable de la prueba de conexión con la IA. */
public final class IaTestState {

    public final boolean ejecutando;
    public final String texto;

    private IaTestState(boolean ejecutando, String texto) {
        this.ejecutando = ejecutando;
        this.texto = texto != null ? texto : "";
    }

    public static IaTestState inactivo() {
        return new IaTestState(false, "");
    }

    public static IaTestState ejecutando(String mensaje) {
        return new IaTestState(true, mensaje);
    }

    public static IaTestState resultado(String texto) {
        return new IaTestState(false, texto);
    }
}
