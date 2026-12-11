package com.layla.bot;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.content.Intent;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;

import com.layla.bot.data.DumpRepository;
import com.layla.bot.domain.BotStatus;
import com.layla.bot.service.BotController;
import com.layla.bot.service.BotStatusStore;
import com.layla.bot.service.EspiaController;

/**
 * Servicio de accesibilidad. Solo conecta/desconecta:
 *  - BotController: lógica del bot.
 *  - EspiaController: modo espía (volcado del árbol de Layla).
 */
public class LaylaAccessibilityService extends AccessibilityService {

    private static final String TAG = "LaylaBot";

    private static volatile LaylaAccessibilityService instance;

    private BotStatusStore store;
    private BotController controlador;
    private EspiaController espia;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        try {
            liberarControladores(); // por si el sistema reconecta el servicio
            instance = this;

            store = BotStatusStore.get();
            store.mutar(b -> b
                    .errorBurbuja("")
                    .serviceActive(true)
                    .estado("Servicio conectado. Abre Layla.")
                    .diagnostico("controlador iniciado"));

            controlador = new BotController(this);
            controlador.iniciar();

            espia = new EspiaController(this, store);
            espia.iniciar();

            Log.d(TAG, "onServiceConnected completado");
        } catch (Exception e) {
            final String error = "onServiceConnected: " + e.getClass().getSimpleName() + ": " + e.getMessage();
            Log.e(TAG, error, e);
            if (store != null) store.mutar(b -> b.errorBurbuja(error));
        }
    }

    @Override
    public boolean onUnbind(Intent intent) {
        desconectar();
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        desconectar();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        BotController c = controlador;
        if (c != null) c.alEvento(event);
    }

    @Override
    public void onInterrupt() {}

    private void desconectar() {
        liberarControladores();
        if (store != null) {
            store.mutar(b -> b.serviceActive(false).estado("Servicio desconectado."));
        }
        if (instance == this) instance = null;
    }

    private void liberarControladores() {
        if (espia != null) {
            espia.detener();
            espia = null;
        }
        if (controlador != null) {
            controlador.detener();
            controlador = null;
        }
    }

    // ------------------------------------------------------------------
    // API estática de compatibilidad (otros archivos la usan hoy).
    // ------------------------------------------------------------------

    public static String informe() {
        LaylaAccessibilityService s = instance;
        if (s == null || s.store == null) return "Servicio no conectado aún.";
        BotStatus st = s.store.actual();
        return "ESTADO: " + st.estado + "\nDIAGNÓSTICO: " + st.diagnostico;
    }

    public static void reiniciarAutoResponder() {
        LaylaAccessibilityService s = instance;
        if (s != null && s.controlador != null) s.controlador.reiniciar();
    }

    /** @deprecated Usa {@link DumpRepository#leer()} (en un hilo de fondo). */
    @Deprecated
    public static String leerDump(Context ctx) {
        return new DumpRepository(ctx).leer();
    }

    /** @deprecated Usa {@link DumpRepository#limpiar()}. */
    @Deprecated
    public static void limpiarDump(Context ctx) {
        new DumpRepository(ctx).limpiar();
    }
}
