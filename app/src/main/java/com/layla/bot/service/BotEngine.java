package com.layla.bot.service;

import com.layla.bot.accessibility.ManitosController;
import com.layla.bot.data.IaRepository;
import com.layla.bot.domain.AutoResponder;
import com.layla.bot.domain.Decision;
import com.layla.bot.domain.PantallaTipo;
import com.layla.bot.domain.port.ChatGateway;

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

    public void procesar(String conversacion, String nombreUsuario,
                         String cfAccount, String cfToken,
                         Callback cb) {
        final String conv = conversacion != null ? conversacion : "";
        final Decision d = autoResponder.decidir(conv, nombreUsuario, System.currentTimeMillis());
        ejecutar(d, conv, nombreUsuario, cfAccount, cfToken, cb);
    }

    /**
     * Ejecuta una decisión que ya se tomó (p. ej. en BotController). Hay que usarlo en vez de
     * procesar() cuando la decisión ya fue calculada: decidir() otra vez cambiaría el estado
     * interno del AutoResponder y devolvería "esperar" en lugar de responder.
     */
    public void ejecutarYa(Decision d, String conversacion, String nombreUsuario,
                           String cfAccount, String cfToken, Callback cb) {
        ejecutar(d, conversacion != null ? conversacion : "", nombreUsuario, cfAccount, cfToken, cb);
    }

    public void procesarPantalla(PantallaTipo tipo, boolean hayBotonSiguiente,
                                 String cfAccount, String cfToken,
                                 Callback cb) {
        final Decision d = autoResponder.decidirPorPantalla(
                tipo, hayBotonSiguiente, System.currentTimeMillis());
        ejecutar(d, "", "", cfAccount, cfToken, cb);
    }

    private void ejecutar(Decision d, String conv, String nombreUsuario,
                          String cfAccount, String cfToken, Callback cb) {
        if (d.aviso != null && !d.aviso.isEmpty()) cb.onEstado(d.aviso);
        cb.onEstado(d.estado);

        switch (d.tipo) {
            case SALTAR:
                chat.pulsarSiguienteChat(resultado -> cb.onEstado("Salto: " + resultado));
                break;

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

            case IR_A_MANITOS:
                // Solo hace el tap en el tab inferior (casita)
                manitos.irATabDescubrir(r -> cb.onEstado("nav manitos: " + r));
                break;

            case LANZAR_RONDA_MANITOS:
                // Inicia la animación/taps de las manitos
                autoResponder.setRondaManitosEnCurso(true);
                manitos.lanzarRonda(resultado -> {
                    autoResponder.registrarRondaManitosTerminada();
                    cb.onEstado("ronda: " + resultado);
                });
                break;

            case VOLVER_A_MENSAJES:
                // Tap en el tab inferior (bocadillo de chat)
                manitos.irATabMensajes(r -> cb.onEstado("nav mensajes: " + r));
                break;

            case NADA:
            case ESPERAR:
            default:
                // Solo se actualiza el estado, ya hecho arriba
                break;
        }
    }

    public boolean isEsperandoRespuesta() {
        return autoResponder.isEsperandoRespuesta();
    }

    public void reset() {
        autoResponder.reset();
    }
}