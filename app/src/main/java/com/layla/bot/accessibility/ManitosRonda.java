package com.layla.bot.accessibility;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Handler;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Ronda de manitos: toca el botón de saludo (iv_sayhi) de varios usuarios de la lista.
 * Lee la pantalla en cada paso:
 *  - si ya no está en la lista de manitos (se abrió un chat o ventana), pulsa "atrás";
 *  - si no ve manitos nuevas, desplaza la lista;
 *  - no repite al mismo usuario dentro de la ronda.
 */
public class ManitosRonda {
    public interface Fin { void alTerminar(boolean alMenosUna, String motivo); }

    private static final int MAX_SCROLLS_SIN_NUEVOS = 3;
    private static final int MAX_ATRAS = 3;
    private static final int MAX_SIN_VENTANA = 5;
    private static final long ESPERA_SCROLL_MS = 1200;
    private static final long ESPERA_REINTENTO_MS = 1000;
    private static final long ESPERA_ATRAS_MS = 1500;

    private final AccessibilityService service;
    private final Handler handler;
    private final int objetivo;
    private final long esperaEntreMs;
    private final Set<String> yaTocados = new HashSet<>();
    // Posiciones tocadas desde el último scroll: tras el saludo Layla cambia ese icono por uno
    // que abre el chat; tocar de nuevo el mismo sitio metería al bot en el chat.
    private final List<Rect> posicionesTocadas = new ArrayList<>();

    private Fin fin;
    private boolean terminada = false;
    private int tocadas = 0;
    private int pasos = 0;
    private int scrollsSinNuevos = 0;
    private int atrasPulsados = 0;
    private int sinVentana = 0;
    private int clicksFallidos = 0;

    public ManitosRonda(AccessibilityService service, Handler handler, int objetivo, long esperaEntreMs) {
        this.service = service;
        this.handler = handler;
        this.objetivo = objetivo;
        this.esperaEntreMs = esperaEntreMs;
    }

    public void ejecutar(Fin fin) {
        this.fin = fin;
        handler.post(this::paso);
    }

    private void paso() {
        if (terminada) return;
        try {
            pasoInterno();
        } catch (Exception e) {
            terminar("error: " + e.getClass().getSimpleName() + " " + e.getMessage());
        }
    }

    private void pasoInterno() {
        if (tocadas >= objetivo) { terminar("ronda completa"); return; }
        if (++pasos > objetivo * 4 + 12) { terminar("demasiados pasos"); return; }

        AccessibilityNodeInfo root = service.getRootInActiveWindow();
        if (root == null) {
            if (++sinVentana > MAX_SIN_VENTANA) terminar("sin ventana activa");
            else handler.postDelayed(this::paso, ESPERA_REINTENTO_MS);
            return;
        }
        sinVentana = 0;

        List<AccessibilityNodeInfo> listas = null;
        List<AccessibilityNodeInfo> manos = null;
        try {
            if (!Config.LAYLA_PKG.equals(String.valueOf(root.getPackageName()))) {
                terminar("la ventana no es Layla");
                return;
            }

            listas = root.findAccessibilityNodeInfosByViewId(Config.LAYLA_PKG + ":id/" + Config.ID_RECYCLE_HOME);
            AccessibilityNodeInfo lista = primeroVisible(listas);
            if (lista == null) {
                // Tras un saludo se pudo abrir un chat o una ventana: volver y seguir
                if (atrasPulsados >= MAX_ATRAS) { terminar("no estoy en la lista de manitos"); return; }
                atrasPulsados++;
                service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK);
                handler.postDelayed(this::paso, ESPERA_ATRAS_MS);
                return;
            }
            Rect cajaLista = new Rect();
            lista.getBoundsInScreen(cajaLista);

            manos = root.findAccessibilityNodeInfosByViewId(Config.LAYLA_PKG + ":id/" + Config.ID_IV_SAYHI);
            AccessibilityNodeInfo elegida = null;
            String firma = null;
            if (manos != null) {
                for (AccessibilityNodeInfo n : manos) {
                    if (n == null || !n.isVisibleToUser() || !n.isEnabled()) continue;
                    Rect r = new Rect();
                    n.getBoundsInScreen(r);
                    if (!cajaLista.contains(r)) continue; // cortada por la barra inferior o el borde
                    if (yaTocadaPosicion(r)) continue; // mismo sitio: el icono ya cambió a "abrir chat"
                    String f = firmaFila(n, r);
                    if (yaTocados.contains(f)) continue;
                    elegida = n;
                    firma = f;
                    break;
                }
            }

            if (elegida != null) {
                yaTocados.add(firma);
                Rect cajaTocada = new Rect();
                elegida.getBoundsInScreen(cajaTocada);
                posicionesTocadas.add(cajaTocada);
                scrollsSinNuevos = 0;
                atrasPulsados = 0;
                if (clickear(elegida)) {
                    tocadas++;
                } else if (++clicksFallidos >= 3 && tocadas == 0) {
                    terminar("los botones de saludo no aceptaron el toque");
                    return;
                }
                handler.postDelayed(this::paso, esperaEntreMs);
                return;
            }

            // Nada nuevo a la vista: desplazar la lista
            if (scrollsSinNuevos >= MAX_SCROLLS_SIN_NUEVOS) {
                terminar(tocadas > 0 ? "no hay más manitos nuevas" : "no vi botones iv_sayhi nuevos");
                return;
            }
            scrollsSinNuevos++;
            posicionesTocadas.clear(); // al desplazar, las posiciones ya no valen
            lista.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD);
            handler.postDelayed(this::paso, ESPERA_SCROLL_MS);
        } finally {
            NodeUtils.recycleAll(manos);
            NodeUtils.recycleAll(listas);
            NodeUtils.recycle(root);
        }
    }

    /** true si el botón está en (casi) el mismo sitio que uno ya tocado desde el último scroll. */
    private boolean yaTocadaPosicion(Rect r) {
        for (Rect t : posicionesTocadas) {
            if (Math.abs(t.centerX() - r.centerX()) < 12 && Math.abs(t.centerY() - r.centerY()) < 12) return true;
        }
        return false;
    }

    private AccessibilityNodeInfo primeroVisible(List<AccessibilityNodeInfo> l) {
        if (l == null) return null;
        for (AccessibilityNodeInfo n : l) {
            if (n != null && n.isVisibleToUser()) return n;
        }
        return null;
    }

    /** Click sobre el botón o su primer ancestro clicable; si no se puede, toque por gesto. */
    private boolean clickear(AccessibilityNodeInfo mano) {
        Rect caja = new Rect();
        mano.getBoundsInScreen(caja);

        boolean ok = false;
        AccessibilityNodeInfo actual = mano;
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
        if (ok) return true;

        // Último recurso: gesto en el centro del botón
        int x = caja.centerX();
        int y = caja.centerY();
        if (x <= 0 || y <= 0) return false;
        Path path = new Path();
        path.moveTo(x, y);
        GestureDescription g = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path, 0, 100))
                .build();
        return service.dispatchGesture(g, null, null);
    }

    /** Identifica la fila por el primer texto que aparece en ella (el nombre del usuario). */
    private String firmaFila(AccessibilityNodeInfo mano, Rect caja) {
        String texto = null;
        AccessibilityNodeInfo nodo = mano.getParent();
        for (int i = 0; i < 5 && nodo != null && texto == null; i++) {
            texto = primerTexto(nodo, 0);
            if (texto == null) {
                AccessibilityNodeInfo padre = nodo.getParent();
                NodeUtils.recycle(nodo);
                nodo = padre;
            }
        }
        if (nodo != null) NodeUtils.recycle(nodo);
        return texto != null ? texto : "y" + caja.top;
    }

    private String primerTexto(AccessibilityNodeInfo nodo, int profundidad) {
        if (nodo == null || profundidad > 4) return null;
        CharSequence t = nodo.getText();
        if (t != null && t.toString().trim().length() > 0) return t.toString().trim();
        for (int i = 0; i < nodo.getChildCount(); i++) {
            AccessibilityNodeInfo hijo = nodo.getChild(i);
            if (hijo == null) continue;
            try {
                String r = primerTexto(hijo, profundidad + 1);
                if (r != null) return r;
            } finally {
                NodeUtils.recycle(hijo);
            }
        }
        return null;
    }

    private void terminar(String motivo) {
        if (terminada) return;
        terminada = true;
        if (fin != null) fin.alTerminar(tocadas > 0, tocadas + "/" + objetivo + " manitos · " + motivo);
    }
}
