package com.layla.bot.accessibility.nav;

/** Snapshot de lo que hay en pantalla. Inmutable. */
public final class PantallaActual {
    public final boolean esLayla;
    public final boolean hayChatAbierto;
    public final String conversacion;
    public final String nombre;
    public final boolean haySiguienteChat;
    public final boolean enBandejaManitos;
    public final boolean enBandejaMensajes;

    public PantallaActual(boolean esLayla,
                          boolean hayChatAbierto, String conversacion, String nombre,
                          boolean haySiguienteChat,
                          boolean enBandejaManitos, boolean enBandejaMensajes) {
        this.esLayla = esLayla;
        this.hayChatAbierto = hayChatAbierto;
        this.conversacion = conversacion;
        this.nombre = nombre;
        this.haySiguienteChat = haySiguienteChat;
        this.enBandejaManitos = enBandejaManitos;
        this.enBandejaMensajes = enBandejaMensajes;
    }
}