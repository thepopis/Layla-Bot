package com.layla.bot;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;

import com.layla.bot.service.BotController;
import com.layla.bot.service.BotStatusStore;

public class LaylaAccessibilityService extends AccessibilityService {
    private static final String TAG = "LaylaBot";

    private static LaylaAccessibilityService instance;

    private BotController controller;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        try {
            if (controller != null) controller.detener();
            controller = new BotController(this);
            controller.iniciar();
            Log.d(TAG, "onServiceConnected completado");
        } catch (Exception e) {
            String error = "onServiceConnected: " + e.getClass().getSimpleName()
                    + ": " + e.getMessage();
            Log.e(TAG, error, e);
            BotStatusStore.get().mutar(b -> b.errorBurbuja(error));
        }
    }

    @Override
    public boolean onUnbind(Intent intent) {
        if (controller != null) controller.quitarBurbuja();
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (controller != null) controller.detener();
        controller = null;
        instance = null;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (controller != null) controller.alEvento(event);
    }

    @Override
    public void onInterrupt() {}

    public static String informe() {
        if (instance == null || instance.controller == null) return "Servicio no conectado aún.";
        return instance.controller.informe();
    }

    public static void reiniciarAutoResponder() {
        if (instance != null && instance.controller != null) {
            instance.controller.reiniciar();
        }
    }
}