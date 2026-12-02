package com.layla.bot.accessibility;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Handler;
import android.util.Log;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.List;

/**
 * Navegación y ejecución de la ronda de manitos.
 * Encapsula: tocar tabs inferiores y lanzar ManitosRonda.
 */
public class ManitosController {

    private static final String TAG = "LaylaManitos";

    public interface Callback {
        void onTerminado(String resultado);
    }

    private final AccessibilityService service;
    private final Handler handler;

    public ManitosController(AccessibilityService service, Handler handler) {
        this.service = service;
        this.handler = handler;
    }

    /** Pulsa el tab inferior de descubrir/manitos (índice 0 = casita). */
    public void irATabDescubrir(Callback cb) {
        tocarTab(Config.INDICE_TAB_DESCUBRIR, cb);
    }

    /** Pulsa el tab inferior de mensajes (índice 3). */
    public void irATabMensajes(Callback cb) {
        tocarTab(Config.INDICE_TAB_MENSAJES, cb);
    }

    /** Lanza la ronda de manitos. */
    public void lanzarRonda(Callback cb) {
        ManitosRonda ronda = new ManitosRonda(
                service, handler,
                Config.MANITOS_POR_RONDA,
                Config.ESPERA_ENTRE_MANITOS_MS);
        ronda.ejecutar((alMenosUna, motivo) -> cb.onTerminado(motivo));
    }

    private void tocarTab(int indice, Callback cb) {
        handler.post(() -> {
            AccessibilityNodeInfo root = null;
            try {
                root = service.getRootInActiveWindow();
                if (root == null) { cb.onTerminado("sin ventana"); return; }
                String pkg = String.valueOf(root.getPackageName());
                if (!Config.LAYLA_PKG.equals(pkg)) { cb.onTerminado("no es Layla"); return; }

                List<AccessibilityNodeInfo> conts = root.findAccessibilityNodeInfosByViewId(
                        Config.LAYLA_PKG + ":id/" + Config.ID_BOTTOM_NAV_CONTAINER);
                if (conts == null || conts.isEmpty()) {
                    NodeUtils.recycleAll(conts);
                    cb.onTerminado("sin barra");
                    return;
                }
                AccessibilityNodeInfo cont = conts.get(0);
                AccessibilityNodeInfo tab = null;
                try {
                    if (cont == null || cont.getChildCount() <= indice) {
                        cb.onTerminado("sin tab " + indice);
                        return;
                    }
                    tab = cont.getChild(indice);
                    if (tab == null) { cb.onTerminado("tab null"); return; }
                    boolean ok;
                    if (tab.isClickable()
                            && tab.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                        ok = true;
                    } else {
                        Rect r = new Rect();
                        tab.getBoundsInScreen(r);
                        ok = tapEn(r.centerX(), r.centerY());
                    }
                    cb.onTerminado(ok ? "tab " + indice + " OK" : "tab " + indice + " falló");
                } finally {
                    NodeUtils.recycle(tab);
                    NodeUtils.recycleAll(conts);
                }
            } finally {
                NodeUtils.recycle(root);
            }
        });
    }

    private boolean tapEn(int x, int y) {
        try {
            Path path = new Path();
            path.moveTo(x, y);
            GestureDescription.StrokeDescription stroke =
                    new GestureDescription.StrokeDescription(path, 0, 100);
            GestureDescription gesture = new GestureDescription.Builder()
                    .addStroke(stroke).build();
            return service.dispatchGesture(gesture, null, null);
        } catch (Exception e) {
            Log.w(TAG, "Tap fallido", e);
            return false;
        }
    }
}