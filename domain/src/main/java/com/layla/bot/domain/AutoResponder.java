package com.layla.bot.domain;

import com.layla.bot.domain.model.Mensaje;
import java.util.ArrayList;
import java.util.List;

public class AutoResponder {
    public static final long ESPERA_RESPUESTA_MS = 15000;
    public static final long COOLDOWN_RONDA_MS = 45000;
    public static final long MAX_RONDA_MS = 60000;
    public static final long ESPERA_TRAS_FALLAR_NAV_MS = 12000;
    public static final long ESPERA_SIN_ACCION_MS = 10000; 
    public static final long REINTENTO_NAV_MS = 8000;
    public static final long ESPERA_SONDEO_MS = 5000;    // en un chat de sondeo (vacío) se sale pronto
    public static final long REPETIR_SONDEO_MS = 30000;  // cada cuánto se vuelve a sondear mientras dura el cooldown

    private final ChatParser chatParser;
    private volatile boolean esperandoRespuesta = false;
    private volatile long inicioEspera = 0;

    private volatile String ultimoMensajeRespondido = null;
    private volatile String chatActual = null;
    private volatile long ultimaRespuestaMs = 0;

    private volatile boolean rondaIniciada = false;
    private volatile boolean rondaTerminada = false;
    private volatile long inicioRondaMs = 0;
    private volatile long finRondaMs = 0;
    private volatile long ultimaNavMs = 0;
    private volatile long sinAccionDesde = 0;
    private volatile long ultimaOrdenManitosMs = 0;
    private volatile boolean sondeoHecho = false;
    private volatile boolean sondeoPendiente = false;
    private volatile boolean chatEsSondeo = false;
    private volatile long ultimoSondeoMs = 0;
    private volatile int intentosResp = 0;
    private volatile String diagnosticoChat = "";
    private volatile int tamanoAlResponder = 0;   // nº de mensajes que había al responder

    /** Resumen de lo que entendió del chat en la última lectura (para el panel de estado). */
    public String getDiagnosticoChat() { return diagnosticoChat; }

    private static String recortar(String t) {
        String x = t.replace('\n', ' ').trim();
        return x.length() > 40 ? x.substring(0, 40) + "…" : x;
    }

    public AutoResponder(ChatParser chatParser) {
        this.chatParser = chatParser;
    }

    protected long reloj() { return System.currentTimeMillis(); }

    public Decision decidirChat(String conversacion, String nombreUsuario, long ahoraMs) {
        if (nombreUsuario != null && !nombreUsuario.equals(chatActual)) {
            chatActual = nombreUsuario;
            esperandoRespuesta = false;
            ultimoMensajeRespondido = null;
            sinAccionDesde = 0;
            rondaIniciada = false;
            rondaTerminada = false;
            ultimaOrdenManitosMs = 0;
            intentosResp = 0;
            chatEsSondeo = sondeoPendiente;
            sondeoPendiente = false;
        }

        // Se descartan textos que no son mensajes (p. ej. "+90 (Pagado)" bajo un mensaje de pago)
        List<Mensaje> mensajes = new ArrayList<>();
        for (Mensaje m : chatParser.parsear(conversacion)) {
            if (m != null && m.getTexto() != null && !esRuido(m.getTexto())) mensajes.add(m);
        }
        Mensaje ultimo = mensajes.isEmpty() ? null : mensajes.get(mensajes.size() - 1);
        diagnosticoChat = "msgs=" + mensajes.size() + (ultimo == null ? ""
                : " último(" + (ultimo.esEntrante() ? "entrante" : "mío") + ")=" + recortar(ultimo.getTexto()));

        // "Ya respondido" solo si es el mismo texto Y no han llegado mensajes nuevos desde entonces
        // (otro usuario, o el mismo, puede escribir otra vez "hola").
        if (ultimo != null && ultimo.getTexto().equals(ultimoMensajeRespondido)
                && mensajes.size() <= tamanoAlResponder) {
            // Respondí pero el último mensaje sigue siendo suyo y no consta envío: reintento (máx. 2)
            if (ultimo.esEntrante() && !esperandoRespuesta && intentosResp < 2
                    && ahoraMs - ultimaRespuestaMs > 8000) {
                intentosResp++;
                ultimaRespuestaMs = ahoraMs;
                return Decision.responder("Reintentando responder a: " + ultimo.getTexto(), "", ultimo.getTexto());
            }
            if (ahoraMs - ultimaRespuestaMs > ESPERA_SIN_ACCION_MS) {
                return Decision.salirDelChat("Ya respondí. Esperando 10s. Saliendo...");
            }
            return Decision.esperar("Esperando que el usuario lea...", "");
        }

        if (esperandoRespuesta) {
            if (ultimo != null && ultimo.esEntrante()) {
                esperandoRespuesta = false;
            } else {
                if (ahoraMs - inicioEspera > ESPERA_RESPUESTA_MS) {
                    return Decision.salirDelChat("Sin respuesta en 15s. Saliendo del chat...");
                }
                return Decision.esperar("Esperando respuesta...", "");
            }
        }

        if (ultimo == null || !ultimo.esEntrante()) {
            if (sinAccionDesde == 0) sinAccionDesde = ahoraMs;
            long limite = chatEsSondeo ? ESPERA_SONDEO_MS : ESPERA_SIN_ACCION_MS;
            if (ahoraMs - sinAccionDesde > limite) {
                return Decision.salirDelChat("No hay nada que responder. Saliendo...");
            }
            return Decision.nada("Esperando mensaje del usuario...", "");
        }

        sinAccionDesde = 0;
        if (!ultimo.getTexto().equals(ultimoMensajeRespondido)) intentosResp = 0;
        ultimoMensajeRespondido = ultimo.getTexto();
        tamanoAlResponder = mensajes.size();
        ultimaRespuestaMs = ahoraMs;
        return Decision.responder("Respondiendo a: " + ultimo.getTexto(), "", ultimo.getTexto());
    }

    public Decision decidirPantalla(PantallaTipo tipo, boolean haySiguienteChat) {
        long ahora = reloj();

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
            sondeoHecho = false;
            return Decision.volverAMensajes("Ronda terminada, volviendo a mensajes...", "");
        }

        if (tipo == PantallaTipo.BANDEJA_MENSAJES) {
            rondaIniciada = false;
            rondaTerminada = false;

            if (haySiguienteChat) {
                if (ahora - ultimaNavMs < REINTENTO_NAV_MS) return Decision.esperar("Esperando que abra el chat...", "");
                ultimaNavMs = ahora;
                return Decision.saltar("Hay chats pendientes: abriendo el siguiente...", "");
            }

            if (ultimaOrdenManitosMs > 0 && ahora - ultimaOrdenManitosMs < ESPERA_TRAS_FALLAR_NAV_MS) {
                return Decision.esperar("Esperando que Layla cargue la pantalla de manitos...", "");
            }

            boolean manitosListo = finRondaMs == 0 || ahora - finRondaMs >= COOLDOWN_RONDA_MS;
            // Sin botón "siguiente chat": se entra a un chat real; dentro de cualquier chat aparece
            // el botón y salta a uno con respuesta pendiente.
            if (!sondeoHecho || (!manitosListo && ahora - ultimoSondeoMs >= REPETIR_SONDEO_MS)) {
                if (ahora - ultimaNavMs < REINTENTO_NAV_MS) return Decision.esperar("Esperando antes de abrir un chat...", "");
                ultimaNavMs = ahora;
                ultimoSondeoMs = ahora;
                sondeoHecho = true;
                sondeoPendiente = true;
                return Decision.abrir("Sin pendientes visibles: entrando a un chat para ver si hay respuestas...", "");
            }

            if (!manitosListo) {
                return Decision.nada("Esperando entre rondas de manitos...", "");
            }

            ultimaOrdenManitosMs = ahora;
            return Decision.irAManitos("Bandeja vacía. Yendo a manitos...", "");
        }

        return Decision.nada("Esperando...", "");
    }

    private static boolean esRuido(String texto) {
        String t = texto.trim();
        return t.isEmpty()
                || t.matches("(?i)^[+\\-]?\\d+\\s*\\(?\\s*(pagado|paid)\\s*\\)?$")
                || t.matches("(?i)^\\(?\\s*(pagado|paid)\\s*\\)?$")
                || t.matches("^[+\\-]\\d+$");
    }

    /** Al salir de un chat: lo siguiente que se lea es un chat nuevo, aunque el nombre no cambie. */
    public void nuevoChat() { olvidarChat(); }

    private void olvidarChat() {
        esperandoRespuesta = false;
        chatActual = null;
        ultimoMensajeRespondido = null;
        tamanoAlResponder = 0;
        sinAccionDesde = 0;
        chatEsSondeo = false;
    }

    public void registrarRondaTerminada() { rondaTerminada = true; }
    public void registrarEnvioTerminado(long ahoraMs) { esperandoRespuesta = true; inicioEspera = ahoraMs; }

    public Decision decidir(String conversacion, String nombreUsuario, long ahoraMs) {
        return decidirChat(conversacion, nombreUsuario, ahoraMs);
    }

    public Decision decidirPorPantalla(PantallaTipo tipo, boolean haySiguienteChat, long ahoraMs) {
        return decidirPantalla(tipo, haySiguienteChat);
    }

    public void setRondaManitosEnCurso(boolean enCurso) {
        if (enCurso) { rondaIniciada = true; rondaTerminada = false; inicioRondaMs = reloj(); }
    }

    public void registrarRondaManitosTerminada() { registrarRondaTerminada(); }

    public void reset() {
        esperandoRespuesta = false; inicioEspera = 0; ultimoMensajeRespondido = null; chatActual = null;
        rondaIniciada = false; rondaTerminada = false; inicioRondaMs = 0; finRondaMs = 0;
        ultimaNavMs = 0; sinAccionDesde = 0; ultimaOrdenManitosMs = 0;
        sondeoHecho = false; sondeoPendiente = false; chatEsSondeo = false; ultimoSondeoMs = 0; intentosResp = 0;
    }

    public boolean isEsperandoRespuesta() { return esperandoRespuesta; }
}