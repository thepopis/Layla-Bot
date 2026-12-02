package com.layla.bot.accessibility;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.os.Handler;
import android.util.DisplayMetrics;
import com.layla.bot.util.RadarBot; // <--- IMPORT CORREGIDO

public class ManitosController {
    private final AccessibilityService service;
    private final Handler handler;

    public interface Callback { void onTerminado(String resultado); }

    public ManitosController(AccessibilityService service, Handler handler) {
        this.service = service;
        this.handler = handler;
    }

    public void irATabDescubrir(Callback cb) { hacerTapFijo(0.1f, 0.95f, "tab descubrir (casita)", cb); }
    public void irATabMensajes(Callback cb) { hacerTapFijo(0.7f, 0.95f, "tab mensajes (chat)", cb); }

    public void lanzarRonda(Callback cb) {
        RadarBot.log(service, "Lanzando ronda de manitos...");
        ManitosRonda ronda = new ManitosRonda(service, handler, Config.MANITOS_POR_RONDA, Config.ESPERA_ENTRE_MANITOS_MS);
        ronda.ejecutar((alMenosUna, motivo) -> cb.onTerminado(motivo));
    }

    private void hacerTapFijo(float porcentajeX, float porcentajeY, String tag, Callback cb) {
        handler.post(() -> {
            try {
                DisplayMetrics metrics = service.getResources().getDisplayMetrics();
                int x = (int) (metrics.widthPixels * porcentajeX);
                int y = (int) (metrics.heightPixels * porcentajeY);

                RadarBot.log(service, tag + " -> Tocando en X:" + x + " Y:" + y);

                Path path = new Path();
                path.moveTo(x, y);
                GestureDescription.StrokeDescription stroke = new GestureDescription.StrokeDescription(path, 0, 100);
                GestureDescription gesture = new GestureDescription.Builder().addStroke(stroke).build();
                
                boolean ok = service.dispatchGesture(gesture, null, null);
                RadarBot.log(service, tag + " resultado del tap: " + ok);
                cb.onTerminado(ok ? tag + " OK" : tag + " falló");
            } catch (Exception e) {
                RadarBot.log(service, "Error tap: " + e.getMessage());
                cb.onTerminado("error: " + e.getMessage());
            }
        });
    }
}