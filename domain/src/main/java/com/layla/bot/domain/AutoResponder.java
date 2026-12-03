package com.layla.bot.domain;

import com.layla.bot.domain.model.Mensaje;
import java.util.List;

public class AutoResponder {
    public static final long ESPERA_RESPUESTA_MS = 15000;

    /** Si el toque de navegación no cambió la pantalla, se reintenta pasado este tiempo. */
    public static final long REINTENTO_NAV_MS = 8000;
    /** Mínimo entre el final de una ronda de manitos y la siguiente. */
    public static final long COOLDOWN_RONDA_MS = 45000;
    /** Si la ronda no avisa que terminó, se da por terminada pasado este tiempo. */
    public static final long MAX_RONDA_MS = 60000;
    /** Dentro de un chat sin nada que responder: tiempo máximo antes de salir. */
    public static final long ESPERA_SIN_ACCION_MS = 20000;

    private final ChatParser chatParser;
    private volatile boolean esperandoRespuesta = false;
    private volatile long inicioEspera = 0;
    private volatile String ultimoMensajeRespondido = null;
    private volatile String chatActual = null;

    // Estados de navegación
    private volatile boolean rondaIniciada = false;   // en esta visita a manitos ya se ordenó la ronda
    private volatile boolean rondaTerminada = false;  // el ejecutor avisó que acabó
    private volatile long inicioRondaMs = 0;
    private volatile long finRondaMs = 0;
    private volatile long ultimaNavMs = 0;            // último toque de navegación ordenado
    private volatile long sinAccionDesde = 0;         // desde cuándo no hay nada que hacer en este chat

    public AutoResponder(ChatParser chatParser) {
        this.chatParser = chatParser;
    }

    /** Reloj inyectable (los tests lo sobrescriben). */
    protected long reloj() { return System.currentTimeMillis(); }

    // Cerebro para CHAT
    public Decision decidirChat(String conversacion, String nombreUsuario, long ahoraMs) {
        if (nombreUsuario != null && !nombreUsuario.equals(chatActual)) {
            chatActual = nombreUsuario;
            esperandoRespuesta = false;
            ultimoMensajeRespondido = null;
            sinAccionDesde = 0;
            rondaIniciada = false; // Al entrar a chat, la próxima visita a manitos empieza limpia
            rondaTerminada = false;
        }

        List<Mensaje> mensajes = chatParser.parsear(conversacion);
        Mensaje ultimo = mensajes.isEmpty() ? null : mensajes.get(mensajes.size() - 1);

        if (esperandoRespuesta) {
            if (ultimo != null && ultimo.esEntrante() && !ultimo.getTexto().equals(ultimoMensajeRespondido)) {
                esperandoRespuesta = false;
            } else {
                if (ahoraMs - inicioEspera > ESPERA_RESPUESTA_MS) {
                    return Decision.saltar("Sin respuesta en 15s. Saliendo del chat...", "");
                }
                return Decision.esperar("Esperando respuesta...", "");
            }
        }

        if (ultimo == null || !ultimo.esEntrante()) {
            // Nada que responder: no quedarse aquí para siempre
            if (sinAccionDesde == 0) sinAccionDesde = ahoraMs;
            if (ahoraMs - sinAccionDesde > ESPERA_SIN_ACCION_MS) {
                return Decision.saltar("Nada que responder desde hace 20s. Saliendo del chat...", "");
            }
            return Decision.nada("No hay mensajes nuevos de él.", "");
        }

        sinAccionDesde = 0;
        ultimoMensajeRespondido = ultimo.getTexto();
        return Decision.responder("Respondiendo a: " + ultimo.getTexto(), "", ultimo.getTexto());
    }

    // Cerebro para BANDEJAS
    public Decision decidirPantalla(PantallaTipo tipo, boolean haySiguienteChat) {
        long ahora = reloj();

        // Estamos en una bandeja: lo que se sabía del chat anterior ya no vale
        if (tipo == PantallaTipo.BANDEJA_MANITOS || tipo == PantallaTipo.BANDEJA_MENSAJES) {
            olvidarChat();
        }

        if (tipo == PantallaTipo.BANDEJA_MANITOS) {
            if (!rondaIniciada) {
                rondaIniciada = true;
                rondaTerminada = false;
                inicioRondaMs = ahora;
                return Decision.lanzarRondaManitos("Lanzando ronda de manitos...", "");
            }
            boolean terminada = rondaTerminada || ahora - inicioRondaMs > MAX_RONDA_MS;
            if (!terminada) return Decision.esperar("Ronda de manitos en curso...", "");
            if (ahora - ultimaNavMs < REINTENTO_NAV_MS) return Decision.esperar("Esperando que cargue la bandeja...", "");
            ultimaNavMs = ahora;
            finRondaMs = ahora;
            return Decision.volverAMensajes("Ronda terminada, volviendo a mensajes...", "");
        }

        if (tipo == PantallaTipo.BANDEJA_MENSAJES) {
            // Estamos (o volvimos) en mensajes: la visita a manitos, si hubo, ya terminó
            rondaIniciada = false;
            rondaTerminada = false;

            if (haySiguienteChat) {
                if (ahora - ultimaNavMs < REINTENTO_NAV_MS) return Decision.esperar("Esperando que abra el chat...", "");
                ultimaNavMs = ahora;
                return Decision.saltar("Hay chats pendientes: abriendo el siguiente...", "");
            }
            if (ahora - finRondaMs < COOLDOWN_RONDA_MS) return Decision.nada("Esperando entre rondas de manitos...", "");
            // Reintenta cada REINTENTO_NAV_MS mientras la pantalla no cambie
            if (ahora - ultimaNavMs < REINTENTO_NAV_MS) return Decision.esperar("Esperando que cargue manitos...", "");
            ultimaNavMs = ahora;
            return Decision.irAManitos("Bandeja vacía. Yendo a manitos...", "");
        }

        return Decision.nada("Esperando...", "");
    }

    private void olvidarChat() {
        esperandoRespuesta = false;
        chatActual = null;
        ultimoMensajeRespondido = null;
        sinAccionDesde = 0;
    }

    /** Lo llama quien ejecuta la ronda cuando acaba. */
    public void registrarRondaTerminada() {
        rondaTerminada = true;
    }

    // ---- Compatibilidad con BotEngine (API anterior) ----

    public Decision decidir(String conversacion, String nombreUsuario, long ahoraMs) {
        return decidirChat(conversacion, nombreUsuario, ahoraMs);
    }

    public Decision decidirPorPantalla(PantallaTipo tipo, boolean haySiguienteChat, long ahoraMs) {
        return decidirPantalla(tipo, haySiguienteChat);
    }

    public void setRondaManitosEnCurso(boolean enCurso) {
        if (enCurso) {
            rondaIniciada = true;
            rondaTerminada = false;
            inicioRondaMs = reloj();
        }
    }

    public void registrarRondaManitosTerminada() {
        registrarRondaTerminada();
    }

    public void registrarEnvioTerminado(long ahoraMs) {
        esperandoRespuesta = true;
        inicioEspera = ahoraMs;
    }

    public void reset() {
        esperandoRespuesta = false;
        inicioEspera = 0;
        ultimoMensajeRespondido = null;
        chatActual = null;
        rondaIniciada = false;
        rondaTerminada = false;
        inicioRondaMs = 0;
        finRondaMs = 0;
        ultimaNavMs = 0;
        sinAccionDesde = 0;
    }

    public boolean isEsperandoRespuesta() { return esperandoRespuesta; }
}