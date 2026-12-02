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
            if (root == null) { r.diagnostico = "sin ventana activa"; return r; }
            if (!Config.LAYLA_PKG.equals(String.valueOf(root.getPackageName()))) {
                r.diagnostico = "la ventana activa no es Layla";
                return r;
            }

            // 1. Comprobamos primero qué IDs contenedores están visibles
            r.hayBotonSiguiente = tieneId(root, "ll_next_unread");
            
            if (tieneId(root, "recycleHome")) {
                // Si vemos recycleHome, estamos en la lista de usuarios/manitos
                r.tipo = PantallaTipo.BANDEJA_MANITOS;
            } else if (tieneId(root, "cl_msg_content")) {
                // Si vemos cl_msg_content, estamos en la lista de chats
                r.tipo = PantallaTipo.BANDEJA_MENSAJES;
            } else if (tieneId(root, "tv_nickname")) {
                // Si vemos tv_nickname (nombre en el header), estamos dentro de un chat
                r.tipo = PantallaTipo.CHAT;
                r.conversacion = chatReader.leerConversacion(root);
                r.nombre = chatReader.leerNombreUsuario(root);
            } else {
                r.tipo = PantallaTipo.DESCONOCIDA;
            }

            if (r.tipo != PantallaTipo.CHAT) {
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

    private boolean tieneId(AccessibilityNodeInfo root, String idCorto) {
        List<AccessibilityNodeInfo> l = root.findAccessibilityNodeInfosByViewId(Config.LAYLA_PKG + ":id/" + idCorto);
        try { 
            if (l == null || l.isEmpty()) return false;
            // Verificamos que al menos uno sea visible
            for (AccessibilityNodeInfo n : l) {
                if (n != null && n.isVisibleToUser()) return true;
            }
            return false;
        } finally { 
            NodeUtils.recycleAll(l); 
        }
    }
}