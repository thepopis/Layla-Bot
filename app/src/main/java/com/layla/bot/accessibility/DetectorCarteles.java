package com.layla.bot.accessibility;

import android.view.accessibility.AccessibilityNodeInfo;

import java.util.List;

/**
 * Detecta carteles intermedios en la pantalla de Layla:
 * popups de "sin monedas", errores de red, banners publicitarios, etc.
 *
 * Devuelve un resultado con qué tipo de cartel es y qué hacer.
 */
public class DetectorCarteles {

    public enum Tipo {
        NINGUNO,
        SIN_MONEDAS,     // popup de recargar / diamantes insuficientes
        ERROR_RED,       // "sin conexión", "reintentar"
        BANNER,          // banner publicitario visible (ignorable, pero hay que no tocar manito debajo)
        POPUP_GENERICO   // cualquier diálogo en primer plano
    }

    public static final class Resultado {
        public final Tipo tipo;
        public final AccessibilityNodeInfo nodoCerrar; // botón X para cerrar, o null
        public final String textoDetectado;

        public Resultado(Tipo tipo, AccessibilityNodeInfo nodoCerrar, String textoDetectado) {
            this.tipo = tipo;
            this.nodoCerrar = nodoCerrar;
            this.textoDetectado = textoDetectado;
        }
    }

    /** Textos que indican "sin monedas". */
    private static final String[] TEXTOS_MONEDAS = {
            "recargar", "comprar", "diamantes insuficientes",
            "saldo insuficiente", "sin diamantes", "monedas insuficientes"
    };

    /** Textos que indican error de red. */
    private static final String[] TEXTOS_RED = {
            "sin conexión", "sin conexion", "error de red",
            "reintentar", "tiempo de espera", "vuelve a intentarlo",
            "conexión lenta", "conexion lenta"
    };

    public Resultado detectar(AccessibilityNodeInfo root) {
        if (root == null) return new Resultado(Tipo.NINGUNO, null, "");

        // 1) ¿Hay popup de sin monedas?
        Resultado r = buscarPorTextos(root, TEXTOS_MONEDAS, Tipo.SIN_MONEDAS);
        if (r != null) return r;

        // 2) ¿Hay error de red?
        r = buscarPorTextos(root, TEXTOS_RED, Tipo.ERROR_RED);
        if (r != null) return r;

        // 3) ¿Hay banner publicitario visible?
        String[] idsBanner = {"bannerLayout", "rechargeBanner", "thirdGuideWrapper", "cl_recharge_banner"};
        for (String id : idsBanner) {
            List<AccessibilityNodeInfo> nodos =
                    root.findAccessibilityNodeInfosByViewId(Config.LAYLA_PKG + ":id/" + id);
            if (nodos != null && !nodos.isEmpty()) {
                try {
                    for (AccessibilityNodeInfo n : nodos) {
                        if (n != null && n.isVisibleToUser()) {
                            // Buscar botón X para cerrar el banner
                            AccessibilityNodeInfo cerrar = buscarBotonCerrar(n);
                            return new Resultado(Tipo.BANNER, cerrar, id);
                        }
                    }
                } finally {
                    NodeUtils.recycleAll(nodos);
                }
            }
        }

        return new Resultado(Tipo.NINGUNO, null, "");
    }

    private Resultado buscarPorTextos(AccessibilityNodeInfo root, String[] textos, Tipo tipo) {
        for (String texto : textos) {
            List<AccessibilityNodeInfo> nodos = null;
            try {
                // No hay findAccessibilityNodeInfosByText en algunas versiones; lo hacemos manual
                nodos = buscarNodosConTexto(root, texto);
                if (nodos != null && !nodos.isEmpty()) {
                    AccessibilityNodeInfo primero = nodos.get(0);
                    AccessibilityNodeInfo cerrar = buscarBotonCerrar(raizDe(primero));
                    return new Resultado(tipo, cerrar, primero.getText() != null ? primero.getText().toString() : texto);
                }
            } finally {
                NodeUtils.recycleAll(nodos);
            }
        }
        return null;
    }

    /** Recorre el árbol buscando nodos cuyo texto contenga el texto buscado. */
    private List<AccessibilityNodeInfo> buscarNodosConTexto(AccessibilityNodeInfo n, String texto) {
        java.util.List<AccessibilityNodeInfo> out = new java.util.ArrayList<>();
        buscarNodosConTextoRec(n, texto.toLowerCase(), out);
        return out;
    }

    private void buscarNodosConTextoRec(AccessibilityNodeInfo n, String texto, java.util.List<AccessibilityNodeInfo> out) {
        if (n == null) return;
        CharSequence t = n.getText();
        if (t != null && t.toString().toLowerCase().contains(texto)) {
            out.add(n);
        }
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo child = null;
            try {
                child = n.getChild(i);
                buscarNodosConTextoRec(child, texto, out);
            } finally {
                if (child != null && !out.contains(child)) NodeUtils.recycle(child);
            }
        }
    }

    /** Busca un botón X o "cerrar" dentro de un contenedor. */
    private AccessibilityNodeInfo buscarBotonCerrar(AccessibilityNodeInfo contenedor) {
        if (contenedor == null) return null;
        // Buscar por ids conocidos de cerrar
        String[] idsCerrar = {"iv_recharge_banner_close", "iv_clear", "iv_close", "btn_close"};
        for (String id : idsCerrar) {
            List<AccessibilityNodeInfo> nodos =
                    contenedor.findAccessibilityNodeInfosByViewId(Config.LAYLA_PKG + ":id/" + id);
            if (nodos != null && !nodos.isEmpty()) {
                return nodos.get(0); // no reciclar: lo devolvemos para que el llamador lo use
            }
        }
        // Buscar por texto "cerrar" o "x"
        List<AccessibilityNodeInfo> porTexto = buscarNodosConTexto(contenedor, "cerrar");
        if (!porTexto.isEmpty()) return porTexto.get(0);
        return null;
    }

    private AccessibilityNodeInfo raizDe(AccessibilityNodeInfo n) {
        if (n == null) return null;
        AccessibilityNodeInfo actual = n;
        AccessibilityNodeInfo padre = actual.getParent();
        while (padre != null) {
            actual = padre;
            padre = actual.getParent();
        }
        return actual;
    }
}