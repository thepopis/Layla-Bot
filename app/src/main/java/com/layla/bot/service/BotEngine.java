package com.layla.bot.service;

import com.layla.bot.accessibility.ChatWriter;
import com.layla.bot.data.IaRepository;
import com.layla.bot.domain.AutoResponder;
import com.layla.bot.domain.Decision;

/**
 * Orquestador: pregunta a AutoResponder qué hacer y ejecuta la decisión.
 */
public class BotEngine {

    public interface Callback {
        void onEstado(String mensaje);
    }

    private final AutoResponder autoResponder;
    private final ChatWriter chatWriter;
    private final ResponderUseCase responderUseCase;
    private final DatasetRecorder datasetRecorder;
    private final IaRepository iaRepository;

    public BotEngine(AutoResponder autoResponder,
                     ChatWriter chatWriter,
                     ResponderUseCase responderUseCase,
                     DatasetRecorder datasetRecorder,
                     IaRepository iaRepository) {
        this.autoResponder = autoResponder;
        this.chatWriter = chatWriter;
        this.responderUseCase = responderUseCase;
        this.datasetRecorder = datasetRecorder;
        this.iaRepository = iaRepository;
    }

    public void procesar(String conversacion, String nombreUsuario,
                         String cfAccount, String cfToken,
                         Callback cb) {
        final String conv = conversacion != null ? conversacion : "";
        final Decision d = autoResponder.decidir(conv, nombreUsuario, System.currentTimeMillis());

        if (d.aviso != null) cb.onEstado(d.aviso);
        cb.onEstado(d.estado);

        if (d.tipo == Decision.Tipo.SALTAR) {
            chatWriter.pulsarSiguienteChat(resultado -> cb.onEstado("Salto: " + resultado));

        } else if (d.tipo == Decision.Tipo.ABRIR) {
            responderUseCase.abrirConversacion(cfAccount, cfToken,
                    nombreUsuario, conv,
                    () -> true,
                    resultado -> {
                        cb.onEstado("Apertura: " + resultado);
                        String proveedor = iaRepository.getUltimoProveedor();
                        datasetRecorder.guardar("(apertura)", resultado, nombreUsuario, proveedor);
                        autoResponder.registrarEnvioTerminado(System.currentTimeMillis());
                    });

        } else if (d.tipo == Decision.Tipo.RESPONDER) {
            responderUseCase.responder(cfAccount, cfToken, nombreUsuario,
                    conv, d.textoEntrante,
                    () -> true,
                    resultado -> {
                        cb.onEstado("IA respondió: " + resultado);
                        String proveedor = iaRepository.getUltimoProveedor();
                        datasetRecorder.guardar(d.textoEntrante, resultado, nombreUsuario, proveedor);
                        autoResponder.registrarEnvioTerminado(System.currentTimeMillis());
                    });
        }
        // NADA y ESPERAR: solo se muestra el estado, ya hecho arriba.
    }

    public boolean isEsperandoRespuesta() {
        return autoResponder.isEsperandoRespuesta();
    }

    public void reset() {
        autoResponder.reset();
    }
}