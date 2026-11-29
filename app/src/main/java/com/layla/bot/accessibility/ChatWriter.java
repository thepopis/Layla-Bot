package com.layla.bot.accessibility;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Handler;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.List;

public class ChatWriter {

    public interface Callback {
        void onResultado(String mensaje);
    }

    private final AccessibilityService service;
    private final Handler handler;

    public ChatWriter(AccessibilityService service, Handler handler) {
        this.service = service;
        this.handler = handler;
    }

    public void escribirYEnviar(String texto, Callback cb) {
        // Paso 1: buscar la caja y hacer clic
        AccessibilityNodeInfo caja = buscarCaja();
        if (caja == null) {
            cb.onResultado("Falló: no encuentro la caja de texto (¿sigues en Layla?).");
            return;
        }
        if (!caja.isEditable()) {
            NodeUtils.recycle(caja);
            cb.onResultado("Falló: el nodo no es editable.");
            return;
        }

        ClipboardManager cm = (ClipboardManager) service.getSystemService(
                AccessibilityService.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("layla", texto));
        }

        final boolean click = caja.performAction(AccessibilityNodeInfo.ACTION_CLICK);
        NodeUtils.recycle(caja);

        // Paso 2: volver a buscar la caja y pegar
        handler.postDelayed(() -> {
            AccessibilityNodeInfo caja2 = buscarCaja();
            if (caja2 == null) {
                cb.onResultado("Falló: la caja de texto desapareció antes de pegar.");
                return;
            }
            final boolean paste = caja2.performAction(AccessibilityNodeInfo.ACTION_PASTE);
            NodeUtils.recycle(caja2);

            // Paso 3: pulsar enviar (esto ya busca el botón de nuevo)
            handler.postDelayed(() -> {
                boolean enviado = pulsarEnviar();
                cb.onResultado("click=" + click + ", paste=" + paste + ", enviado=" + enviado);
            }, Config.DELAY_PASTE_A_ENVIAR_MS);
        }, Config.DELAY_CLICK_A_PASTE_MS);
    }

    /** Pulsa el botón "siguiente chat" (ll_next_unread). */
    public void pulsarSiguienteChat(Callback cb) {
        AccessibilityNodeInfo raiz = service.getRootInActiveWindow();
        if (raiz == null) {
            cb.onResultado("Falló: no hay ventana activa.");
            return;
        }

        try {
            List<AccessibilityNodeInfo> botones =
                    raiz.findAccessibilityNodeInfosByViewId(Config.LAYLA_PKG + ":id/ll_next_unread");
            if (botones == null || botones.isEmpty()) {
                cb.onResultado("Falló: no encuentro ll_next_unread (¿no hay chats pendientes?).");
                return;
            }

            AccessibilityNodeInfo boton = botones.get(0);
            try {
                if (boton.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    cb.onResultado("OK: siguiente chat pulsado (click directo).");
                    return;
                }

                AccessibilityNodeInfo padre = boton.getParent();
                if (padre != null) {
                    boolean ok = padre.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                    NodeUtils.recycle(padre);
                    if (ok) {
                        cb.onResultado("OK: siguiente chat pulsado (click en padre).");
                        return;
                    }
                }

                Rect rect = new Rect();
                boton.getBoundsInScreen(rect);
                if (rect.width() <= 0 || rect.height() <= 0) {
                    cb.onResultado("Falló: bounds de ll_next_unread inválidos.");
                    return;
                }

                boolean ok = tocar(rect);
                cb.onResultado("OK: siguiente chat pulsado (tap gestual=" + ok + ").");
            } finally {
                NodeUtils.recycleAll(botones);
            }
        } finally {
            NodeUtils.recycle(raiz);
        }
    }

    // ---------------------------------------------------------------

    /**
     * Busca la caja de texto en la pantalla de ahora mismo.
     * Devuelve null si no hay ventana, no es Layla o no está la caja.
     * Quien la recibe debe reciclarla.
     */
    private AccessibilityNodeInfo buscarCaja() {
        AccessibilityNodeInfo root = service.getRootInActiveWindow();
        if (root == null) return null;
        try {
            if (!Config.LAYLA_PKG.equals(String.valueOf(root.getPackageName()))) return null;

            List<AccessibilityNodeInfo> cajas =
                    root.findAccessibilityNodeInfosByViewId(Config.LAYLA_PKG + ":id/et_input_msg");
            if (cajas == null || cajas.isEmpty()) return null;

            for (int i = 1; i < cajas.size(); i++) NodeUtils.recycle(cajas.get(i));
            return cajas.get(0);
        } finally {
            NodeUtils.recycle(root);
        }
    }

    private boolean pulsarEnviar() {
        AccessibilityNodeInfo raiz = service.getRootInActiveWindow();
        if (raiz == null) return false;

        try {
            List<AccessibilityNodeInfo> botones =
                    raiz.findAccessibilityNodeInfosByViewId(Config.LAYLA_PKG + ":id/iv_send");
            if (botones == null || botones.isEmpty()) return false;

            AccessibilityNodeInfo boton = botones.get(0);
            try {
                if (boton.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;

                AccessibilityNodeInfo padre = boton.getParent();
                if (padre != null) {
                    boolean ok = padre.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                    NodeUtils.recycle(padre);
                    if (ok) return true;
                }

                Rect rect = new Rect();
                boton.getBoundsInScreen(rect);
                if (rect.width() <= 0 || rect.height() <= 0) return false;

                return tocar(rect);
            } finally {
                NodeUtils.recycleAll(botones);
            }
        } finally {
            NodeUtils.recycle(raiz);
        }
    }

    /** Toca con el dedo el centro de un rectángulo de la pantalla. */
    private boolean tocar(Rect rect) {
        Path path = new Path();
        path.moveTo(rect.centerX(), rect.centerY());
        GestureDescription.StrokeDescription stroke =
                new GestureDescription.StrokeDescription(path, 0L, 100L);
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(stroke).build();
        return service.dispatchGesture(gesture, null, null);
    }
}