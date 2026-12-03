package com.layla.bot.accessibility;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Context;
import android.graphics.Path;
import android.os.Handler;
import android.util.Log;
import android.widget.Toast;

public class ManitosController {
    private final AccessibilityService service;
    private final Handler handler;

    public interface Callback { void onTerminado(String resultado); }

    public ManitosController(AccessibilityService service, Handler handler) {
        this.service = service;
        this.handler = handler;
    }

    public void irATabDescubrir(Callback cb) {
        // Toast para avisar que va a tocar la casita
        handler.post(() -> Toast.makeText(service, "Bot: Tocando la Casita", Toast.LENGTH_SHORT).show());
        // Coordenadas exactas para pantalla de 720x1600 (donde está la casita)
        hacerTap(100, 1440, "tab descubrir", cb); 
    }

    public void irATabMensajes(Callback cb) {
        handler.post(() -> Toast.makeText(service, "Bot: Tocando Mensajes", Toast.LENGTH_SHORT).show());
        // Coordenadas para el botón de mensajes (4to botón)
        hacerTap(500, 1440, "tab mensajes", cb);
    }

    public void lanzarRonda(Callback cb) {
        Log.i("LaylaBot", "Lanzando ronda de manitos...");
        ManitosRonda ronda = new ManitosRonda(service, handler, Config.MANITOS_POR_RONDA, Config.ESPERA_ENTRE_MANITOS_MS);
        ronda.ejecutar((alMenosUna, motivo) -> {
            cb.onTerminado(motivo);
        });
    }

    private void hacerTap(int x, int y, String tag, Callback cb) {
        handler.post(() -> {
            try {
                Path path = new Path();
                path.moveTo(x, y);
                GestureDescription.StrokeDescription stroke = new GestureDescription.StrokeDescription(path, 0, 100);
                GestureDescription gesture = new GestureDescription.Builder().addStroke(stroke).build();
                
                boolean ok = service.dispatchGesture(gesture, null, null);
                Log.i("LaylaBot", tag + " -> Tocando en X:" + x + " Y:" + y + " | Exito: " + ok);
                
                // Pausa para que Layla cambie de pantalla
                handler.postDelayed(() -> cb.onTerminado(ok ? tag + " OK" : tag + " falló"), 1500);
            } catch (Exception e) {
                Log.e("LaylaBot", "Error tap", e);
                cb.onTerminado("error: " + e.getMessage());
            }
        });
    }
}