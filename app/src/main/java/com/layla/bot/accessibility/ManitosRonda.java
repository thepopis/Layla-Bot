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

    /** Usuarios ya saludados, compartida entre rondas para no repetir el saludo. */
    public static class Memoria {
        private static final long CADUCA_MS = 6L * 60 * 60 * 1000;
        private static final int MAX_FILAS = 150;
        private final List<List<String>> filas = new ArrayList<>();
        private long desdeMs = System.currentTimeMillis();
        // Aspecto del botón antes y después de saludar, aprendido en marcha (el icono cambia al saludar)
        private final Set<String> sigsSinSaludar = new HashSet<>();
        private final Set<String> sigsSaludadas = new HashSet<>();

        synchronized void borrar() { filas.clear(); sigsSinSaludar.clear(); sigsSaludadas.clear(); desdeMs = System.currentTimeMillis(); }
        synchronized void verSinSaludar(String sig) { sigsSinSaludar.add(sig); }
        synchronized boolean aprenderSaludada(String sigAntes, String sigDespues) {
            if (sigAntes.equals(sigDespues) || sigsSinSaludar.contains(sigDespues)) return false;
            return sigsSaludadas.add(sigDespues);
        }
        synchronized boolean esSigSaludada(String sig) { return sigsSaludadas.contains(sig); }
        synchronized int sigsAprendidas() { return sigsSaludadas.size(); }

        public synchronized boolean vacia() { return filas.isEmpty(); }
        public synchronized int tamano() { return filas.size(); }

        private void caducar() {
            if (System.currentTimeMillis() - desdeMs > CADUCA_MS) { filas.clear(); desdeMs = System.currentTimeMillis(); }
        }

        /** Misma persona si coincide el primer texto (nombre) o al menos 2 textos no numéricos. */
        synchronized boolean yaSaludada(List<String> textos) {
            caducar();
            if (textos.isEmpty()) return false;
            for (List<String> f : filas) {
                if (f.get(0).equals(textos.get(0))) return true;
                int comunes = 0;
                for (String t : textos) if (esDistintivo(t) && f.contains(t)) comunes++;
                if (comunes >= 2) return true;
            }
            return false;
        }

        synchronized void anotar(List<String> textos) {
            if (textos.isEmpty()) return;
            filas.add(textos);
            while (filas.size() > MAX_FILAS) filas.remove(0);
        }

        private static boolean esDistintivo(String t) {
            return t.length() >= 3 && !t.matches("[\\d\\s.,:+\\-/%]+");
        }
    }

    private static final int MAX_SCROLLS_SIN_NUEVOS = 6;
    private static final int MAX_SUBIR = 8;
    private static final long ESPERA_RECARGA_MS = 3500;
    private static final int MAX_ATRAS = 3;
    private static final int MAX_SIN_VENTANA = 5;
    private static final long ESPERA_SCROLL_MS = 1200;
    private static final long ESPERA_REINTENTO_MS = 1000;
    private static final long ESPERA_ATRAS_MS = 1500;

    private final AccessibilityService service;
    private final Handler handler;
    private final int objetivo;
    private final long esperaEntreMs;
    private final Memoria memoria;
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
    private boolean preparada = false;
    private Rect pendientePos = null;      // botón tocado en el paso anterior, por comprobar si cambió su aspecto
    private String pendienteSig = null;
    private String recarga = "no";
    private int saltadasPorSig = 0, saltadasPorNombre = 0;
    private int cartelesCerrados = 0;
    private static final int MAX_CARTELES = 6;
    // Botones que cierran carteles de Layla dejando seguir (p. ej. "Activa el permiso de ubicación")
    private static final String[] BOTONES_CARTEL = { "Continúa enviando", "Continua enviando" };
    private int subidas = 0;

    // Memoria común a todas las rondas, aunque quien las cree no pase una propia
    private static final Memoria GLOBAL = new Memoria();
    public static void olvidarTodo() { GLOBAL.borrar(); }

    public ManitosRonda(AccessibilityService service, Handler handler, int objetivo, long esperaEntreMs) {
        this(service, handler, objetivo, esperaEntreMs, GLOBAL);
    }

    public ManitosRonda(AccessibilityService service, Handler handler, int objetivo, long esperaEntreMs, Memoria memoria) {
        this.memoria = memoria;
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
        if (++pasos > objetivo * 4 + 24) { terminar("demasiados pasos"); return; }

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

            // Cartel encima (permiso de ubicación...): pulsar "Continúa enviando" antes de seguir
            if (cerrarCartel(root)) {
                pasos--;
                if (++cartelesCerrados > MAX_CARTELES) { terminar("el cartel no se cierra"); return; }
                handler.postDelayed(this::paso, 1500);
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

            // Al llegar a la bandeja de saludos: volver arriba y recargar la lista (deslizar hacia abajo)
            if (!preparada) {
                pasos--; // la preparación no cuenta como paso de la ronda
                if (subidas < MAX_SUBIR && lista.performAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)) {
                    subidas++;
                    handler.postDelayed(this::paso, 700);
                    return;
                }
                preparada = true;
                recarga = "subí " + subidas + " + deslizar";
                deslizarAbajo(cajaLista);
                handler.postDelayed(this::paso, ESPERA_RECARGA_MS);
                return;
            }
            preparada = true;

            manos = root.findAccessibilityNodeInfosByViewId(Config.LAYLA_PKG + ":id/" + Config.ID_IV_SAYHI);

            // ¿Cambió el aspecto del botón que acabo de tocar? Entonces ese aspecto significa "ya saludado".
            if (pendientePos != null && manos != null) {
                for (AccessibilityNodeInfo n : manos) {
                    if (n == null) continue;
                    Rect r0 = new Rect();
                    n.getBoundsInScreen(r0);
                    if (Math.abs(r0.centerX() - pendientePos.centerX()) < 12
                            && Math.abs(r0.centerY() - pendientePos.centerY()) < 12) {
                        memoria.aprenderSaludada(pendienteSig, sigNodo(n));
                        break;
                    }
                }
            }
            pendientePos = null;
            AccessibilityNodeInfo elegida = null;
            List<String> firma = null;
            if (manos != null) {
                for (AccessibilityNodeInfo n : manos) {
                    if (n == null || !n.isVisibleToUser() || !n.isEnabled()) continue;
                    Rect r = new Rect();
                    n.getBoundsInScreen(r);
                    if (!cajaLista.contains(r)) continue; // cortada por la barra inferior o el borde
                    if (yaTocadaPosicion(r)) continue; // mismo sitio: el icono ya cambió a "abrir chat"
                    String sig = sigNodo(n);
                    if (memoria.esSigSaludada(sig)) { saltadasPorSig++; continue; } // icono de "ya saludado"
                    List<String> f = textosFila(n);
                    if (memoria.yaSaludada(f)) { saltadasPorNombre++; continue; }
                    memoria.verSinSaludar(sig);
                    elegida = n;
                    firma = f;
                    break;
                }
            }

            if (elegida != null) {
                memoria.anotar(firma);
                Rect cajaTocada = new Rect();
                elegida.getBoundsInScreen(cajaTocada);
                posicionesTocadas.add(cajaTocada);
                pendientePos = cajaTocada;
                pendienteSig = sigNodo(elegida);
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

    /** Si hay un cartel con el botón "Continúa enviando", lo pulsa. Devuelve true si lo pulsó. */
    private boolean cerrarCartel(AccessibilityNodeInfo root) {
        for (String texto : BOTONES_CARTEL) {
            List<AccessibilityNodeInfo> l = root.findAccessibilityNodeInfosByText(texto);
            try {
                if (l == null) continue;
                for (AccessibilityNodeInfo n : l) {
                    if (n == null || !n.isVisibleToUser()) continue;
                    if (clickear(n)) return true;
                }
            } finally {
                NodeUtils.recycleAll(l);
            }
        }
        return false;
    }

    /** Aspecto del botón (clase, descripción, estado y tamaño): cambia cuando Layla cambia el icono. */
    private String sigNodo(AccessibilityNodeInfo n) {
        Rect r = new Rect();
        n.getBoundsInScreen(r);
        return n.getClassName() + "|" + n.getContentDescription() + "|" + n.isSelected() + n.isChecked()
                + n.isClickable() + n.isFocusable() + n.isEnabled() + "|" + (r.right - r.left) + "x" + (r.bottom - r.top);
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

    /** Textos de la fila del usuario (nombre primero): se usan para reconocerlo en rondas posteriores. */
    private List<String> textosFila(AccessibilityNodeInfo mano) {
        List<String> textos = new ArrayList<>();
        AccessibilityNodeInfo nodo = mano.getParent();
        for (int i = 0; i < 5 && nodo != null && textos.isEmpty(); i++) {
            juntarTextos(nodo, 0, textos);
            if (textos.isEmpty()) {
                AccessibilityNodeInfo padre = nodo.getParent();
                NodeUtils.recycle(nodo);
                nodo = padre;
            }
        }
        if (nodo != null) NodeUtils.recycle(nodo);
        return textos;
    }

    private void juntarTextos(AccessibilityNodeInfo nodo, int profundidad, List<String> out) {
        if (nodo == null || profundidad > 4 || out.size() >= 8) return;
        CharSequence t = nodo.getText();
        if (t != null) {
            String x = t.toString().trim();
            if (x.length() > 0 && !out.contains(x)) out.add(x);
        }
        for (int i = 0; i < nodo.getChildCount(); i++) {
            AccessibilityNodeInfo hijo = nodo.getChild(i);
            if (hijo == null) continue;
            try {
                juntarTextos(hijo, profundidad + 1, out);
            } finally {
                NodeUtils.recycle(hijo);
            }
        }
    }

    /** Desliza hacia abajo sobre la lista, desde cerca de su borde superior: Layla la recarga por completo. */
    private void deslizarAbajo(Rect lista) {
        int x = lista.centerX();
        int y1 = lista.top + lista.height() / 8;
        int y2 = lista.top + (lista.height() * 7) / 8;
        Path path = new Path();
        path.moveTo(x, y1);
        path.lineTo(x, y2);
        GestureDescription g = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path, 0, 700))
                .build();
        boolean enviado = service.dispatchGesture(g, new AccessibilityService.GestureResultCallback() {
            @Override public void onCompleted(GestureDescription d) { recarga += " (gesto ok)"; }
            @Override public void onCancelled(GestureDescription d) { recarga += " (gesto cancelado)"; }
        }, null);
        if (!enviado) recarga += " (gesto rechazado)";
    }

    private void terminar(String motivo) {
        if (terminada) return;
        terminada = true;
        if (fin != null) fin.alTerminar(tocadas > 0, tocadas + "/" + objetivo + " manitos · " + motivo
                + " · [memoria=" + memoria.tamano() + " aspectos=" + memoria.sigsAprendidas()
                + " salto(aspecto/nombre)=" + saltadasPorSig + "/" + saltadasPorNombre + " recarga=" + recarga + " carteles=" + cartelesCerrados + "]");
    }
}
