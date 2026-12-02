package com.layla.bot.accessibility.nav;

import android.view.accessibility.AccessibilityNodeInfo;

import com.layla.bot.accessibility.Config;
import com.layla.bot.accessibility.NodeUtils;

import java.util.List;

/** Solo lectura: detecta qué hay en pantalla. */
public class DetectorPantalla {

    public boolean estaEnBandejaManitos(AccessibilityNodeInfo root) {
        if (root == null) return false;
        List<AccessibilityNodeInfo> homes = null;
        try {
            homes = root.findAccessibilityNodeInfosByViewId(
                    Config.LAYLA_PKG + ":id/" + Config.ID_RECYCLE_HOME);
            if (homes == null || homes.isEmpty()) return false;
            for (AccessibilityNodeInfo h : homes) {
                if (h != null && h.isVisibleToUser() && h.getChildCount() > 0) return true;
            }
            return false;
        } finally {
            NodeUtils.recycleAll(homes);
        }
    }

    public boolean estaEnBandejaMensajes(AccessibilityNodeInfo root, boolean haySiguiente) {
        if (root == null) return false;
        if (haySiguiente) return true;
        List<AccessibilityNodeInfo> filas = null;
        try {
            filas = root.findAccessibilityNodeInfosByViewId(
                    Config.LAYLA_PKG + ":id/" + Config.ID_CL_MSG_CONTENT);
            return filas != null && !filas.isEmpty();
        } finally {
            NodeUtils.recycleAll(filas);
        }
    }

    public boolean hayBotonSiguienteChat(AccessibilityNodeInfo root) {
        if (root == null) return false;
        List<AccessibilityNodeInfo> nodos = null;
        try {
            nodos = root.findAccessibilityNodeInfosByViewId(
                    Config.LAYLA_PKG + ":id/" + Config.ID_LL_NEXT_UNREAD);
            return nodos != null && !nodos.isEmpty();
        } finally {
            NodeUtils.recycleAll(nodos);
        }
    }
}