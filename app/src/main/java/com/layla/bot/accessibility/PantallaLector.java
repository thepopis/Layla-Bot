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
            if (root == null) { r.diagnostico = "sin ventana"; return r; }
            if (!Config.LAYLA_PKG.equals(String.valueOf(root.getPackageName()))) {
                r.diagnostico = "no es Layla";
                return r;
            }

            // 1. Verificamos si estamos en la pantalla de MANITOS
            if (tieneId(root, "recycleHome")) {
                r.tipo = PantallaTipo.BANDEJA_MANITOS;
            } 
            // 2. Verificamos si estamos en la BANDEJA DE MENSAJES
            else if (tieneId(root, "cl_msg_content") || tieneId(root, "ll_next_unread")) {
                r.tipo = PantallaTipo.BANDEJA_MENSAJES;
                r.hayBotonSiguiente = tieneId(root, "ll_next_unread");
            } 
            // 3. Verificamos si estamos DENTRO DE UN CHAT (buscando la caja de texto)
            else if (tieneId(root, "et_msg") || tieneId(root, "tv_nickname")) {
                r.tipo = PantallaTipo.CHAT;
                r.conversacion = chatReader.leerConversacion(root);
                r.nombre = chatReader.leerNombreUsuario(root);
            } 
            // 4. Si no es ninguna, es que estamos en otra pantalla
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