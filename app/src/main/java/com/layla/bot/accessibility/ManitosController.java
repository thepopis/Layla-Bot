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

    // Navegación por barra inferior
    public void irATabDescubrir(Callback cb) { tocarTabInferior(0, cb); } // Índice 0 = Casita
    public void irATabMensajes(Callback cb) { tocarTabInferior(3, cb); }  // Índice 3 = Mensajes

    private void tocarTabInferior(int indice, Callback cb) {
        handler.post(() -> {
            try {
                AccessibilityNodeInfo root = service.getRootInActiveWindow();
                if (root == null) { cb.onTerminado("Sin ventana"); return; }

                List<AccessibilityNodeInfo> contenedores = root.findAccessibilityNodeInfosByViewId(
                        Config.LAYLA_PKG + ":id/" + Config.ID_BOTTOM_NAV_CONTAINER);
                
                if (contenedores == null || contenedores.isEmpty()) {
                    cb.onTerminado("No encuentro la barra inferior");
                    return;
                }

                AccessibilityNodeInfo cont = contenedores.get(0);
                if (cont.getChildCount() > indice) {
                    AccessibilityNodeInfo tab = cont.getChild(indice);
                    if (tab != null) {
                        Rect r = new Rect();
                        tab.getBoundsInScreen(r);
                        hacerTap(r.centerX(), r.centerY());
                        cb.onTerminado("Tab " + indice + " OK");
                        return;
                    }
                }
                cb.onTerminado("No pude tocar el tab " + indice);
            } catch (Exception e) {
                cb.onTerminado("Error: " + e.getMessage());
            }
        });
    }

    // Lógica de la ronda de saludos
    public void lanzarRonda(Callback cb) {
        ejecutarRonda(cb, 0, false);
    }

    private void ejecutarRonda(Callback cb, int enviados, boolean alMenosUno) {
        if (enviados >= Config.MANITOS_POR_RONDA) {
            cb.onTerminado("Ronda completada: " + enviados + " saludos");
            return;
        }

        AccessibilityNodeInfo root = service.getRootInActiveWindow();
        if (root == null) { cb.onTerminado("Sin ventana"); return; }

        try {
            List<AccessibilityNodeInfo> listas = root.findAccessibilityNodeInfosByViewId(Config.LAYLA_PKG + ":id/" + Config.ID_RECYCLE_HOME);
            AccessibilityNodeInfo lista = (listas != null && !listas.isEmpty()) ? listas.get(0) : null;

            if (lista == null) { cb.onTerminado("No estoy en manitos"); return; }

            List<AccessibilityNodeInfo> manos = root.findAccessibilityNodeInfosByViewId(Config.LAYLA_PKG + ":id/" + Config.ID_IV_SAYHI);
            AccessibilityNodeInfo botonElegido = null;
            if (manos != null) {
                for (AccessibilityNodeInfo n : manos) {
                    if (n != null && n.isVisibleToUser()) {
                        botonElegido = n;
                        break;
                    }
                }
            }

            if (botonElegido != null) {
                // Hacemos clic en la mano
                tocarBoton(botonElegido);
                // Esperamos 3 segundos para que el botón cambie a chat y no entremos por error
                handler.postDelayed(() -> hacerScrollArriba(lista, cb, enviados + 1, true), 3000);
            } else {
                hacerScrollArriba(lista, cb, enviados, alMenosUno);
            }
        } catch (Exception e) {
            cb.onTerminado("Error: " + e.getMessage());
        } finally {
            NodeUtils.recycle(root);
        }
    }

    private void hacerScrollArriba(AccessibilityNodeInfo lista, Callback cb, int enviados, boolean alMenosUno) {
        try {
            Rect caja = new Rect();
            lista.getBoundsInScreen(caja);
            int x = caja.centerX();
            int yInicio = (int) (caja.bottom * 0.8);
            int yFin = (int) (caja.top * 0.2);

            Path path = new Path();
            path.moveTo(x, yInicio);
            path.lineTo(x, yFin);

            GestureDescription.StrokeDescription stroke = new GestureDescription.StrokeDescription(path, 0, 400);
            GestureDescription gesture = new GestureDescription.Builder().addStroke(stroke).build();
            service.dispatchGesture(gesture, null, null);

            handler.postDelayed(() -> ejecutarRonda(cb, enviados, alMenosUno || enviados > 0), 1500);
        } catch (Exception e) {
            cb.onTerminado("Error scroll: " + e.getMessage());
        }
    }

    private void tocarBoton(AccessibilityNodeInfo nodo) {
        if (nodo == null) return;
        if (nodo.isClickable() && nodo.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return;
        AccessibilityNodeInfo padre = nodo.getParent();
        if (padre != null && padre.isClickable() && padre.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return;
        
        Rect caja = new Rect();
        nodo.getBoundsInScreen(caja);
        if (caja.centerX() > 0 && caja.centerY() > 0) {
            hacerTap(caja.centerX(), caja.centerY());
        }
    }

    private void hacerTap(int x, int y) {
        Path path = new Path();
        path.moveTo(x, y);
        GestureDescription.StrokeDescription stroke = new GestureDescription.StrokeDescription(path, 0, 100);
        GestureDescription gesture = new GestureDescription.Builder().addStroke(stroke).build();
        service.dispatchGesture(gesture, null, null);
    }
}