package com.layla.bot;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import com.layla.bot.accessibility.Config;
import com.layla.bot.accessibility.NodeUtils;
import com.layla.bot.accessibility.TreeDumper;
import com.layla.bot.data.SecurePrefs;
import com.layla.bot.service.BotController;
import com.layla.bot.service.BotStatusStore;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Servicio de accesibilidad. Toda la lógica del bot vive en BotController
 * (lee pantalla -> AutoResponder decide -> se ejecuta). Aquí solo se conecta
 * y se desconecta, y se conserva el modo espía (volcado del árbol de Layla).
 */
public class LaylaAccessibilityService extends AccessibilityService {
    private static final String TAG = "LaylaBot";
    private static final long TICK_ESPIA_MS = 2000;

    private static LaylaAccessibilityService instance;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;
    private BotStatusStore store;
    private BotController controlador;

    // Bucle propio SOLO del modo espía
    private final Runnable tickEspia = new Runnable() {
        @Override
        public void run() {
            try {
                volcarLayla();
            } catch (Exception e) {
                Log.e(TAG, "Error en modo espía", e);
            } finally {
                if (prefs != null && prefs.getBoolean(Config.K_MODO_ESPIA, false)) {
                    handler.postDelayed(this, TICK_ESPIA_MS);
                }
            }
        }
    };

    private final SharedPreferences.OnSharedPreferenceChangeListener alCambiarPrefs =
            (sp, clave) -> {
                if (Config.K_MODO_ESPIA.equals(clave)) {
                    if (sp.getBoolean(Config.K_MODO_ESPIA, false)) arrancarEspia();
                    else pararEspia();
                }
            };

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        try {
            instance = this;
            prefs = SecurePrefs.get(this);
            prefs.registerOnSharedPreferenceChangeListener(alCambiarPrefs);

            store = BotStatusStore.get();
            store.mutar(b -> b.errorBurbuja(""));
            store.mutar(b -> b
                    .serviceActive(true)
                    .estado("Servicio conectado. Abre Layla.")
                    .diagnostico("controlador iniciado"));

            if (controlador != null) controlador.detener(); // por si el sistema reconecta el servicio
            controlador = new BotController(this);
            controlador.iniciar();

            if (prefs.getBoolean(Config.K_MODO_ESPIA, false)) arrancarEspia();

            Log.d(TAG, "onServiceConnected completado");
        } catch (Exception e) {
            String error = "onServiceConnected: " + e.getClass().getSimpleName() + ": " + e.getMessage();
            Log.e(TAG, error, e);
            if (store != null) store.mutar(b -> b.errorBurbuja(error));
        }
    }

    @Override
    public boolean onUnbind(Intent intent) {
        pararEspia();
        if (controlador != null) {
            controlador.detener();
            controlador = null;
        }
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        pararEspia();
        if (controlador != null) {
            controlador.detener();
            controlador = null;
        }
        if (prefs != null) prefs.unregisterOnSharedPreferenceChangeListener(alCambiarPrefs);
        if (store != null) store.mutar(b -> b.serviceActive(false).estado("Servicio desconectado."));
        instance = null;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (controlador != null) controlador.alEvento(event);
    }

    @Override
    public void onInterrupt() {}

    public static String informe() {
        if (instance == null || instance.store == null) return "Servicio no conectado aún.";
        com.layla.bot.domain.BotStatus s = instance.store.actual();
        return "ESTADO: " + s.estado + "\nDIAGNÓSTICO: " + s.diagnostico;
    }

    public static void reiniciarAutoResponder() {
        if (instance != null && instance.controlador != null) instance.controlador.reiniciar();
    }

    // ---- Modo espía ----

    private void arrancarEspia() {
        handler.removeCallbacks(tickEspia);
        handler.post(tickEspia);
    }

    private void pararEspia() {
        handler.removeCallbacks(tickEspia);
    }

    private void volcarLayla() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) {
            diagnostico("espía · sin ventana activa");
            return;
        }
        try {
            String pkg = String.valueOf(root.getPackageName());
            if (Config.LAYLA_PKG.equals(pkg)) {
                String dump = TreeDumper.dump(root);
                guardarDumpEnArchivo(dump);
                diagnostico("espía · volcado Layla (" + dump.length() + " chars)");
            } else {
                diagnostico("espía · ignorado pkg=" + pkg);
            }
        } finally {
            NodeUtils.recycle(root);
        }
    }

    private void diagnostico(String detalle) {
        if (store == null) return;
        String hora = new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date());
        store.mutar(b -> b.diagnostico("tick · " + detalle + " · " + hora));
    }

    // ---- Modo espía: persistencia del volcado ----

    private void guardarDumpEnArchivo(String dump) {
        try {
            File f = new File(getFilesDir(), Config.ARCHIVO_DUMP);
            FileOutputStream fos = new FileOutputStream(f, true);
            fos.write(dump.getBytes("UTF-8"));
            fos.write("\n".getBytes("UTF-8"));
            fos.close();

            if (f.length() > Config.MAX_BYTES_DUMP) {
                byte[] all = new byte[(int) f.length()];
                FileInputStream fis = new FileInputStream(f);
                int leidos = fis.read(all);
                fis.close();
                if (leidos > 0) {
                    int desde = leidos / 2;
                    FileOutputStream fos2 = new FileOutputStream(f, false);
                    fos2.write(all, desde, leidos - desde);
                    fos2.close();
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "No pude guardar dump", e);
        }
    }

    /** Devuelve el contenido actual del archivo de volcado (para compartir). */
    public static String leerDump(android.content.Context ctx) {
        try {
            File f = new File(ctx.getFilesDir(), Config.ARCHIVO_DUMP);
            if (!f.exists()) return "";
            byte[] buf = new byte[(int) f.length()];
            FileInputStream fis = new FileInputStream(f);
            int n = fis.read(buf);
            fis.close();
            return new String(buf, 0, n, "UTF-8");
        } catch (Exception e) {
            return "ERROR leyendo dump: " + e.getMessage();
        }
    }

    /** Borra el archivo de volcado (para empezar limpio). */
    public static void limpiarDump(android.content.Context ctx) {
        try {
            File f = new File(ctx.getFilesDir(), Config.ARCHIVO_DUMP);
            if (f.exists()) f.delete();
        } catch (Exception ignored) {}
    }
}