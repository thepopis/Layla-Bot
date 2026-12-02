package com.layla.bot.domain;

import com.layla.bot.domain.model.Mensaje;
import java.util.List;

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
            enManitos = false;
            primerTickAgotadoMs = 0;
            aviso = "Nuevo chat detectado: " + chatId;
        }

        List<Mensaje> mensajes = chatParser.parsear(conversacion);
        Mensaje ultimo = mensajes.isEmpty() ? null : mensajes.get(mensajes.size() - 1);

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
                    return Decision.esperar("Esperando respuesta... " + ((ESPERA_RESPUESTA_MS - espera) / 1000) + "s", aviso);
                }
                if (ahoraMs - ultimoSaltoMs >= REINTENTO_SALTO_MS) {
                    ultimoSaltoMs = ahoraMs;
                    return Decision.saltar("Sin respuesta. Buscando otro chat...", aviso);
                }
                return Decision.esperar("Sin respuesta. Esperando...", aviso);
            }
        }

        if (ultimo == null || !ultimo.esEntrante()) {
            if (aperturaEnviadaParaChatActual) return Decision.nada("Ya escribí. Esperando...", aviso);
            if (ahoraMs - ultimaAperturaMs < INTERVALO_APERTURA_MS) return Decision.esperar("Esperando apertura...", aviso);
            aperturaEnviadaParaChatActual = true;
            ultimaAperturaMs = ahoraMs;
            return Decision.abrir("Generando apertura...", aviso);
        }

        String clave = mensajes.size() + "|" + ultimo.getTexto();
        if (clave.equals(ultimaClave)) return Decision.nada("Ya respondí.", aviso);
        ultimaClave = clave;
        ultimoMensajeRespondido = ultimo.getTexto();
        return Decision.responder("Generando respuesta...", aviso, ultimo.getTexto());
    }

    public Decision decidirPorPantalla(PantallaTipo tipo, boolean hayBotonSiguiente, long ahoraMs) {
        // --- BANDEJA DE MANITOS ---
        if (tipo == PantallaTipo.BANDEJA_MANITOS) {
            enManitos = true;
            primerTickAgotadoMs = 0;
            
            if (rondaManitosEnCurso) {
                return Decision.esperar("ronda en curso", null);
            }
            // Si acaba de llegar, lanzar la ronda inmediatamente
            if (ahoraMs - ultimaRondaManitosMs > TiemposBot.COOLDOWN_RONDA_MANITOS_MS) {
                ultimaRondaManitosMs = ahoraMs;
                return Decision.lanzarRondaManitos("lanzando ronda manitos", null);
            }
            // Si ya pasó la ronda, esperar un poco y volver
            if (ahoraMs - ultimaRondaManitosMs > TiemposBot.ESPERA_DESPUES_DE_RONDA_MS) {
                ultimoRetornoMensajesMs = ahoraMs;
                return Decision.volverAMensajes("volviendo a mensajes", null);
            }
            return Decision.esperar("esperando respuestas en manitos", null);
        }

        // --- BANDEJA DE MENSAJES ---
        if (tipo == PantallaTipo.BANDEJA_MENSAJES) {
            if (hayBotonSiguiente) {
                enManitos = false;
                primerTickAgotadoMs = 0;
                return Decision.nada("mensajes con pendientes", null);
            }
            if (!enManitos) {
                if (primerTickAgotadoMs == 0) {
                    primerTickAgotadoMs = ahoraMs;
                    return Decision.esperar("bandeja agotada, confirmando...", null);
                }
                if (ahoraMs - primerTickAgotadoMs < TiemposBot.ESPERA_ANTES_DE_MANITOS_MS) {
                    return Decision.esperar("confirmando agotada...", null);
                }
                ultimaNavegacionManitosMs = ahoraMs;
                return Decision.irAManitos("navegando a manitos", null);
            }
            enManitos = false;
            primerTickAgotadoMs = 0;
            return Decision.nada("de vuelta en mensajes", null);
        }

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

    public void setRondaManitosEnCurso(boolean v) { this.rondaManitosEnCurso = v; }
    public boolean isEsperandoRespuesta() { return esperandoRespuesta; }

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