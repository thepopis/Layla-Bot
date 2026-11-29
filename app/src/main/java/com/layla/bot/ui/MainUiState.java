package com.layla.bot.ui;

import com.layla.bot.domain.model.Mensaje;

import java.util.Collections;
import java.util.List;

/**
 * "Foto lista para la pantalla": los datos que MainActivity necesita,
 * ya procesados, sin strings que parsear.
 */
public final class MainUiState {

    public final boolean serviceActive;
    public final String estado;
    public final String diagnostico;
    public final String ultimoEntrante;
    public final List<Mensaje> mensajes;
    public final String errorBurbuja;
    public final String ultimaAccion;

    public MainUiState(boolean serviceActive,
                       String estado,
                       String diagnostico,
                       String ultimoEntrante,
                       List<Mensaje> mensajes,
                       String errorBurbuja,
                       String ultimaAccion) {
        this.serviceActive  = serviceActive;
        this.estado         = estado != null ? estado : "";
        this.diagnostico    = diagnostico != null ? diagnostico : "";
        this.ultimoEntrante = ultimoEntrante != null ? ultimoEntrante : "";
        this.mensajes       = mensajes != null ? mensajes : Collections.emptyList();
        this.errorBurbuja   = errorBurbuja != null ? errorBurbuja : "";
        this.ultimaAccion   = ultimaAccion != null ? ultimaAccion : "";
    }
}