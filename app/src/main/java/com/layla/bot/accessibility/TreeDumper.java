package com.layla.bot.accessibility;

import android.graphics.Rect;
import android.util.Log;
import android.view.accessibility.AccessibilityNodeInfo;

/**
 * Vuelca el árbol de accesibilidad a Logcat y a un String.
 * Solo lectura: nunca hace performAction ni dispatchGesture.
 */
public final class TreeDumper {

    private static final String TAG = "LaylaTree";
    private static final int MAX_NIVEL = 30;

    private TreeDumper() {}

    public static String dump(AccessibilityNodeInfo root) {
        StringBuilder sb = new StringBuilder(16384);
        sb.append("=== DUMP ").append(System.currentTimeMillis()).append(" ===\n");
        recorrer(root, 0, sb);
        String s = sb.toString();
        int chunk = 3500;
        for (int i = 0; i < s.length(); i += chunk) {
            Log.i(TAG, s.substring(i, Math.min(s.length(), i + chunk)));
        }
        return s;
    }

    private static void recorrer(AccessibilityNodeInfo n, int nivel, StringBuilder sb) {
        if (n == null || nivel > MAX_NIVEL) return;
        StringBuilder linea = new StringBuilder();
        for (int i = 0; i < nivel; i++) linea.append("  ");

        linea.append("id=").append(String.valueOf(n.getViewIdResourceName()))
             .append(" cls=").append(String.valueOf(n.getClassName()))
             .append(" clk=").append(n.isClickable())
             .append(" vis=").append(n.isVisibleToUser());

        CharSequence txt = n.getText();
        if (txt != null && txt.length() > 0) {
            String t = txt.toString().replace('\n', ' ');
            if (t.length() > 60) t = t.substring(0, 60) + "…";
            linea.append(" txt=\"").append(t).append("\"");
        }
        CharSequence cd = n.getContentDescription();
        if (cd != null && cd.length() > 0) {
            String d = cd.toString().replace('\n', ' ');
            if (d.length() > 60) d = d.substring(0, 60) + "…";
            linea.append(" cd=\"").append(d).append("\"");
        }
        Rect r = new Rect();
        n.getBoundsInScreen(r);
        linea.append(" bounds=[").append(r.left).append(",").append(r.top)
             .append(",").append(r.right).append(",").append(r.bottom).append("]");
        sb.append(linea).append('\n');

        int hijos = n.getChildCount();
        for (int i = 0; i < hijos; i++) {
            AccessibilityNodeInfo c = null;
            try {
                c = n.getChild(i);
                recorrer(c, nivel + 1, sb);
            } finally {
                NodeUtils.recycle(c);
            }
        }
    }
}