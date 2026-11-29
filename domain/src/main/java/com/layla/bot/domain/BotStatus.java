package com.layla.bot.domain;

public final class BotStatus {

    public final boolean serviceActive;
    public final String estado;
    public final String diagnostico;
    public final String ultimoEntrante;
    public final String conversacion;
    public final String errorBurbuja;
    public final String ultimaAccion;

    private BotStatus(Builder b) {
        this.serviceActive  = b.serviceActive;
        this.estado         = b.estado;
        this.diagnostico    = b.diagnostico;
        this.ultimoEntrante = b.ultimoEntrante;
        this.conversacion   = b.conversacion;
        this.errorBurbuja   = b.errorBurbuja;
        this.ultimaAccion   = b.ultimaAccion;
    }

    public static BotStatus vacio() {
        return new Builder().build();
    }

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