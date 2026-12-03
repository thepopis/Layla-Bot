package com.layla.bot.domain;

import com.layla.bot.domain.model.Mensaje;
import java.util.List;

public class AutoResponder {
    public static final long INTERVALO_APERTURA_MS = 30000;
    public static final long ESPERA_RESPUESTA_MS = 15000;

    private final ChatParser chatParser;
    private volatile boolean esperandoRespuesta = false;
    private volatile long inicioEspera = 0;
    private volatile String chatActual = null;
    private volatile long ultimaAperturaMs = 0;

    public AutoResponder(ChatParser chatParser) {
        this.chatParser = chatParser;
    }

    public Decision decidir(String conversacion, String nombreUsuario, long ahoraMs) {
        if (conversacion == null) conversacion = "";
        
        if (nombreUsuario != null && !nombreUsuario.equals(chatActual)) {
            chatActual = nombreUsuario;
            esperandoRespuesta = false;
            ultimaAperturaMs = 0;
        }

        List<Mensaje> mensajes = chatParser.parsear(conversacion);
        Mensaje ultimo = mensajes.isEmpty() ? null : mensajes.get(mensajes.size() - 1);

        if (esperandoRespuesta) {
            if (ultimo != null && ultimo.esEntrante()) {
                esperandoRespuesta = false;
            } else {
                if (ahoraMs - inicioEspera > ESPERA_RESPUESTA_MS) {
                    return Decision.saltar("Buscando otro chat...", null);
                }
                return Decision.esperar("Esperando respuesta...", null);
            }
        }

        if (ultimo == null || !ultimo.esEntrante()) {
            // RESCATE: Si el último mensaje es mío o no hay, pero el bot cree que está en chat
            // (o pasaron 10s desde mi último mensaje), forzamos el salto.
            if (ahoraMs - ultimaAperturaMs > 10000) {
                return Decision.saltar("Forzando salto al siguiente chat...", null);
            }
            ultimaAperturaMs = ahoraMs;
            return Decision.abrir("Generando apertura...", null);
        }

        return Decision.responder("Generando respuesta...", null, ultimo.getTexto());
    }

    public Decision decidirPorPantalla(PantallaTipo tipo, boolean hayBotonSiguiente, long ahoraMs) {
        if (tipo == PantallaTipo.BANDEJA_MANITOS) {
            // Si estamos en manitos, volvemos a mensajes de inmediato para buscar chats
            return Decision.volverAMensajes("Volviendo a mensajes...", null);
        }

        if (tipo == PantallaTipo.BANDEJA_MENSAJES) {
            if (hayBotonSiguiente) {
                return Decision.nada("Hay chats pendientes", null);
            }
            // Si estamos en la bandeja de mensajes y no hay siguiente, vamos a manitos
            return Decision.irAManitos("Navegando a manitos", null);
        }

        return Decision.nada("Esperando...", null);
    }

    public void registrarEnvioTerminado(long ahoraMs) {
        esperandoRespuesta = true;
        inicioEspera = ahoraMs;
    }

    public void registrarRondaManitosTerminada() {}
    public void setRondaManitosEnCurso(boolean v) {}
    public boolean isEsperandoRespuesta() { return esperandoRespuesta; }

    public void reset() {
        esperandoRespuesta = false;
        inicioEspera = 0;
        chatActual = null;
        ultimaAperturaMs = 0;
    }
}