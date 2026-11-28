package com.layla.bot.ui;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;
import android.widget.Toast;

import com.layla.bot.MainActivity;
import com.layla.bot.data.SecurePrefs;

public class BubbleOverlay {

    private static final String TAG = "BubbleOverlay";
    private static final long PULSACION_LARGA_MS = 700;

    public interface OnToggleListener {
        void onToggle(boolean activo);
    }

    public interface OnErrorListener {
        void onError(String error);
    }

    private final Context context;
    private final SharedPreferences prefs;
    private final OnToggleListener listener;
    private final OnErrorListener errorListener;

    private WindowManager windowManager;
    private TextView burbuja;
    private WindowManager.LayoutParams params;

    public BubbleOverlay(Context context, SharedPreferences prefs,
                         OnToggleListener listener, OnErrorListener errorListener) {
        this.context = context;
        this.prefs = prefs;
        this.listener = listener;
        this.errorListener = errorListener;
    }

    public void crear() {
        if (burbuja != null) return;
        try {
            windowManager = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
            int tam = dp(54);

            burbuja = new TextView(context);
            burbuja.setGravity(Gravity.CENTER);
            burbuja.setTextColor(Color.WHITE);
            burbuja.setTextSize(12);
            burbuja.setTypeface(Typeface.DEFAULT_BOLD);
            burbuja.setContentDescription("Botón del bot de Evs");

            params = new WindowManager.LayoutParams(
                    tam, tam,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                    PixelFormat.TRANSLUCENT);
            params.gravity = Gravity.TOP | Gravity.START;
            DisplayMetrics dm = context.getResources().getDisplayMetrics();
            params.x = prefs.getInt(SecurePrefs.K_BUBBLE_X, dm.widthPixels - tam - dp(8));
            params.y = prefs.getInt(SecurePrefs.K_BUBBLE_Y, dm.heightPixels / 3);

            configurarTouch();
            windowManager.addView(burbuja, params);
            actualizar(prefs.getBoolean(SecurePrefs.K_AUTO_ACTIVO, false), false);

            if (errorListener != null) errorListener.onError("");
        } catch (Exception e) {
            String error = e.getClass().getSimpleName() + ": " + e.getMessage();
            Log.e(TAG, "Error creando burbuja", e);
            if (errorListener != null) errorListener.onError(error);
            burbuja = null;
        }
    }

    public void quitar() {
        if (burbuja != null && windowManager != null) {
            try {
                windowManager.removeView(burbuja);
            } catch (Exception e) {
                Log.w(TAG, "No se pudo quitar la burbuja", e);
            }
        }
        burbuja = null;
    }

    public void actualizar(boolean activo, boolean esperando) {
        if (burbuja == null) return;
        int color;
        String texto;
        if (!activo) {
            color = 0xFF6B7785;
            texto = "OFF";
        } else if (esperando) {
            color = 0xFFF59E0B;
            texto = "···";
        } else {
            color = 0xFF1E8E5A;
            texto