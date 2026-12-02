package com.layla.bot.accessibility;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.os.Handler;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.accessibility.AccessibilityNodeInfo;

public class ManitosController {

    private static final String TAG = "LaylaManitos";

    public interface Callback {
        void onTerminado(String resultado);
    }

    private final AccessibilityService service;
    private final Handler handler;

    public ManitosController(AccessibilityService service, Handler handler) {
        this.service = service;
        this.handler = handler;
    }

    public void irATabDescubrir(Callback cb) {
        // En la barra de 5 botones, la casita (manitos) es el botón 1 de 5
        // X = ancho_pantalla * (0.5 / 5)
        // Y = alto_pantalla - 80dp (cerca del borde inferior)
        hacerTapRelativo(0.1f, 0.95f, "tab descubrir", cb);
    }

    public void irATabMensajes(Callback cb) {
        // Los mensajes son el botón 4 de 5
        // X = ancho_pantalla * (3.5 / 5)
        hacerTapRelativo(0.7f, 0.95f, "tab mensajes", cb);
    }

    public void lanzarRonda(Callback cb) {
        ManitosRonda ronda = new ManitosRonda(
                service, handler,
                Config.MANITOS_POR_RONDA,
                Config.ESPERA_ENTRE_MANITOS_MS);
        ronda.ejecutar((alMenosUna, motivo) -> cb.onTerminado(motivo));
    }

    private void hacerTapRelativo(float porcentajeX, float porcentajeY, String tag, Callback cb) {
        handler.post(() -> {
            try {
                DisplayMetrics metrics = service.getResources().getDisplayMetrics();
                int x = (int) (metrics.widthPixels * porcentajeX);
                int y = (int) (metrics.heightPixels * porcentajeY);

                Path path = new Path();
                path.moveTo(x, y);
                GestureDescription.StrokeDescription stroke =
                        new GestureDescription.StrokeDescription(path, 0, 100);
                GestureDescription gesture = new GestureDescription.Builder()
                        .addStroke(stroke).build();
                
                boolean ok = service.dispatchGesture(gesture, null, null);
                Log.i(TAG, tag + " en " + x + "," + y + " -> " + ok);
                cb.onTerminado(ok ? tag + " OK" : tag + " falló");
            } catch (Exception e) {
                Log.e(TAG, "Error tap", e);
                cb.onTerminado("error tap: " + e.getMessage());
            }
        });
    }
}