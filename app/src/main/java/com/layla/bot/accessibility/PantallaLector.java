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

            // 1. Primero comprobamos el tipo de pantalla basándonos en IDs de contenedores
            r.hayBotonSiguiente = tieneId(root, "ll_next_unread");
            
            if (tieneId(root, "recycleHome")) {
                r.tipo = PantallaTipo.BANDEJA_MANITOS;
            } else if (r.hayBotonSiguiente || tieneId(root, "cl_msg_content")) {
                r.tipo = PantallaTipo.BANDEJA_MENSAJES;
            } else if (tieneId(root, "tv_nickname")) {
                // Estamos dentro de un chat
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
        try { return l != null && !l.isEmpty(); } finally { NodeUtils.recycleAll(l); }
    }
}