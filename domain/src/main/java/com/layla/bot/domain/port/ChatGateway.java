package com.layla.bot.domain.port;

/**
 * Contrato para leer y escribir en el chat de Layla.
 * :app implementa este puerto con ChatReader + ChatWriter.
 */
public interface ChatGateway {

    /** Lee la conversación visible. Devuelve null si no hay chat abierto. */
    String leerConversacion();

    /** Nombre del chico con el que se habla (o "" si no se encuentra). */
    String leerNombre();

    /**
     * Escribe un texto y pulsa enviar.
     * El callback recibe un mensaje descriptivo del resultado.
     */
    void escribirYEnviar(String texto, Callback cb);

    /** Pulsa el botón "siguiente chat". */
    void pulsarSiguienteChat(Callback cb);

    interface Callback {
        void onResultado(String mensaje);
    }
}