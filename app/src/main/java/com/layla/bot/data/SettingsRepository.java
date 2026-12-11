package com.layla.bot.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.layla.bot.accessibility.Config;

import java.util.regex.Pattern;

/**
 * Fachada sobre SecurePrefs: la UI ya no toca claves ni lee el token
 * (solo pregunta si hay credenciales).
 */
public final class SettingsRepository {

    private static final Pattern CUENTA_CF = Pattern.compile("^[0-9a-fA-F]{32}$");

    private final Context app;

    public SettingsRepository(Context context) {
        this.app = context.getApplicationContext();
    }

    private SharedPreferences prefs() {
        return SecurePrefs.get(app);
    }

    // ---- Interruptores ----

    public boolean isAutoActivo() {
        return prefs().getBoolean(SecurePrefs.K_AUTO_ACTIVO, false);
    }

    public void setAutoActivo(boolean activo) {
        prefs().edit().putBoolean(SecurePrefs.K_AUTO_ACTIVO, activo).apply();
    }

    public boolean isModoEspia() {
        return prefs().getBoolean(Config.K_MODO_ESPIA, false);
    }

    public void setModoEspia(boolean activo) {
        prefs().edit().putBoolean(Config.K_MODO_ESPIA, activo).apply();
    }

    // ---- Credenciales de IA (Cloudflare) ----

    public boolean tieneCredencialesIa() {
        return !getCfAccount().isEmpty() && !getCfToken().isEmpty();
    }

    public String getCfAccount() {
        return prefs().getString(SecurePrefs.K_CF_ACCOUNT, "");
    }

    public String getCfToken() {
        return prefs().getString(SecurePrefs.K_CF_TOKEN, "");
    }

    /** Guarda solo los campos no vacíos. */
    public void guardarCredenciales(String cuenta, String token) {
        SharedPreferences.Editor ed = prefs().edit();
        if (!cuenta.isEmpty()) ed.putString(SecurePrefs.K_CF_ACCOUNT, cuenta);
        if (!token.isEmpty())  ed.putString(SecurePrefs.K_CF_TOKEN, token);
        ed.apply();
    }

    /** El Account ID de Cloudflare son 32 caracteres hexadecimales. */
    public static boolean esCuentaValida(String cuenta) {
        return CUENTA_CF.matcher(cuenta).matches();
    }
}
