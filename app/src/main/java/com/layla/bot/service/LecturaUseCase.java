package com.layla.bot.service;

import com.layla.bot.domain.ChatParser;
import com.layla.bot.domain.model.Mensaje;

import java.util.List;

public class LecturaUseCase {

    private final ChatParser chatParser;
    private final BotStatusStore store;

    public LecturaUseCase(ChatParser chatParser, BotStatusStore store) {
        this.chatParser = chatParser;
        this.store = store;
    }

    /**
     * Recibe el volcado de conversación (o null si no hay chat) y actualiza el estado.
     * Devuelve true si el ÚLTIMO mensaje de la conversación es de EL (hay algo que responder).
     */
    public boolean procesar(String conversacionVolcado) {
        if (conversacionVolcado == null || conversacionVolcado.isEmpty()) {
            store.mutar(b -> b.estado(
                    "Estás en Layla, pero no veo una conversación abierta."));
            return false;
        }

        List<Mensaje> mensajes = chatParser.parsear(conversacionVolcado);
        if (mensajes.isEmpty()) {
            store.mutar(b -> b
                    .conversacion(conversacionVolcado)
                    .estado("Hay una conversación, pero no pude leer ningún mensaje.")
                    .ultimoEntrante("(ninguno)"));
            return false;
        }

        Mensaje ultimo = mensajes.get(mensajes.size() - 1);
        if (!ultimo.esEntrante()) {
            Mensaje ultimoEntrante = chatParser.ultimoEntrante(conversacionVolcado);
            final String texto = ultimoEntrante != null
                    ? ultimoEntrante.getTexto()
                    : "(ninguno)";
            store.mutar(b -> b
                    .conversacion(conversacionVolcado)
                    .estado("El último mensaje no es de EL (es tuyo o no se pudo identificar). "
                            + "No hay nada que responder.")
                    .ultimoEntrante(texto));
            return false;
        }

        store.mutar(b -> b
                .conversacion(conversacionVolcado)
                .estado("El último mensaje es de EL: hay algo que responder.")
                .ultimoEntrante(ultimo.getTexto()));
        return true;
    }
}