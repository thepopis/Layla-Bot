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

    public void irATabDescubrir(Callback cb) {
        hacerTapPorcentaje(0.10f, 0.95f, cb);
    }

    public void irATabMensajes(Callback cb) {
        hacerTapPorcentaje(0.70f, 0.95f, cb);
    }

    // Este es el método que lanza la ronda de saludos
    public void lanzarRonda(Callback cb) {
        ejecutarRonda(cb, 0, false);
    }

    private void ejecutarRonda(Callback cb, int enviados, boolean alMenosUno) {
        if (enviados >= Config.MANITOS_POR_RONDA) {
            cb.onTerminado("Ronda completada: " + enviados + " saludos");
            return;
        }

        AccessibilityNodeInfo root = service.getRootInActiveWindow();
        if (root == null) {
            cb.onTerminado("Sin ventana activa");
            return;
        }

        try {
            List<AccessibilityNodeInfo> listas = root.findAccessibilityNodeInfosByViewId(
                    Config.LAYLA_PKG + ":id/" + Config.ID_RECYCLE_HOME);
            AccessibilityNodeInfo lista = (listas != null && !listas.isEmpty()) ? listas.get(0) : null;

            if (lista == null) {
                cb.onTerminado("No estoy en la pantalla de manitos");
                return;
            }

            List<AccessibilityNodeInfo> manos = root.findAccessibilityNodeInfosByViewId(
                    Config.LAYLA_PKG + ":id/" + Config.ID_IV_SAYHI);
            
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
                tocarBoton(botonElegido);
                // Esperamos 2.5s para que Layla cambie el botón a chat y no entremos por error
                handler.postDelayed(() -> hacerScrollArriba(lista, cb, enviados + 1, true), 2500);
            } else {
                // No hay manos visibles, hacemos scroll para buscar más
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

            GestureDescription.StrokeDescription stroke = 
                    new GestureDescription.StrokeDescription(path, 0, 400);
            GestureDescription gesture = new GestureDescription.Builder().addStroke(stroke).build();

            service.dispatchGesture(gesture, null, null);

            // Esperamos 1.5s a que carguen los nuevos usuarios y seguimos
            handler.postDelayed(() -> ejecutarRonda(cb, enviados, alMenosUno || enviados > 0), 1500);

        } catch (Exception e) {
            cb.onTerminado("Error al hacer scroll: " + e.getMessage());
        }
    }

    private void tocarBoton(AccessibilityNodeInfo nodo) {
        if (nodo == null) return;
        if (nodo.isClickable() && nodo.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            return;
        }
        AccessibilityNodeInfo padre = nodo.getParent();
        if (padre != null && padre.isClickable() && padre.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            return;
        }
        Rect caja = new Rect();
        nodo.getBoundsInScreen(caja);
        if (caja.centerX() > 0 && caja.centerY() > 0) {
            Path path = new Path();
            path.moveTo(caja.centerX(), caja.centerY());
            GestureDescription.StrokeDescription stroke = 
                    new GestureDescription.StrokeDescription(path, 0, 100);
            GestureDescription gesture = new GestureDescription.Builder().addStroke(stroke).build();
            service.dispatchGesture(gesture, null, null);
        }
    }

    private void hacerTapPorcentaje(float porcentajeX, float porcentajeY, Callback cb) {
        handler.post(() -> {
            try {
                android.util.DisplayMetrics metrics = service.getResources().getDisplayMetrics();
                int x = (int) (metrics.widthPixels * porcentajeX);
                int y = (int) (metrics.heightPixels * porcentajeY);
                Path path = new Path();
                path.moveTo(x, y);
                GestureDescription.StrokeDescription stroke = new GestureDescription.StrokeDescription(path, 0, 100);
                GestureDescription gesture = new GestureDescription.Builder().addStroke(stroke).build();
                service.dispatchGesture(gesture, null, null);
                handler.postDelayed(() -> cb.onTerminado("Tap OK"), 1500);
            } catch (Exception e) {
                cb.onTerminado("Error tap: " + e.getMessage());
            }
        });
    }
}