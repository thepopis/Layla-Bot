package com.layla.bot.accessibility;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Handler;
import android.util.Log;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.List;

public class ManitosRonda {
    public interface Callback {
        void onTerminada(boolean alMenosUnaTocada, String motivo);
    }

    private final AccessibilityService service;
    private final Handler handler;
    private final int manitosPorRonda;
    private final long esperaEntreManitosMs;

    public ManitosRonda(AccessibilityService service, Handler handler, int manitosPorRonda, long esperaEntreManitosMs) {
        this.service = service;
        this.handler = handler;
        this.manitosPorRonda = manitosPorRonda;
        this.esperaEntreManitosMs = esperaEntreManitosMs;
    }

    public void ejecutar(Callback cb) {
        ejecutarInterno(cb, 0, false);
    }

    private void ejecutarInterno(Callback cb, int enviados, boolean alMenosUno) {
        // Si ya enviamos los que queríamos, terminamos y avisamos
        if (enviados >= manitosPorRonda) {
            cb.onTerminada(alMenosUno, "Ronda completada: " + enviados + " saludos");
            return;
        }

        AccessibilityNodeInfo root = service.getRootInActiveWindow();
        if (root == null) {
            cb.onTerminada(alMenosUno, "Sin ventana activa");
            return;
        }

        try {
            // Buscamos la lista de manitos
            List<AccessibilityNodeInfo> listas = root.findAccessibilityNodeInfosByViewId(
                    Config.LAYLA_PKG + ":id/" + Config.ID_RECYCLE_HOME);
            AccessibilityNodeInfo lista = (listas != null && !listas.isEmpty()) ? listas.get(0) : null;

            if (lista == null) {
                cb.onTerminada(alMenosUno, "No estoy en la pantalla de manitos");
                return;
            }

            // Buscamos los botones de las manos
            List<AccessibilityNodeInfo> manos = root.findAccessibilityNodeInfosByViewId(
                    Config.LAYLA_PKG + ":id/" + Config.ID_IV_SAYHI);
            
            AccessibilityNodeInfo botonElegido = null;
            if (manos != null) {
                for (AccessibilityNodeInfo n : manos) {
                    if (n != null && n.isVisibleToUser()) {
                        botonElegido = n;
                        break; // Encontramos una mano visible
                    }
                }
            }

            if (botonElegido != null) {
                // ¡Hacemos el saludo!
                tocarBoton(botonElegido);
                
                // ESPERAMOS 2.5 SEGUNDOS ANTES DE HACER SCROLL O BUSCAR OTRA MANO
                // Esto da tiempo a que Layla cambie el botón a "Chat" y evita que entremos por error.
                handler.postDelayed(() -> {
                    hacerScrollArriba(lista, cb, enviados + 1, true);
                }, 2500);

            } else {
                // No hay manos visibles, hacemos scroll para buscar a más personas
                hacerScrollArriba(lista, cb, enviados, alMenosUno);
            }

        } catch (Exception e) {
            cb.onTerminada(alMenosUno, "Error: " + e.getMessage());
        } finally {
            NodeUtils.recycle(root);
        }
    }

    /** Hace un gesto de deslizar hacia arriba para ver más usuarios */
    private void hacerScrollArriba(AccessibilityNodeInfo lista, Callback cb, int enviados, boolean alMenosUno) {
        try {
            // Calculamos las coordenadas para deslizar desde abajo hacia arriba en el centro de la lista
            Rect caja = new Rect();
            lista.getBoundsInScreen(caja);
            int x = caja.centerX();
            int yInicio = (int) (caja.bottom * 0.8); // 80% de la altura de la lista
            int yFin = (int) (caja.top * 0.2);       // 20% de la altura de la lista

            Path path = new Path();
            path.moveTo(x, yInicio);
            path.lineTo(x, yFin); // Deslizar hacia arriba

            GestureDescription.StrokeDescription stroke = 
                    new GestureDescription.StrokeDescription(path, 0, 400); // 400ms de duración
            GestureDescription gesture = new GestureDescription.Builder().addStroke(stroke).build();

            service.dispatchGesture(gesture, null, null);

            // Después de hacer scroll, esperamos 1.5s a que carguen los nuevos usuarios y volvemos a empezar
            handler.postDelayed(() -> {
                ejecutarInterno(cb, enviados, alMenosUno || enviados > 0);
            }, 1500);

        } catch (Exception e) {
            cb.onTerminada(alMenosUno, "Error al hacer scroll: " + e.getMessage());
        }
    }

    private void tocarBoton(AccessibilityNodeInfo nodo) {
        if (nodo == null) return;
        // Intentar hacer clic en el botón directamente
        if (nodo.isClickable() && nodo.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            return;
        }
        // Si el botón no es clickable, tocar el padre
        AccessibilityNodeInfo padre = nodo.getParent();
        if (padre != null && padre.isClickable() && padre.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            return;
        }
        
        // Fallback: tocar por coordenadas exactas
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
}