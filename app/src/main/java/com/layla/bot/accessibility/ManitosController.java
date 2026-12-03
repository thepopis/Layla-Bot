package com.layla.bot.accessibility;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.os.Handler;
import android.util.DisplayMetrics;

public class ManitosController {
    private final AccessibilityService service;
    private final Handler handler;

    public interface Callback { void onTerminado(String resultado); }

    public ManitosController(AccessibilityService service, Handler handler) {
        this.service = service;
        this.handler = handler;
    }

    public void irATabDescubrir(Callback cb) {
        hacerTapPorcentaje(0.10f, 0.95f, cb); 
    }

    public void irATabMensajes(Callback cb) {
        hacerTapPorcentaje(0.70f, 0.95f, cb);
    }

    // 🔥 ESTE ES EL MÉTODO QUE FALTABA
    public void lanzarRonda(Callback cb) {
        ManitosRonda ronda = new ManitosRonda(
                service, handler, 
                Config.MANITOS_POR_RONDA, 
                Config.ESPERA_ENTRE_MANITOS_MS);
        
        ronda.ejecutar((alMenosUna, motivo) -> {
            cb.onTerminado(motivo);
        });
    }

    private void hacerTapPorcentaje(float porcentajeX, float porcentajeY, Callback cb) {
        handler.post(() -> {
            try {
                DisplayMetrics metrics = service.getResources().getDisplayMetrics();
                int x = (int) (metrics.widthPixels * porcentajeX);
                int y = (int) (metrics.heightPixels * porcentajeY);

                Path path = new Path();
                path.moveTo(x, y);
                GestureDescription.StrokeDescription stroke = new GestureDescription.StrokeDescription(path, 0, 100);
                GestureDescription gesture = new GestureDescription.Builder().addStroke(stroke).build();
                
                service.dispatchGesture(gesture, null, null);
                
                // Le damos 2 segundos a Layla para cambiar de pantalla
                handler.postDelayed(() -> cb.onTerminado("Tap OK en " + x + "," + y), 2000);
            } catch (Exception e) {
                cb.onTerminado("Error tap: " + e.getMessage());
            }
        });
    }
}