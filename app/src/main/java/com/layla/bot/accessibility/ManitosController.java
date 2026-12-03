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
        // Calcula dinámicamente el 10% del ancho y el 95% del alto
        hacerTapPorcentaje(0.10f, 0.95f, cb); 
    }

    public void irATabMensajes(Callback cb) {
        // Calcula dinámicamente el 70% del ancho y el 95% del alto
        hacerTapPorcentaje(0.70f, 0.95f, cb);
    }

    private void hacerTapPorcentaje(float porcentajeX, float porcentajeY, Callback cb) {
        handler.post(() -> {
            try {
                // Obtenemos el tamaño real de la pantalla de tu teléfono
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