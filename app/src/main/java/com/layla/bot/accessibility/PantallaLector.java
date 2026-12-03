package com.layla.bot.accessibility;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityNodeInfo;
import com.layla.bot.domain.PantallaTipo;
import java.util.List;

public class PantallaLector {
    public static final class Lectura {
        public boolean leido = false;
        public String diagnostico;
        public String conversacion;
        public String nombre = "";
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
            if (root == null) { r.diagnostico = "sin ventana"; return r; }
            if (!Config.LAYLA_PKG.equals(String.valueOf(root.getPackageName()))) {
                r.diagnostico = "no es Layla"; return r;
            }

            // 1. Verificamos si hay barra inferior (indica que estamos en una pantalla principal)
            boolean hayBarraInferior = tieneId(root, Config.ID_BOTTOM_NAV_CONTAINER);

            if (hayBarraInferior) {
                // Si hay barra inferior, miramos qué lista está visible
                if (tieneId(root, Config.ID_RECYCLE_HOME)) {
                    r.tipo = PantallaTipo.BANDEJA_MANITOS;
                } else {
                    r.tipo = PantallaTipo.BANDEJA_MENSAJES;
                }
                r.hayBotonSiguiente = tieneId(root, Config.ID_LL_NEXT_UNREAD);
            } 
            // 2. Si no hay barra inferior, es un chat (o pantalla desconocida)
            else if (tieneId(root, "et_msg") || tieneId(root, "tv_nickname")) {
                r.tipo = PantallaTipo.CHAT;
                r.conversacion = chatReader.leerConversacion(root);
                r.nombre = chatReader.leerNombreUsuario(root);
                r.hayBotonSiguiente = tieneId(root, Config.ID_LL_NEXT_UNREAD);
            } 
            else {
                r.tipo = PantallaTipo.DESCONOCIDA;
            }

            r.leido = true;
        } catch (Exception e) {
            r.error = String.valueOf(e);
        } finally {
            NodeUtils.recycle(root);
        }
        return r;
    }

    private boolean tieneId(AccessibilityNodeInfo root, String idCorto) {
        List<AccessibilityNodeInfo> l = root.findAccessibilityNodeInfosByViewId(Config.LAYLA_PKG + ":id/" + idCorto);
        try {
            if (l == null || l.isEmpty()) return false;
            for (AccessibilityNodeInfo n : l) {
                if (n != null && n.isVisibleToUser()) return true;
            }
            return false;
        } finally {
            NodeUtils.recycleAll(l);
        }
    }
}