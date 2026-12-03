package com.layla.bot.accessibility;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Handler;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class ManitosController {
    private final AccessibilityService service;
    private final Handler handler;
    
    // Memoria para no saludar dos veces al mismo usuario
    private final Set<String> yaTocados = new HashSet<>();
    private int scrollsSinNuevos = 0;

    public interface Callback { void onTerminado(String resultado); }

    public ManitosController(AccessibilityService service, Handler handler) {
        this.service = service;
        this.handler = handler;
    }

    public void irATabDescubrir(Callback cb) { tocarTabInferior(0, cb); }
    public void irATabMensajes(Callback cb) { tocarTabInferior(3, cb); }

    private void tocarTabInferior(int indice, Callback cb) {
        handler.post(() -> {
            try {
                AccessibilityNodeInfo root = service.getRootInActiveWindow();
                if (root == null) { cb.onTerminado("Sin ventana"); return; }

                List<AccessibilityNodeInfo> contenedores = root.findAccessibilityNodeInfosByViewId(
                        Config.LAYLA_PKG + ":id/" + Config.ID_BOTTOM_NAV_CONTAINER);
                
                if (contenedores == null || contenedores.isEmpty()) { cb.onTerminado("No barra"); return; }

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
                cb.onTerminado("No pude tocar tab");
            } catch (Exception e) { cb.onTerminado("Error: " + e.getMessage()); }
        });
    }

    public void lanzarRonda(Callback cb) {
        yaTocados.clear();
        scrollsSinNuevos = 0;
        ejecutarRonda(cb, 0, false);
    }

    private void ejecutarRonda(Callback cb, int enviados, boolean alMenosUno) {
        if (enviados >= Config.MANITOS_POR_RONDA) {
            cb.onTerminado("Ronda completada: " + enviados + " saludos");
            return;
        }
        
        if (scrollsSinNuevos >= 3) {
            cb.onTerminado("No hay más manitos nuevas en la lista");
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
            String firmaElegida = null;

            if (manos != null) {
                for (AccessibilityNodeInfo n : manos) {
                    if (n != null && n.isVisibleToUser()) {
                        String firma = obtenerFirma(n);
                        if (!yaTocados.contains(firma)) {
                            botonElegido = n;
                            firmaElegida = firma;
                            break;
                        }
                    }
                }
            }

            if (botonElegido != null) {
                yaTocados.add(firmaElegida);
                scrollsSinNuevos = 0; // Reiniciamos contador porque encontramos a alguien
                
                // Guardamos la posición exacta para no volver a tocar ahí si falla
                Rect caja = new Rect();
                botonElegido.getBoundsInScreen(caja);
                
                tocarBoton(botonElegido);
                
                // Esperamos 600ms (tiempo justo para que Layla cambie la manito a chat)
                handler.postDelayed(() -> {
                    // Verificamos si se abrió un chat (porque Layla fue muy rápido)
                    if (hayChatAbierto()) {
                        // Si se abrió, pulsamos Atrás INMEDIATAMENTE
                        service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK);
                        handler.postDelayed(() -> hacerScrollArriba(lista, cb, enviados + 1, true), 800);
                    } else {
                        // Si no se abrió, solo hacemos scroll
                        hacerScrollArriba(lista, cb, enviados + 1, true);
                    }
                }, 600);
            } else {
                scrollsSinNuevos++;
                hacerScrollArriba(lista, cb, enviados, alMenosUno);
            }
        } catch (Exception e) { cb.onTerminado("Error: " + e.getMessage()); }
        finally { NodeUtils.recycle(root); }
    }

    private String obtenerFirma(AccessibilityNodeInfo mano) {
        AccessibilityNodeInfo padre = mano.getParent();
        if (padre != null) {
            List<AccessibilityNodeInfo> nombres = padre.findAccessibilityNodeInfosByViewId(Config.LAYLA_PKG + ":id/tv_name");
            if (nombres != null && !nombres.isEmpty()) {
                CharSequence t = nombres.get(0).getText();
                if (t != null) return t.toString();
            }
        }
        Rect r = new Rect();
        mano.getBoundsInScreen(r);
        return "Y" + r.top;
    }

    private boolean hayChatAbierto() {
        AccessibilityNodeInfo root = service.getRootInActiveWindow();
        if (root == null) return false;
        List<AccessibilityNodeInfo> cajas = root.findAccessibilityNodeInfosByViewId(Config.LAYLA_PKG + ":id/et_msg");
        return cajas != null && !cajas.isEmpty();
    }

    private void hacerScrollArriba(AccessibilityNodeInfo lista, Callback cb, int enviados, boolean alMenosUno) {
        try {
            Rect caja = new Rect();
            lista.getBoundsInScreen(caja);
            int x = caja.centerX();
            int yInicio = (int) (caja.bottom * 0.7);
            int yFin = (int) (caja.top * 0.3);

            Path path = new Path();
            path.moveTo(x, yInicio);
            path.lineTo(x, yFin);

            GestureDescription.StrokeDescription stroke = new GestureDescription.StrokeDescription(path, 0, 400);
            GestureDescription gesture = new GestureDescription.Builder().addStroke(stroke).build();
            service.dispatchGesture(gesture, null, null);

            handler.postDelayed(() -> ejecutarRonda(cb, enviados, alMenosUno || enviados > 0), 1200);
        } catch (Exception e) { cb.onTerminado("Error scroll"); }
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