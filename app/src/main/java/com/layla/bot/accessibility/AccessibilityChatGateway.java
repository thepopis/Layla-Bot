package com.layla.bot.accessibility;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityNodeInfo;

import com.layla.bot.domain.port.ChatGateway;

/**
 * "El cuerpo del robot": junta ChatReader (ojos) y ChatWriter (manos)
 * detrás del puerto ChatGateway.
 */
public class AccessibilityChatGateway implements ChatGateway {

    private final AccessibilityService service;
    private final ChatReader reader;
    private final ChatWriter writer;

    public AccessibilityChatGateway(AccessibilityService service,
                                    ChatReader reader,
                                    ChatWriter writer) {
        this.service = service;
        this.reader = reader;
        this.writer = writer;
    }

    @Override
    public String leerConversacion() {
        AccessibilityNodeInfo root = raizDeLayla();
        if (root == null) return null;
        try {
            return reader.leerConversacion(root);
        } finally {
            NodeUtils.recycle(root);
        }
    }

    @Override
    public String leerNombre() {
        AccessibilityNodeInfo root = raizDeLayla();
        if (root == null) return "";
        try {
            return reader.leerNombreUsuario(root);
        } finally {
            NodeUtils.recycle(root);
        }
    }

    @Override
    public void escribirYEnviar(String texto, Callback cb) {
        writer.escribirYEnviar(texto, cb::onResultado);
    }

    @Override
    public void pulsarSiguienteChat(Callback cb) {
        writer.pulsarSiguienteChat(cb::onResultado);
    }

    /** Devuelve la pantalla actual solo si es Layla. Quien la recibe debe reciclarla. */
    private AccessibilityNodeInfo raizDeLayla() {
        AccessibilityNodeInfo root = service.getRootInActiveWindow();
        if (root == null) return null;
        if (!Config.LAYLA_PKG.equals(String.valueOf(root.getPackageName()))) {
            NodeUtils.recycle(root);
            return null;
        }
        return root;
    }
}