package com.layla.bot.domain;

import com.layla.bot.domain.model.Mensaje;

import java.util.List;

/**
 * Máquina de estados pura: recibe la conversación y la hora, y devuelve una Decision.
 * No usa Android, ni red, ni escribe en el chat.
 */
public class AutoResponder {

    public static final long INTERVALO_APERTURA_MS = 60000;
    /** Tiempo que se espera a que EL responda antes de buscar otro chat. */
    public static final long ESPERA_RESPUESTA_MS = 15000;
    /** Cada cuánto se reintenta pulsar "siguiente chat" cuando EL no responde. */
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

    public AutoResponder(ChatParser chatParser) {
        this.chatParser = chatParser;
    }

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
            aviso = "Nuevo chat detectado: " + chatId;
        }

        List<Mensaje> mensajes = chatParser.parsear(conversacion);
        Mensaje ultimo = mensajes.isEmpty() ? null : mensajes.get(mensajes.size() - 1);

        // ---- 1. Estamos esperando respuesta ----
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
                // Pasaron 15s: se sigue esperando, pero se busca otro chat con mensajes nuevos
                if (ahoraMs - ultimoSaltoMs >= REINTENTO_SALTO_MS) {
                    ultimoSaltoMs = ahoraMs;
                    return Decision.saltar(
                            "Sin respuesta en 15s. Buscando otro chat con mensajes nuevos...",
                            aviso);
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

        // ---- 3. Último mensaje es de ELLOS → responder ----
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

    /** Hay que llamarlo cuando el mensaje (respuesta o apertura) ya se intentó enviar. */
    public void registrarEnvioTerminado(long ahoraMs) {
        esperandoRespuesta = true;
        inicioEspera = ahoraMs;
        ultimoSaltoMs = 0;
        // Si ya escribimos algo en este chat, no se manda otra apertura
        aperturaEnviadaParaChatActual = true;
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
    }
}