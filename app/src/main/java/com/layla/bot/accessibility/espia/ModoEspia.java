package com.layla.bot.accessibility.espia;

import android.content.Context;
import android.util.Log;
import android.view.accessibility.AccessibilityNodeInfo;

import com.layla.bot.accessibility.Config;
import com.layla.bot.accessibility.NodeUtils;
import com.layla.bot.accessibility.TreeDumper;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;

/** Encapsula el volcado del árbol en modo espía. */
public final class ModoEspia {

    private static final String TAG = "LaylaEspia";

    private ModoEspia() {}

    public static void volcar(Context ctx, AccessibilityNodeInfo root) {
        if (root == null) return;
        try {
            String pkg = String.valueOf(root.getPackageName());
            if (!Config.LAYLA_PKG.equals(pkg)) return;
            String dump = TreeDumper.dump(root);
            guardar(ctx, dump);
        } finally {
            NodeUtils.recycle(root);
        }
    }

    private static void guardar(Context ctx, String dump) {
        try {
            File f = new File(ctx.getFilesDir(), Config.ARCHIVO_DUMP);
            FileOutputStream fos = new FileOutputStream(f, true);
            fos.write(dump.getBytes("UTF-8"));
            fos.write("\n".getBytes("UTF-8"));
            fos.close();
            if (f.length() > Config.MAX_BYTES_DUMP) {
                byte[] all = new byte[(int) f.length()];
                FileInputStream fis = new FileInputStream(f);
                int n = fis.read(all);
                fis.close();
                if (n > 0) {
                    int desde = n / 2;
                    FileOutputStream fos2 = new FileOutputStream(f, false);
                    fos2.write(all, desde, n - desde);
                    fos2.close();
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Error guardando dump", e);
        }
    }

    public static String leer(Context ctx) {
        try {
            File f = new File(ctx.getFilesDir(), Config.ARCHIVO_DUMP);
            if (!f.exists()) return "";
            byte[] buf = new byte[(int) f.length()];
            FileInputStream fis = new FileInputStream(f);
            int n = fis.read(buf);
            fis.close();
            return new String(buf, 0, n, "UTF-8");
        } catch (Exception e) {
            return "ERROR: " + e.getMessage();
        }
    }

    public static void limpiar(Context ctx) {
        try {
            File f = new File(ctx.getFilesDir(), Config.ARCHIVO_DUMP);
            if (f.exists()) f.delete();
        } catch (Exception ignored) {}
    }
}