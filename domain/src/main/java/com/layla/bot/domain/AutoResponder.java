package com.layla.bot.domain;

import com.layla.bot.accessibility.Config;
import com.layla.bot.accessibility.PantallaLector.PantallaTipo;
import com.layla.bot.domain.model.Mensaje;

import java.util.List;

/**
 * Máquina de estados pura: recibe la conversación (o el tipo de pantalla)
 * y la hora, y devuelve una Decision. No usa Android, ni red, ni escribe.
 */
public class AutoResponder {

    public static final long INTERVALO_APERTURA_MS = 60000;
    public static final long ESPERA_RESPUESTA_MS = 15000;
    public static final long REINTENTO_SALTO_MS = 5000;

    private final ChatParser chatParser;

    private volatile boolean esperandoRespuesta = false;
    private volatile long inicioEspera = 0;
    private volatile long ultimoSaltoMs = 0;
    private volatile String ultimaClave = null;
    private volatile String ultimoMensajeRespondido = null;

    private volatile String chatActual = null;
    private volatile long ultimaAperturaMs = 0;
    private volatile boolean aperturaEnviadaParaChatActual = false;

    // ---- Estado del bucle de manitos ----
    private volatile long primerTickAgotadoMs = 0;
    private volatile long ultimaNavegacionManitosMs = 0;
    private volatile long ultimaRondaManitosMs = 0;
    private volatile long ultimoRetornoMensajesMs = 0;
    private volatile boolean enManitos = false;
    private volatile boolean rondaManitosEnCurso = false;

    public AutoResponder(ChatParser chatParser) {
        this.chatParser = chatParser;
    }

    // ================================================================
    // Decisión con chat abierto (la que ya tenías)
    // ================================================================
    public Decision decidir(String conversacion, String nombreUsuario, long ahoraMs) {
        if (conversacion == null) conversacion = "";
        String aviso = null;

        String chatId = nombreUsuario != null ? nombreUsuario : "";
        if (!chatId.equals(chatActual)) {
            chatActual = chatId;
            aperturaEnviadaParaChatActual = false;
            ultimaAperturaMs = 0;
            ultimaClave = null;
            ultimoMensajeRespondido = null;
            esperandoRespuesta = false;
            ultimoSaltoMs = 0;
            // Al entrar a un chat se resetea el estado de manitos
            enManitos = false;
            primerTickAgotadoMs = 0;
            aviso = "Nuevo chat detectado: " + chatId;
        }

        List<Mensaje> mensajes = chatParser.parsear(conversacion);
        Mensaje ultimo = mensajes.isEmpty() ? null : mensajes.get(mensajes.size() - 1);

        // ---- 1. Esperando respuesta ----
        if (esperandoRespuesta) {
            boolean respondio = ultimo != null && ultimo.esEntrante()
                    && !ultimo.getTexto().equals(ultimoMensajeRespondido);

            if (respondio) {
                esperandoRespuesta = false;
                ultimoSaltoMs = 0;
                aviso = "El usuario respondió. Procesando...";
            } else {
                long espera = ahoraMs - inicioEspera;
                if (espera <= ESPERA_RESPUESTA_MS) {
                    long restante = ESPERA_RESPUESTA_MS - espera;
                    return Decision.esperar(
                            "Esperando respuesta... " + (restante / 1000) + "s", aviso);
                }
                if (ahoraMs - ultimoSaltoMs >= REINTENTO_SALTO_MS) {
                    ultimoSaltoMs = ahoraMs;
                    return Decision.saltar(
                            "Sin respuesta en 15s. Buscando otro chat...", aviso);
                }
                return Decision.esperar(
                        "Sin respuesta. Esperando a que alguien escriba...", aviso);
            }
        }

        // ---- 2. Sin mensajes o último es mío → apertura proactiva ----
        if (ultimo == null || !ultimo.esEntrante()) {
            if (aperturaEnviadaParaChatActual) {
                return Decision.nada(
                        "Ya escribí en este chat. Esperando al usuario...", aviso);
            }
            if (ahoraMs - ultimaAperturaMs < INTERVALO_APERTURA_MS) {
                return Decision.esperar("Esperando antes de otra apertura...", aviso);
            }
            aperturaEnviadaParaChatActual = true;
            ultimaAperturaMs = ahoraMs;
            return Decision.abrir("Generando mensaje de apertura...", aviso);
        }

        // ---- 3. Último es de ELLOS → responder ----
        String clave = mensajes.size() + "|" + ultimo.getTexto();
        if (clave.equals(ultimaClave)) {
            return Decision.nada("Ya respondí a este mensaje.", aviso);
        }
        ultimaClave = clave;
        ultimoMensajeRespondido = ultimo.getTexto();
        return Decision.responder(
                "Generando respuesta para: " + ultimo.getTexto(),
                aviso,
                ultimo.getTexto());
    }

    // ================================================================
    // Decisión SIN chat abierto (bandeja mensajes / bandeja manitos)
    // ================================================================
    public Decision decidirPorPantalla(PantallaTipo tipo, boolean hayBotonSiguiente, long ahoraMs) {

        // ---- En manitos → gestionar ronda con cooldown ----
        if (tipo == PantallaTipo.BANDEJA_MANITOS) {
            enManitos = true;
            primerTickAgotadoMs = 0;

            if (rondaManitosEnCurso) {
                return Decision.esperar("ronda manitos en curso", null);
            }
            if (ahoraMs - ultimaRondaManitosMs < Config.COOLDOWN_RONDA_MANITOS_MS) {
                // Esperando respuestas. Si ya pasó tiempo suficiente, volver.
                if (ahoraMs - ultimaRondaManitosMs > Config.ESPERA_DESPUES_DE_RONDA_MS
                        && ahoraMs - ultimoRetornoMensajesMs > Config.COOLDOWN_NAV_MANITOS_MS) {
                    ultimoRetornoMensajesMs = ahoraMs;
                    return Decision.volverAMensajes("volviendo a mensajes", null);
                }
                return Decision.esperar("manitos, esperando respuestas", null);
            }
            ultimaRondaManitosMs = ahoraMs;
            return Decision.irAManitos("lanzando ronda manitos", null);
        }

        // ---- En bandeja de mensajes ----
        if (tipo == PantallaTipo.BANDEJA_MENSAJES) {
            // Si hay siguiente chat, no hacemos nada aquí (el chat se procesa en decidir())
            if (hayBotonSiguiente) {
                enManitos = false;
                primerTickAgotadoMs = 0;
                return Decision.nada("mensajes con siguiente disponible", null);
            }

            // Sin siguiente → evaluar agotamiento
            if (!enManitos) {
                if (primerTickAgotadoMs == 0) {
                    primerTickAgotadoMs = ahoraMs;
                    return Decision.esperar("bandeja agotada, confirmando", null);
                }
                if (ahoraMs - primerTickAgotadoMs < Config.ESPERA_ANTES_DE_MANITOS_MS) {
                    return Decision.esperar("confirmando agotada", null);
                }
                if (ahoraMs - ultimaNavegacionManitosMs < Config.COOLDOWN_NAV_MANITOS_MS) {
                    return Decision.esperar("cooldown nav", null);
                }
                ultimaNavegacionManitosMs = ahoraMs;
                return Decision.irAManitos("navegando a manitos", null);
            }

            // Estábamos en manitos y volvimos a mensajes
            enManitos = false;
            primerTickAgotadoMs = 0;
            return Decision.nada("de vuelta en mensajes", null);
        }

        // Desconocida: no tocar nada
        return Decision.nada("pantalla desconocida", null);
    }

    public void registrarEnvioTerminado(long ahoraMs) {
        esperandoRespuesta = true;
        inicioEspera = ahoraMs;
        ultimoSaltoMs = 0;
        aperturaEnviadaParaChatActual = true;
    }

    public void registrarRondaManitosTerminada() {
        rondaManitosEnCurso = false;
        ultimaRondaManitosMs = System.currentTimeMillis();
    }

    public void setRondaManitosEnCurso(boolean v) {
        this.rondaManitosEnCurso = v;
    }

    public boolean isEsperandoRespuesta() {
        return esperandoRespuesta;
    }

    public void reset() {
        esperandoRespuesta = false;
        inicioEspera = 0;
        ultimoSaltoMs = 0;
        ultimaClave = null;
        ultimoMensajeRespondido = null;
        chatActual = null;
        ultimaAperturaMs = 0;
        aperturaEnviadaParaChatActual = false;

        primerTickAgotadoMs = 0;
        ultimaNavegacionManitosMs = 0;
        ultimaRondaManitosMs = 0;
        ultimoRetornoMensajesMs = 0;
        enManitos = false;
        rondaManitosEnCurso = false;
    }
}