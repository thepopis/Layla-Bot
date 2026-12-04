package com.layla.bot.accessibility;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Handler;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.List;
import java.util.Locale;

public class ManitosController {
    private final AccessibilityService service;
    private final Handler handler;

    public interface Callback { void onTerminado(String resultado); }

    public ManitosController(AccessibilityService service, Handler handler) {
        this.service = service;
        this.handler = handler;
    }

    public void irATabDescubrir(Callback cb) { tocarTab(Config.INDICE_TAB_DESCUBRIR, cb); }
    public void irATabMensajes(Callback cb) { tocarTab(Config.INDICE_TAB_MENSAJES, cb); }

    public void lanzarRonda(Callback cb) {
        ManitosRonda ronda = new ManitosRonda(service, handler, Config.MANITOS_POR_RONDA, Config.ESPERA_ENTRE_MANITOS_MS);
        ronda.ejecutar((alMenosUna, motivo) -> cb.onTerminado(motivo));
    }

    /**
     * Abre el primer chat real de la bandeja de mensajes (salta "Mi Sala de Chat" y
     * "Mensaje del sistema"). Estando dentro de un chat aparece el botón "siguiente chat",
     * que lleva a los chats con mensajes sin leer.
     */
    public void abrirPrimerChat(Callback cb) {
        handler.post(() -> {
            AccessibilityNodeInfo root = null;
            List<AccessibilityNodeInfo> filas = null;
            try {
                root = service.getRootInActiveWindow();
                if (root == null) { cb.onTerminado("Sin ventana: no pude abrir un chat"); return; }

                filas = root.findAccessibilityNodeInfosByViewId(
                        Config.LAYLA_PKG + ":id/" + Config.ID_CL_MSG_CONTENT);
                if (filas == null || filas.isEmpty()) { cb.onTerminado("No veo filas de chat en la bandeja"); return; }

                for (AccessibilityNodeInfo fila : filas) {
                    if (fila == null || !fila.isVisibleToUser()) continue;
                    String texto = textoDe(fila, 0).toLowerCase(Locale.ROOT);
                    if (texto.contains("mi sala de chat") || texto.contains("mensaje del sistema")) continue;

                    Rect caja = new Rect();
                    fila.getBoundsInScreen(caja);
                    if (clickConAncestros(fila)) {
                        handler.postDelayed(() -> cb.onTerminado("Chat abierto"), 1500);
                    } else {
                        tocarEn(caja.centerX(), caja.centerY(), "fila de chat", cb);
                    }
                    return;
                }
                cb.onTerminado("No hay chats reales visibles en la bandeja");
            } catch (Exception e) {
                cb.onTerminado("Error abriendo chat: " + e.getMessage());
            } finally {
                NodeUtils.recycleAll(filas);
                NodeUtils.recycle(root);
            }
        });
    }

    /**
     * Toca un tab de la barra inferior. Primero click por nodo (no depende de coordenadas ni
     * de la barra de navegación del sistema); si no se puede, gesto en el centro real del tab.
     * El callback siempre se invoca exactamente una vez, con el resultado verdadero.
     */
    private void tocarTab(int indice, Callback cb) {
        handler.post(() -> {
            AccessibilityNodeInfo root = null;
            List<AccessibilityNodeInfo> lista = null;
            try {
                root = service.getRootInActiveWindow();
                if (root == null) { cb.onTerminado("Sin ventana: no pude tocar el tab " + indice); return; }

                lista = root.findAccessibilityNodeInfosByViewId(
                        Config.LAYLA_PKG + ":id/" + Config.ID_BOTTOM_NAV_CONTAINER);
                if (lista == null || lista.isEmpty()) { cb.onTerminado("No veo la barra inferior"); return; }

                AccessibilityNodeInfo barra = lista.get(0);
                AccessibilityNodeInfo tab = barra.getChild(indice);
                if (tab == null) {
                    cb.onTerminado("La barra no tiene el tab " + indice + " (hijos: " + barra.getChildCount() + ")");
                    return;
                }
                Rect caja = new Rect();
                tab.getBoundsInScreen(caja);

                // 1) click sobre el tab o su primer ancestro clicable
                boolean ok = clickConAncestros(tab);
                NodeUtils.recycle(tab);

                if (ok) {
                    handler.postDelayed(() -> cb.onTerminado("Click en tab " + indice + " OK"), 1500);
                    return;
                }

                // 2) respaldo: gesto en el centro del tab
                tocarEn(caja.centerX(), caja.centerY(), "tab " + indice, cb);
            } catch (Exception e) {
                cb.onTerminado("Error navegando: " + e.getMessage());
            } finally {
                NodeUtils.recycleAll(lista);
                NodeUtils.recycle(root);
            }
        });
    }

    /** Click sobre el nodo o su primer ancestro clicable (máx. 4 niveles). No recicla el nodo recibido. */
    private boolean clickConAncestros(AccessibilityNodeInfo nodo) {
        boolean ok = false;
        AccessibilityNodeInfo actual = nodo;
        boolean esOriginal = true;
        for (int i = 0; i < 4 && actual != null; i++) {
            if (actual.isClickable()) {
                ok = actual.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                break;
            }
            AccessibilityNodeInfo padre = actual.getParent();
            if (!esOriginal) NodeUtils.recycle(actual);
            actual = padre;
            esOriginal = false;
        }
        if (actual != null && !esOriginal) NodeUtils.recycle(actual);
        return ok;
    }

    private String textoDe(AccessibilityNodeInfo nodo, int profundidad) {
        if (nodo == null || profundidad > 5) return "";
        StringBuilder sb = new StringBuilder();
        CharSequence t = nodo.getText();
        if (t != null) sb.append(t).append(' ');
        for (int i = 0; i < nodo.getChildCount(); i++) {
            AccessibilityNodeInfo h = nodo.getChild(i);
            if (h == null) continue;
            try {
                sb.append(textoDe(h, profundidad + 1));
            } finally {
                NodeUtils.recycle(h);
            }
        }
        return sb.toString();
    }

    private void tocarEn(int x, int y, String que, Callback cb) {
        if (x <= 0 || y <= 0) { cb.onTerminado("Sin coordenadas válidas para " + que); return; }
        Path path = new Path();
        path.moveTo(x, y);
        GestureDescription gesto = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path, 0, 100))
                .build();
        boolean aceptado = service.dispatchGesture(gesto, new AccessibilityService.GestureResultCallback() {
            @Override public void onCompleted(GestureDescription g) {
                handler.postDelayed(() -> cb.onTerminado("Gesto en " + que + " OK"), 1500);
            }
            @Override public void onCancelled(GestureDescription g) {
                cb.onTerminado("Gesto cancelado en " + que);
            }
        }, handler);
        if (!aceptado) cb.onTerminado("Gesto rechazado por el sistema (¿falta canPerformGestures?)");
    }
}
