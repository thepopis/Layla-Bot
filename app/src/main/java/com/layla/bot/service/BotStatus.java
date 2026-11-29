package com.layla.bot.service;

/**
 * "Foto" del estado del bot en un momento dado.
 *
 * Es INMUTABLE: una vez creada, no se puede modificar. Cuando algo cambia,
 * se crea una foto nueva y se reemplaza la anterior en el BotStatusStore.
 *
 * No contiene el volcado completo de la pantalla (se eliminó de la app
 * porque ya no se usa). Solo contiene lo que la pantalla principal muestra.
 */
public final class BotStatus {

    /** ¿El servicio de accesibilidad está conectado? */
    public final boolean serviceActive;

    /** Texto descriptivo del estado: "Servicio conectado. Abre un chat en Layla." etc. */
    public final String estado;

    /** Línea de diagnóstico: "eventos: 12 · lecturas: 5 · lista encontrada · 12:34:56" */
    public final String diagnostico;

    /** Último mensaje entrante leído, o "(ninguno)". */
    public final String ultimoEntrante;

    /** Conversación visible en formato "YO: ...\nEL: ..." (o ""). */
    public final String conversacion;

    /** Error de la burbuja flotante, o "" si no hay. */
    public final String errorBurbuja;

    /** Última acción que hizo el bot: "Respondió Cloudflare: ..." etc. */
    public final String ultimaAccion;

    /** Constructor privado: usa el Builder. */
    private BotStatus(Builder b) {
        this.serviceActive  = b.serviceActive;
        this.estado         = b.estado;
        this.diagnostico    = b.diagnostico;
        this.ultimoEntrante = b.ultimoEntrante;
        this.conversacion   = b.conversacion;
        this.errorBurbuja   = b.errorBurbuja;
        this.ultimaAccion   = b.ultimaAccion;
    }

    /** Foto inicial: servicio apagado, todo vacío. */
    public static BotStatus vacio() {
        return new Builder().build();
    }

    /**
     * Crea una copia de esta foto con algunos campos cambiados.
     * Los campos que no se tocan mantienen su valor actual.
     */
    public Builder toBuilder() {
        return new Builder()
                .serviceActive(serviceActive)
                .estado(estado)
                .diagnostico(diagnostico)
                .ultimoEntrante(ultimoEntrante)
                .conversacion(conversacion)
                .errorBurbuja(errorBurbuja)
                .ultimaAccion(ultimaAccion);
    }

    /** Builder para crear o modificar una foto paso a paso. */
    public static final class Builder {
        private boolean serviceActive = false;
        private String estado         = "";
        private String diagnostico    = "";
        private String ultimoEntrante = "";
        private String conversacion   = "";
        private String errorBurbuja   = "";
        private String ultimaAccion   = "";

        public Builder serviceActive(boolean v) { this.serviceActive = v; return this; }
        public Builder estado(String v)         { this.estado = v != null ? v : ""; return this; }
        public Builder diagnostico(String v)    { this.diagnostico = v != null ? v : ""; return this; }
        public Builder ultimoEntrante(String v) { this.ultimoEntrante = v != null ? v : ""; return this; }
        public Builder conversacion(String v)   { this.conversacion = v != null ? v : ""; return this; }
        public Builder errorBurbuja(String v)   { this.errorBurbuja = v != null ? v : ""; return this; }
        public Builder ultimaAccion(String v)   { this.ultimaAccion = v != null ? v : ""; return this; }

        public BotStatus build() {
            return new BotStatus(this);
        }
    }
}