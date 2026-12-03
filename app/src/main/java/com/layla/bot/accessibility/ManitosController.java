package com.layla.bot.accessibility;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Handler;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.List;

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
                boolean ok = false;
                AccessibilityNodeInfo actual = tab;
                for (int i = 0; i < 4 && actual != null; i++) {
                    if (actual.isClickable()) {
                        ok = actual.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                        break;
                    }
                    AccessibilityNodeInfo padre = actual.getParent();
                    NodeUtils.recycle(actual);
                    actual = padre;
                }
                if (actual != null) NodeUtils.recycle(actual);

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