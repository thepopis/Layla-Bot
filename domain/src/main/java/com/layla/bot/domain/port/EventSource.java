package com.layla.bot.domain.port;

/**
 * Contrato para recibir eventos del sistema (accesibilidad, etc.).
 * :app implementa este puerto con LaylaAccessibilityService.
 */
public interface EventSource {

    /** Se llama cuando hay un evento relevante (la pantalla de Layla cambió). */
    void onEvento();

    /** Registra un listener que se llamará en cada evento. */
    void setListener(Listener listener);

    interface Listener {
        void onEvento();
    }
}