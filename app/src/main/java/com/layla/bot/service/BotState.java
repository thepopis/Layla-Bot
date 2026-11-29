package com.layla.bot.service;

import android.content.Context;

import com.layla.bot.domain.BotStatus;

/**
 * Fachada temporal sobre {@link BotStatusStore}.
 *
 * HISTÓRICO: antes esta clase escribía todo el estado a SharedPreferences
 * en cada cambio (incluido el volcado completo de la pantalla), lo que
 * generaba I/O de disco constante y obligaba a la UI a hacer polling.
 *
 * AHORA: esta clase ya NO escribe a disco. Reenvía todo al BotStatusStore
 * (que vive en memoria y notifica a la UI con LiveData).
 *
 * En la Fase 3 (PR 3.6) esta clase se eliminará y todos sus consumidores
 * hablarán directamente con BotStatusStore.
 */
public class BotState {

    private final BotStatusStore store;

    public BotState(Context context) {
        this.store = BotStatusStore.get();
    }

    public void marcarServicioActivo(boolean activo) {
        store.mutar(b -> b
                .serviceActive(activo)
                .estado(activo
                        ? "Servicio conectado. Abre un chat en Layla."
                        : "Servicio desconectado."));
    }

    public void setEstado(String estado) {
        store.mutar(b -> b.estado(estado));
    }

    @Deprecated
    public void setPruebaEstado(String p) {
        // No-op: la "prueba de escritura" ya no forma parte del estado.
    }

    public void setUltimoEntrante(String u) {
        store.mutar(b -> b.ultimoEntrante(u));
    }

    public void setConversacion(String c) {
        store.mutar(b -> b.conversacion(c));
    }

    @Deprecated
    public void setPantalla(String p) {
        // No-op: el volcado completo ya no se almacena.
    }

    public void setDiagnostico(String d) {
        store.mutar(b -> b.diagnostico(d));
    }

    public void setErrorBurbuja(String error) {
        store.mutar(b -> b.errorBurbuja(error != null ? error : ""));
    }

    public String informe() {
        BotStatus s = store.actual();

        String errorBurbuja = s.errorBurbuja.isEmpty()
                ? ""
                : "🚨 ERROR EN BURBUJA:\n" + s.errorBurbuja + "\n\n";

        String aviso = s.serviceActive
                ? ""
                : "⚠️ El servicio de accesibilidad no está activo. Actívalo en Ajustes.\n\n";

        return errorBurbuja + aviso
                + "ESTADO: " + (s.estado.isEmpty() ? "Aún no se ha leído ninguna pantalla." : s.estado)
                + "\nDIAGNÓSTICO: " + s.diagnostico
                + "\nPRUEBA DE ESCRITURA: (sin probar)"
                + "\n\nÚLTIMO MENSAJE ENTRANTE:\n" + (s.ultimoEntrante.isEmpty() ? "(ninguno)" : s.ultimoEntrante)
                + "\n\nCONVERSACIÓN VISIBLE:\n" + s.conversacion
                + "\n--- PANTALLA ---\n";
    }
}