// ... (mantén los imports y constructor igual)

    private void ejecutar(Decision d, String conv, String nombreUsuario, String cfAccount, String cfToken, Callback cb) {
        if (d.aviso != null) cb.onEstado(d.aviso);
        cb.onEstado(d.estado);

        switch (d.tipo) {
            case SALTAR:
                chat.pulsarSiguienteChat(resultado -> cb.onEstado("Salto: " + resultado));
                break;
            case ABRIR:
                // ... (igual)
                break;
            case RESPONDER:
                // ... (igual)
                break;
            case IR_A_MANITOS:
                // Solo navega al tab
                manitos.irATabDescubrir(r1 -> cb.onEstado("nav manitos: " + r1));
                break;
            case LANZAR_RONDA_MANITOS:
                // Lanza la ronda
                autoResponder.setRondaManitosEnCurso(true);
                manitos.lanzarRonda(resultado -> {
                    autoResponder.registrarRondaManitosTerminada();
                    cb.onEstado("ronda: " + resultado);
                });
                break;
            case VOLVER_A_MENSAJES:
                manitos.irATabMensajes(r -> cb.onEstado("nav mensajes: " + r));
                break;
            case NADA:
            case ESPERAR:
            default:
                break;
        }
    }