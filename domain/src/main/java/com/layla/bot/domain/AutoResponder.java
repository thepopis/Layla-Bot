package com.layla.bot.domain;

import com.layla.bot.domain.model.Mensaje;
import java.util.List;

public class AutoResponder {
    public static final long ESPERA_RESPUESTA_MS = 15000;
    
    private final ChatParser chatParser;
    private volatile boolean esperandoRespuesta = false;
    private volatile long inicioEspera = 0;
    private volatile String ultimoMensajeRespondido = null;
    private volatile String chatActual = null;

    // Estados de navegación
    private volatile boolean yaFuiAManitos = false;

    public AutoResponder(ChatParser chatParser) {
        this.chatParser = chatParser;
    }

    // Cerebro para CHAT
    public Decision decidirChat(String conversacion, String nombreUsuario, long ahoraMs) {
        if (nombreUsuario != null && !nombreUsuario.equals(chatActual)) {
            chatActual = nombreUsuario;
            esperandoRespuesta = false;
            ultimoMensajeRespondido = null;
            yaFuiAManitos = false; // Al entrar a chat, reseteamos manitos
        }

        List<Mensaje> mensajes = chatParser.parsear(conversacion);
        Mensaje ultimo = mensajes.isEmpty() ? null : mensajes.get(mensajes.size() - 1);

        if (esperandoRespuesta) {
            if (ultimo != null && ultimo.esEntrante() && !ultimo.getTexto().equals(ultimoMensajeRespondido)) {
                esperandoRespuesta = false;
            } else {
                if (ahoraMs - inicioEspera > ESPERA_RESPUESTA_MS) {
                    return Decision.saltar("Sin respuesta en 15s. Saliendo del chat...");
                }
                return Decision.esperar("Esperando respuesta...");
            }
        }

        if (ultimo == null || !ultimo.esEntrante()) {
            return Decision.nada("No hay mensajes nuevos de él.");
        }

        ultimoMensajeRespondido = ultimo.getTexto();
        return Decision.responder("Respondiendo a: " + ultimo.getTexto(), ultimo.getTexto());
    }

    // Cerebro para BANDEJAS
    public Decision decidirPantalla(PantallaTipo tipo, boolean haySiguienteChat) {
        if (tipo == PantallaTipo.BANDEJA_MANITOS) {
            if (!yaFuiAManitos) {
                yaFuiAManitos = true;
                return Decision.lanzarRondaManitos("Lanzando ronda de manitos...");
            }
            return Decision.volverAMensajes("Terminando ronda, volviendo a mensajes...");
        }

        if (tipo == PantallaTipo.BANDEJA_MENSAJES) {
            if (haySiguienteChat) {
                yaFuiAManitos = false;
                return Decision.nada("Hay chats pendientes.");
            }
            // Si no hay chats pendientes y no hemos ido a manitos, vamos.
            if (!yaFuiAManitos) {
                yaFuiAManitos = true;
                return Decision.irAManitos("Bandeja vacía. Yendo a manitos...");
            }
            return Decision.nada("Esperando en bandeja...");
        }
        
        return Decision.nada("Esperando...");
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
        yaFuiAManitos = false;
    }

    public boolean isEsperandoRespuesta() { return esperandoRespuesta; }
}