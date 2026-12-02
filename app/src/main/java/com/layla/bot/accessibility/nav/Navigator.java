package com.layla.bot.accessibility.nav;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.graphics.Rect;
import android.util.Log;
import android.view.accessibility.AccessibilityNodeInfo;

import com.layla.bot.accessibility.Config;
import com.layla.bot.accessibility.NodeUtils;

import java.util.List;

/** Sabe tocar tabs, entrar a manitos y volver a mensajes. Solo navegación. */
public class Navigator {

    private static final String TAG = "LaylaNav";

    private final AccessibilityService service;
    private final DetectorPantalla detector;

    public Navigator(AccessibilityService service, DetectorPantalla detector) {
        this.service = service;
        this.detector = detector;
    }

    public PantallaActual snapshot(AccessibilityNodeInfo root, String conversacion, String nombre) {
        boolean esLayla = root != null
                && Config.LAYLA_PKG.equals(String.valueOf(root.getPackageName()));
        boolean hayChat = conversacion != null && !conversacion.isEmpty();
        boolean haySig = detector.hayBotonSiguienteChat(root);
        boolean enManitos = detector.estaEnBandejaManitos(root);
        boolean enMensajes = detector.estaEnBandejaMensajes(root, haySig);
        return new PantallaActual(esLayla, hayChat, conversacion, nombre, haySig, enManitos, enMensajes);
    }

    public boolean irAManitos(AccessibilityNodeInfo root) {
        return tocarTabInferior(root, Config.INDICE_TAB_DESCUBRIR);
    }

    public boolean irAMensajes(AccessibilityNodeInfo root) {
        return tocarTabInferior(root, Config.INDICE_TAB_MENSAJES);
    }

    private boolean tocarTabInferior(AccessibilityNodeInfo root, int indice) {
        if (root == null) return false;
        List<AccessibilityNodeInfo> contenedores = null;
        try {
            contenedores = root.findAccessibilityNodeInfosByViewId(
                    Config.LAYLA_PKG + ":id/" + Config.ID_BOTTOM_NAV_CONTAINER);
            if (contenedores == null || contenedores.isEmpty()) return false;
            AccessibilityNodeInfo cont = contenedores.get(0);
            if (cont == null || cont.getChildCount() <= indice) return false;
            AccessibilityNodeInfo tab = null;
            try {
                tab = cont.getChild(indice);
                if (tab == null) return false;
                if (tab.isClickable()
                        && tab.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
                Rect r = new Rect();
                tab.getBoundsInScreen(r);
                return tapEn(r.centerX(), r.centerY());
            } finally {
                NodeUtils.recycle(tab);
            }
        } finally {
            NodeUtils.recycleAll(contenedores);
        }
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