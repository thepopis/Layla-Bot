package com.layla.bot.service;

import com.layla.bot.domain.ChatParser;
import com.layla.bot.domain.model.Mensaje;

import java.util.List;

/**
 * Decide si hay que saltar al siguiente chat.
 * Regla: si el último mensaje de la conversación no es de ELLOS, saltamos.
 */
public class SiguienteChatUseCase {

    private final ChatParser chatParser;
    private final BotStatusStore store;

    public SiguienteChatUseCase(ChatParser chatParser, BotStatusStore store) {
        this.chatParser = chatParser;
        this.store = store;
    }

    /**
     * Devuelve true si el bot debe pulsar "siguiente chat".
     * Es decir: hay conversación abierta pero el último mensaje NO es de ELLOS.
     */
    public boolean debeSaltar(String conversacionVolcado) {
        if (conversacionVolcado == null || conversacionVolcado.isEmpty()) {
            store.mutar(b -> b.estado("No hay conversación abierta, no se puede saltar."));
            return false;
        }

        Mensaje ultimo = chatParser.ultimoEntrante(conversacionVolcado);
        if (ultimo == null) {
            store.mutar(b -> b.estado("El último mensaje no es del otro. Saltando al siguiente..."));
            return true;
        }

        // Comprobación extra: ¿el último mensaje de la lista es de ELLOS?
        List<Mensaje> todos = chatParser.parsear(conversacionVolcado);
        if (!todos.isEmpty() && !todos.get(todos.size() - 1).esEntrante()) {
            store.mutar(b -> b.estado("El último mensaje es mío. Saltando al siguiente..."));
            return true;
        }

        store.mutar(b -> b.estado("El último mensaje es de ELLOS. No se salta."));
        return false;
    }
}