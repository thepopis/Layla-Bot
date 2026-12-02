package com.layla.bot.accessibility;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.List;

/**
 * Lee la pantalla de Layla. Está pensado para llamarse desde un hilo
 * secundario: no toca estado ni UI, solo devuelve una Lectura.
 */
public class PantallaLector {

    /** Qué hay en pantalla ahora mismo. */
    public enum PantallaTipo {
        CHAT,               // chat abierto con mensajes
        BANDEJA_MENSAJES,   // lista de chats (con o sin ll_next_unread)
        BANDEJA_MANITOS,    // lista de usuarios con manito
        DESCONOCIDA
    }

    /** Foto de lo que se leyó. */
    public static final class Lectura {
        public boolean leido = false;
        public String diagnostico;
        public String conversacion;
        public String nombre = "";
        public String pantalla;
        public String error;
        public PantallaTipo tipo = PantallaTipo.DESCONOCIDA;
        public boolean hayBotonSiguiente = false;
    }

    private final AccessibilityService service;
    private final ChatReader chatReader;

    public PantallaLector(AccessibilityService service, ChatReader chatReader) {
        this.service = service;
        this.chatReader = chatReader;
    }

    public Lectura leer() {
        Lectura r = new Lectura();
        AccessibilityNodeInfo root = null;
        try {
            root = service.getRootInActiveWindow();
            if (root == null) {
                r.diagnostico = "sin ventana activa";
                return r;
            }
            if (!Config.LAYLA_PKG.equals(String.valueOf(root.getPackageName()))) {
                r.diagnostico = "la ventana activa no es Layla";
                return r;
            }
            r.conversacion = chatReader.leerConversacion(root);
            r.nombre = chatReader.leerNombreUsuario(root);
            r.hayBotonSiguiente = tieneBotonSiguiente(root);

            // Determinar tipo de pantalla
            if (r.conversacion != null && !r.conversacion.isEmpty()) {
                r.tipo = PantallaTipo.CHAT;
            } else if (tieneRecycleHome(root)) {
                r.tipo = PantallaTipo.BANDEJA_MANITOS;
            } else if (r.hayBotonSiguiente) {
                r.tipo = PantallaTipo.BANDEJA_MENSAJES;
            } else if (tieneListaChats(root)) {
                r.tipo = PantallaTipo.BANDEJA_MENSAJES;
            } else {
                r.tipo = PantallaTipo.DESCONOCIDA;
            }

            if (r.conversacion == null) {
                r.pantalla = chatReader.volcarPantalla(root);
            }
            r.leido = true;
        } catch (Exception e) {
            r.error = String.valueOf(e);
        } finally {
            NodeUtils.recycle(root);
        }
        return r;
    }

    private boolean tieneBotonSiguiente(AccessibilityNodeInfo root) {
        List<AccessibilityNodeInfo> l = root.findAccessibilityNodeInfosByViewId(
                Config.LAYLA_PKG + ":id/ll_next_unread");
        try {
            return l != null && !l.isEmpty();
        } finally {
            NodeUtils.recycleAll(l);
        }
    }

    private boolean tieneRecycleHome(AccessibilityNodeInfo root) {
        List<AccessibilityNodeInfo> l = root.findAccessibilityNodeInfosByViewId(
                Config.LAYLA_PKG + ":id/recycleHome");
        try {
            if (l == null || l.isEmpty()) return false;
            for (AccessibilityNodeInfo n : l) {
                if (n != null && n.isVisibleToUser() && n.getChildCount() > 0) return true;
            }
            return false;
        } finally {
            NodeUtils.recycleAll(l);
        }
    }

    private boolean tieneListaChats(AccessibilityNodeInfo root) {
        List<AccessibilityNodeInfo> l = root.findAccessibilityNodeInfosByViewId(
                Config.LAYLA_PKG + ":id/cl_msg_content");
        try {
            return l != null && !l.isEmpty();
        } finally {
            NodeUtils.recycleAll(l);
        }
    }
}