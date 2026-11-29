package com.layla.bot.accessibility;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.List;

/**
 * Ejecuta una ronda de "tocar manitos" en la pantalla de Nuevo de Layla.
 *
 * Flujo:
 *  - Detectar carteles (sin monedas, error de red, banners).
 *  - Si hay cartel, cerrarlo o abortar según el tipo.
 *  - Si no, tocar la primera manito.
 *  - Repetir hasta agotar manitos o detectar bloqueo.
 *
 * Llama al callback al terminar, con true si se tocó al menos una manito.
 */
public class ManitosRonda {

    private static final String TAG = "ManitosRonda";

    public interface Callback {
        void onTerminada(boolean alMenosUnaTocada, String motivo);
    }

    private final AccessibilityService service;
    private final Handler handler;
    private final DetectorCarteles detector = new DetectorCarteles();
    private final int manitosPorRonda;
    private final long esperaEntreManitosMs;

    public ManitosRonda(AccessibilityService service, Handler handler,
                        int manitosPorRonda, long esperaEntreManitosMs) {
        this.service = service;
        this.handler = handler;
        this.manitosPorRonda = manitosPorRonda;
        this.esperaEntreManitosMs = esperaEntreManitosMs;
    }

    /**
     * Lanza una ronda de manitos. El callback se llama en el hilo principal.
     */
    public void ejecutar(Callback cb) {
        ejecutarRecursivo(0, false, cb);
    }

    private void ejecutarRecursivo(int tocadas, boolean alMenosUna, Callback cb) {
        if (tocadas >= manitosPorRonda) {
            cb.onTerminada(alMenosUna, "ronda completada: " + tocadas + " manitos");
            return;
        }

        handler.post(() -> {
            AccessibilityNodeInfo root = null;
            try {
                root = service.getRootInActiveWindow();
                if (root == null) {
                    cb.onTerminada(alMenosUna, "sin ventana activa");
                    return;
                }
                if (!Config.LAYLA_PKG.equals(String.valueOf(root.getPackageName()))) {
                    cb.onTerminada(alMenosUna, "la ventana no es Layla");
                    return;
                }

                // 1) Detectar carteles
                DetectorCarteles.Resultado cartel = detector.detectar(root);
                if (cartel.tipo != DetectorCarteles.Tipo.NINGUNO) {
                    if (cartel.tipo == DetectorCarteles.Tipo.SIN_MONEDAS) {
                        if (cartel.nodoCerrar != null) {
                            cartel.nodoCerrar.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                        }
                        cb.onTerminada(alMenosUna, "sin monedas: " + cartel.textoDetectado);
                        return;
                    }
                    if (cartel.tipo == DetectorCarteles.Tipo.ERROR_RED) {
                        cb.onTerminada(alMenosUna, "error de red: " + cartel.textoDetectado);
                        return;
                    }
                    if (cartel.tipo == DetectorCarteles.Tipo.BANNER) {
                        // Intentar cerrar y seguir
                        if (cartel.nodoCerrar != null) {
                            cartel.nodoCerrar.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                        }
                        // Reintentar tras 1s
                        handler.postDelayed(() -> ejecutarRecursivo(tocadas, alMenosUna, cb), 1000);
                        return;
                    }
                }

                // 2) ¿Hay manitos?
                boolean tocada = tocarPrimeraManito(root);
                if (!tocada) {
                    cb.onTerminada(alMenosUna, "no hay manitos visibles");
                    return;
                }

                // 3) Esperar y siguiente
                handler.postDelayed(
                        () -> ejecutarRecursivo(tocadas + 1, true, cb),
                        esperaEntreManitosMs);
            } catch (Exception e) {
                Log.e(TAG, "Error en ronda", e);
                cb.onTerminada(alMenosUna, "error: " + e.getMessage());
            } finally {
                NodeUtils.recycle(root);
            }
        });
    }

    /**
     * Toca la primera manito disponible.
     * Intenta ACTION_CLICK; si falla, dispatchGesture con tap en coordenadas.
     */
    private boolean tocarPrimeraManito(AccessibilityNodeInfo root) {
        List<AccessibilityNodeInfo> listas =
                root.findAccessibilityNodeInfosByViewId(Config.LAYLA_PKG + ":id/recycleHome");
        if (listas == null || listas.isEmpty()) return false;

        try {
            for (AccessibilityNodeInfo lista : listas) {
                if (lista == null) continue;
                int hijos = lista.getChildCount();
                for (int i = 0; i < hijos; i++) {
                    AccessibilityNodeInfo fila = null;
                    try {
                        fila = lista.getChild(i);
                        if (fila == null) continue;
                        if (!fila.isVisibleToUser()) continue;

                        // Buscar botón clickable dentro de la fila (la manito)
                        AccessibilityNodeInfo boton = buscarClickable(fila, 0);
                        if (boton != null) {
                            if (boton.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                                NodeUtils.recycle(boton);
                                return true;
                            }
                            // Fallback: tap por coordenadas
                            Rect r = new Rect();
                            boton.getBoundsInScreen(r);
                            NodeUtils.recycle(boton);
                            if (tapEn(r.centerX(), r.centerY())) {
                                return true;
                            }
                        }
                    } finally {
                        NodeUtils.recycle(fila);
                    }
                }
            }
            return false;
        } finally {
            NodeUtils.recycleAll(listas);
        }
    }

    /** Busca el primer nodo clickable dentro de un subárbol, hasta profundidad límite. */
    private AccessibilityNodeInfo buscarClickable(AccessibilityNodeInfo n, int nivel) {
        if (n == null || nivel > 6) return null;
        if (n.isClickable()) return n;
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo child = null;
            try {
                child = n.getChild(i);
                AccessibilityNodeInfo res = buscarClickable(child, nivel + 1);
                if (res != null) return res;
            } finally {
                // No reciclamos si lo devolvemos
            }
        }
        return null;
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