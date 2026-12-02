package com.layla.bot.service;

import com.layla.bot.accessibility.ManitosController;
import com.layla.bot.accessibility.PantallaLector;
import com.layla.bot.data.IaRepository;
import com.layla.bot.domain.AutoResponder;
import com.layla.bot.domain.Decision;
import com.layla.bot.domain.port.ChatGateway;

/**
 * Orquestador: pregunta a AutoResponder qué hacer y ejecuta la decisión.
 */
public class BotEngine {

    public interface Callback {
        void onEstado(String mensaje);
    }

    private final AutoResponder autoResponder;
    private final ChatGateway chat;
    private final ResponderUseCase responderUseCase;
    private final DatasetRecorder datasetRecorder;
    private final IaRepository iaRepository;
    private final ManitosController manitos;

    public BotEngine(AutoResponder autoResponder,
                     ChatGateway chat,
                     ResponderUseCase responderUseCase,
                     DatasetRecorder datasetRecorder,
                     IaRepository iaRepository,
                     ManitosController manitos) {
        this.autoResponder = autoResponder;
        this.chat = chat;
        this.responderUseCase = responderUseCase;
        this.datasetRecorder = datasetRecorder;
        this.iaRepository = iaRepository;
        this.manitos = manitos;
    }

    /** Chat abierto: procesar la conversación. */
    public void procesar(String conversacion, String nombreUsuario,
                         String cfAccount, String cfToken,
                         Callback cb) {
        final String conv = conversacion != null ? conversacion : "";
        final Decision d = autoResponder.decidir(conv, nombreUsuario, System.currentTimeMillis());
        ejecutar(d, conv, nombreUsuario, cfAccount, cfToken, cb);
    }

    /** Sin chat: bandeja de mensajes o bandeja de manitos. */
    public void procesarPantalla(PantallaLector.PantallaTipo tipo,
                                 boolean hayBotonSiguiente,
                                 String cfAccount, String cfToken,
                                 Callback cb) {
        final Decision d = autoResponder.decidirPorPantalla(
                tipo, hayBotonSiguiente, System.currentTimeMillis());
        ejecutar(d, "", "", cfAccount, cfToken, cb);
    }

    private void ejecutar(Decision d, String conv, String nombreUsuario,
                          String cfAccount, String cfToken, Callback cb) {
        if (d.aviso != null) cb.onEstado(d.aviso);
        cb.onEstado(d.estado);

        switch (d.tipo) {
            case SALTAR:
                chat.pulsarSiguienteChat(resultado -> cb.onEstado("Salto: " + resultado));
                break;

            case ABRIR:
                responderUseCase.abrirConversacion(cfAccount, cfToken,
                        nombreUsuario, conv,
                        () -> true,
                        resultado -> {
                            cb.onEstado("Apertura: " + resultado);
                            String proveedor = iaRepository.getUltimoProveedor();
                            datasetRecorder.guardar("(apertura)", resultado, nombreUsuario, proveedor);
                            autoResponder.registrarEnvioTerminado(System.currentTimeMillis());
                        });
                break;

            case RESPONDER:
                responderUseCase.responder(cfAccount, cfToken, nombreUsuario,
                        conv, d.textoEntrante,
                        () -> true,
                        resultado -> {
                            cb.onEstado("IA respondió: " + resultado);
                            String proveedor = iaRepository.getUltimoProveedor();
                            datasetRecorder.guardar(d.textoEntrante, resultado, nombreUsuario, proveedor);
                            autoResponder.registrarEnvioTerminado(System.currentTimeMillis());
                        });
                break;

            case IR_A_MANITOS:
                manitos.irATabDescubrir(r1 -> {
                    cb.onEstado("nav manitos: " + r1);
                    // Lanzar ronda en el siguiente tick (dar tiempo a que cargue)
                    autoResponder.setRondaManitosEnCurso(false);
                });
                break;

            case VOLVER_A_MENSAJES:
                manitos.irATabMensajes(r -> cb.onEstado("nav mensajes: " + r));
                break;

            case NADA:
            case ESPERAR:
            default:
                // solo se muestra el estado, ya hecho arriba
                break;
        }
    }

    /** Lanza la ronda de manitos (lo llama BotController al confirmar que estamos en manitos). */
    public void lanzarRondaManitos(Callback cb) {
        autoResponder.setRondaManitosEnCurso(true);
        manitos.lanzarRonda(resultado -> {
            autoResponder.registrarRondaManitosTerminada();
            cb.onEstado("ronda: " + resultado);
        });
    }

    public boolean isEsperandoRespuesta() {
        return autoResponder.isEsperandoRespuesta();
    }

    public void reset() {
        autoResponder.reset();
    }
}