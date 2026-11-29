package com.layla.bot.accessibility;

import android.os.Handler;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;

import com.layla.bot.domain.port.EventSource;

/**
 * Recibe los eventos de accesibilidad de Layla y avisa al listener
 * una sola vez cuando la pantalla se "calma" (debounce).
 * Todo ocurre en el hilo principal.
 */
public class AccessibilityEventSource implements EventSource {

    private static final long MAX_ESPERA_MS = 3000;

    private final Handler handler;
    private Listener listener;
    private long primerEventoPendiente = 0;
    private int eventos = 0;

    private final Runnable disparar = () -> {
        primerEventoPendiente = 0;
        if (listener != null) listener.onEvento();
    };

    public AccessibilityEventSource(Handler handler) {
        this.handler = handler;
    }

    @Override
    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /** Filtra eventos que no son de Layla y llama a onEvento() con los demás. */
    public void alRecibirEvento(AccessibilityEvent event) {
        if (event == null || event.getPackageName() == null) return;
        if (!Config.LAYLA_PKG.equals(event.getPackageName().toString())) return;
        onEvento();
    }

    @Override
    public void onEvento() {
        eventos++;
        long ahora = SystemClock.uptimeMillis();
        if (primerEventoPendiente == 0) primerEventoPendiente = ahora;

        long espera = (ahora - primerEventoPendiente >= MAX_ESPERA_MS)
                ? 0
                : Config.DEBOUNCE_MS;
        programar(espera);
    }

    /** Pide otra lectura dentro de un rato normal de debounce. */
    public void reprogramar() {
        programar(Config.DEBOUNCE_MS);
    }

    public int getEventos() {
        return eventos;
    }

    public void detener() {
        handler.removeCallbacks(disparar);
        listener = null;
    }

    private void programar(long espera) {
        handler.removeCallbacks(disparar);
        handler.postDelayed(disparar, espera);
    }
}