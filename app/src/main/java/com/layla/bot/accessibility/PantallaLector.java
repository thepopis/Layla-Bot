package com.layla.bot.accessibility;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityNodeInfo;

/**
 * Lee la pantalla de Layla. Está pensado para llamarse desde un hilo
 * secundario: no toca estado ni UI, solo devuelve una Lectura.
 */
public class PantallaLector {

    /** Foto de lo que se leyó. */
    public static final class Lectura {
        public boolean leido = false;
        public String diagnostico;   // motivo si no se pudo leer
        public String conversacion;
        public String nombre = "";
        public String pantalla;      // estructura de la pantalla (solo si no hay chat abierto)
        public String error;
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
}