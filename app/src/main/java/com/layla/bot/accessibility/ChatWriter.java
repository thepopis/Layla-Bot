package com.layla.bot.accessibility;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Handler;
import android.util.Log;
import android.view.accessibility.AccessibilityNodeInfo;

import com.layla.bot.domain.port.ChatGateway;

import java.util.List;

public class ChatWriter implements ChatGateway {

    private static final String TAG = "ChatWriter";

    private final AccessibilityService service;
    private final Handler handler;
    private final ChatReader chatReader = new ChatReader();

    public ChatWriter(AccessibilityService service, Handler handler) {
        this.service = service;
        this.handler = handler;
    }

    // ---------- Implementación de ChatGateway ----------

    @Override
    public String leerConversacion() {
        AccessibilityNodeInfo root = service.getRootInActiveWindow();
        if (root == null) return null;
        try {
            return chatReader.leerConversacion(root);
        } finally {
            NodeUtils.recycle(root);
        }
    }

    @Override
    public String leerNombre() {
        AccessibilityNodeInfo root = service.getRootInActiveWindow();
        if (root == null) return "";
        try {
            return chatReader.leerNombreUsuario(root);
        } finally {
            NodeUtils.recycle(root);
        }
    }

    @Override
    public void escribirYEnviar(String texto, Callback cb) {
        AccessibilityNodeInfo root = service.getRootInActiveWindow();
        if (root == null || !Config.LAYLA_PKG.equals(String.valueOf(root.getPackageName()))) {
            NodeUtils.recycle(root);
            cb.onResultado("Falló: no estás en Layla.");
            return;
        }

        List<AccessibilityNodeInfo> cajas =
                root.findAccessibilityNodeInfosByViewId(Config.LAYLA_PKG + ":id/et_input_msg");
        if (cajas == null || cajas.isEmpty()) {
            NodeUtils.recycle(root);
            cb.onResultado("Falló: no encuentro la caja de texto.");
            return;
        }

        AccessibilityNodeInfo caja = cajas.get(0);
        if (!caja.isEditable()) {
            NodeUtils.recycleAll(cajas);
            NodeUtils.recycle(root);
            cb.onResultado("Falló: el nodo no es editable.");
            return;
        }

        ClipboardManager cm = (ClipboardManager) service.getSystemService(
                AccessibilityService.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("layla", texto));
        }

        boolean click = caja.performAction(AccessibilityNodeInfo.ACTION_CLICK);
        handler.postDelayed(() -> {
            boolean paste = caja.performAction(AccessibilityNodeInfo.ACTION_PASTE);
            handler.postDelayed(() -> {
                boolean enviado = pulsarEnviar();
                NodeUtils.recycleAll(cajas);
                NodeUtils.recycle(root);
                cb.onResultado("click=" + click + ", paste=" + paste + ", enviado=" + enviado);
            }, Config.DELAY_PASTE_A_ENVIAR_MS);
        }, Config.DELAY_CLICK_A_PASTE_MS);
    }

    @Override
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

                Path path = new Path();
                path.moveTo(rect.centerX(), rect.centerY());
                GestureDescription.StrokeDescription stroke =
                        new GestureDescription.StrokeDescription(path, 0L, 100L);
                GestureDescription gesture = new GestureDescription.Builder()
                        .addStroke(stroke).build();
                boolean ok = service.dispatchGesture(gesture, null, null);
                cb.onResultado("OK: siguiente chat pulsado (tap gestual=" + ok + ").");
            } finally {
                NodeUtils.recycleAll(botones);
            }
        } finally {
            NodeUtils.recycle(raiz);
        }
    }

    // ---------- Utilidades extra (no son de ChatGateway, pero las usamos en LaylaAccessibilityService) ----------

    /** Pulsa el botón "atrás" del sistema para salir del chat. */
    public void pulsarAtras() {
        try {
            service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK);
        } catch (Exception e) {
            Log.w(TAG, "No se pudo pulsar atrás", e);
        }
    }

    /**
     * Abre el chat en la posición `idx` de la lista de chats (rv_chat_list).
     */
    public boolean abrirChatPorIndice(int idx) {
        AccessibilityNodeInfo root = service.getRootInActiveWindow();
        if (root == null) return false;
        try {
            List<AccessibilityNodeInfo> listas =
                    root.findAccessibilityNodeInfosByViewId(Config.LAYLA_PKG + ":id/rv_chat_list");
            if (listas == null || listas.isEmpty()) return false;
            try {
                AccessibilityNodeInfo lista = listas.get(0);
                List<AccessibilityNodeInfo> filas = new java.util.ArrayList<>();
                for (int i = 0; i < lista.getChildCount(); i++) {
                    AccessibilityNodeInfo h = lista.getChild(i);
                    if (h == null) continue;
                    String id = h.getViewIdResourceName();
                    if (id != null && id.endsWith("/cl_msg_content")) {
                        filas.add(h);
                    } else {
                        NodeUtils.recycle(h);
                    }
                }
                try {
                    if (idx < 0 || idx >= filas.size()) return false;
                    return filas.get(idx).performAction(AccessibilityNodeInfo.ACTION_CLICK);
                } finally {
                    NodeUtils.recycleAll(filas);
                }
            } finally {
                NodeUtils.recycleAll(listas);
            }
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

                Path path = new Path();
                path.moveTo(rect.centerX(), rect.centerY());
                GestureDescription.StrokeDescription stroke =
                        new GestureDescription.StrokeDescription(path, 0L, 100L);
                GestureDescription gesture = new GestureDescription.Builder()
                        .addStroke(stroke).build();
                return service.dispatchGesture(gesture, null, null);
            } finally {
                NodeUtils.recycleAll(botones);
            }
        } finally {
            NodeUtils.recycle(raiz);
        }
    }
}