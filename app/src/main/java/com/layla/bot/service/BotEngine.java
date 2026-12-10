package com.layla.bot.service;

import com.layla.bot.data.IaRepository;
import com.layla.bot.domain.AutoResponder;
import com.layla.bot.domain.Decision;

/**
 * Solo EJECUTA las decisiones de texto que ya tomó BotController con el AutoResponder:
 * responder a un mensaje o abrir una conversación. No decide nada por su cuenta
 * (decidir dos veces cambiaba el estado interno y la segunda vez devolvía "esperar").
 */
public class BotEngine {

    public interface Callback {
        void onEstado(String mensaje);
    }

    private final AutoResponder autoResponder;
    private final ResponderUseCase responderUseCase;
    private final DatasetRecorder datasetRecorder;
    private final IaRepository iaRepository;

    public BotEngine(AutoResponder autoResponder,
                     ResponderUseCase responderUseCase,
                     DatasetRecorder datasetRecorder,
                     IaRepository iaRepository) {
        this.autoResponder = autoResponder;
        this.responderUseCase = responderUseCase;
        this.datasetRecorder = datasetRecorder;
        this.iaRepository = iaRepository;
    }

    public void ejecutar(Decision d, String conversacion, String nombreUsuario,
                         String cfAccount, String cfToken, Callback cb) {
        final String conv = conversacion != null ? conversacion : "";
        if (d.aviso != null && !d.aviso.isEmpty()) cb.onEstado(d.aviso);
        cb.onEstado(d.estado);

        switch (d.tipo) {
            case ABRIR:
                responderUseCase.abrirConversacion(cfAccount, cfToken,
                        nombreUsuario, conv, () -> true,
                        resultado -> {
                            cb.onEstado("Apertura: " + resultado);
                            String proveedor = iaRepository.getUltimoProveedor();
                            datasetRecorder.guardar("(apertura)", resultado, nombreUsuario, proveedor);
                            autoResponder.registrarEnvioTerminado(System.currentTimeMillis());
                        });
                break;

            case RESPONDER:
                responderUseCase.responder(cfAccount, cfToken, nombreUsuario,
                        conv, d.textoEntrante, () -> true,
                        resultado -> {
                            cb.onEstado("IA respondió: " + resultado);
                            String proveedor = iaRepository.getUltimoProveedor();
                            datasetRecorder.guardar(d.textoEntrante, resultado, nombreUsuario, proveedor);
                            autoResponder.registrarEnvioTerminado(System.currentTimeMillis());
                        });
                break;

            default:
                // Las demás decisiones (navegar, saltar, esperar) las ejecuta BotController
                break;
        }
    }
}
