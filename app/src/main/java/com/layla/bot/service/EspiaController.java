package com.layla.bot.service;

import android.accessibilityservice.AccessibilityService;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.accessibility.AccessibilityNodeInfo;

import com.layla.bot.accessibility.Config;
import com.layla.bot.accessibility.NodeUtils;
import com.layla.bot.accessibility.TreeDumper;
import com.layla.bot.data.DumpRepository;
import com.layla.bot.data.SecurePrefs;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Modo espía: cada TICK_MS vuelca el árbol de accesibilidad de Layla.
 *  - Recorre el árbol en el hilo principal (obligatorio) pero escribe en disco en un hilo aparte.
 *  - No guarda volcados idénticos al anterior.
 *  - Solo publica el diagnóstico cuando cambia, para no redibujar la UI cada tick.
 */
public final class EspiaController {

    private static final String TAG = "EspiaController";
    private static final long TICK_MS = 2000;

    private final AccessibilityService servicio;
    private final BotStatusStore store;
    private final SharedPreferences prefs;
    private final DumpRepository dumps;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final SimpleDateFormat horaFmt = new SimpleDateFormat("HH:mm:ss", Locale.getDefault());

    private boolean corriendo;
    private Integer ultimoHash;
    private String ultimoDetalle = "";

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!corriendo) return;
            try {
                volcarLayla();
            } catch (Exception e) {
                Log.e(TAG, "Error en modo espía", e);
            } finally {
                if (corriendo) handler.postDelayed(this, TICK_MS);
            }
        }
    };

    private final SharedPreferences.OnSharedPreferenceChangeListener alCambiarPrefs =
            (sp, clave) -> {
                if (Config.K_MODO_ESPIA.equals(clave)) {
                    if (sp.getBoolean(Config.K_MODO_ESPIA, false)) arrancar();
                    else parar();
                }
            };

    public EspiaController(AccessibilityService servicio, BotStatusStore store) {
        this.servicio = servicio;
        this.store = store;
        this.prefs = SecurePrefs.get(servicio);
        this.dumps = new DumpRepository(servicio);
    }

    public void iniciar() {
        prefs.registerOnSharedPreferenceChangeListener(alCambiarPrefs);
        if (prefs.getBoolean(Config.K_MODO_ESPIA, false)) arrancar();
    }

    public void detener() {
        prefs.unregisterOnSharedPreferenceChangeListener(alCambiarPrefs);
        parar();
        io.shutdown();
    }

    // ------------------------------------------------------------------

    private void arrancar() {
        handler.removeCallbacks(tick);
        corriendo = true;
        handler.post(tick);
    }

    private void parar() {
        corriendo = false;
        handler.removeCallbacks(tick);
    }

    private void volcarLayla() {
        AccessibilityNodeInfo root = servicio.getRootInActiveWindow();
        if (root == null) {
            diagnostico("sin ventana activa");
            return;
        }
        try {
            CharSequence pkg = root.getPackageName();
            if (pkg == null || !Config.LAYLA_PKG.contentEquals(pkg)) {
                diagnostico("ignorado pkg=" + pkg);
                return;
            }

            String dump = TreeDumper.dump(root);
            int hash = dump.hashCode();
            if (ultimoHash != null && ultimoHash == hash) {
                diagnostico("sin cambios en Layla");
                return;
            }
            ultimoHash = hash;

            if (!io.isShutdown()) io.execute(() -> dumps.agregar(dump));
            diagnostico("volcado Layla (" + dump.length() + " chars)");
        } finally {
            NodeUtils.recycle(root);
        }
    }

    private void diagnostico(String detalle) {
        if (detalle.equals(ultimoDetalle)) return;
        ultimoDetalle = detalle;
        final String texto = "espía · " + detalle + " · " + horaFmt.format(new Date());
        store.mutar(b -> b.diagnostico("tick · " + texto));
    }
}
