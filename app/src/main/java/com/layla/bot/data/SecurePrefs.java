package com.layla.bot.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import androidx.security.crypto.EncryptedSharedPreferences;
import androidx.security.crypto.MasterKey;

/**
 * Punto único de acceso a las preferencias que contienen secretos (claves API).
 * Cifra con EncryptedSharedPreferences y migra desde las prefs en claro
 * de versiones anteriores.
 */
public final class SecurePrefs {

    private static final String TAG = "SecurePrefs";

    /** Nombre del archivo cifrado. Distinto del legacy para poder migrar. */
    public static final String FILE_SECURE = "layla_secure_prefs";

    /** Nombre del archivo legacy en claro. Solo se usa durante la migración. */
    public static final String FILE_LEGACY = "layla_prefs";

    // Claves de secretos.
    public static final String K_CF_ACCOUNT = "cf_account";
    public static final String K_CF_TOKEN   = "cf_token";
    public static final String K_GEMINI_KEY = "gemini_key";

    // Claves no secretas que también viven en este archivo.
    public static final String K_AUTO_ACTIVO = "auto_activo";
    public static final String K_BUBBLE_X    = "bubble_x";
    public static final String K_BUBBLE_Y    = "bubble_y";

    private static volatile SharedPreferences instancia;

    private SecurePrefs() {}

    /**
     * Devuelve las prefs cifradas. La primera vez, migra desde {@link #FILE_LEGACY}
     * y borra las claves secretas del archivo legacy.
     */
    public static SharedPreferences get(Context context) {
        if (instancia != null) return instancia;
        synchronized (SecurePrefs.class) {
            if (instancia != null) return instancia;

            Context app = context.getApplicationContext();
            try {
                MasterKey masterKey = new MasterKey.Builder(app)
                        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                        .build();

                SharedPreferences secure = EncryptedSharedPreferences.create(
                        app,
                        FILE_SECURE,
                        masterKey,
                        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                );

                migrarDesdeLegacy(app, secure);
                instancia = secure;
                return secure;
            } catch (Exception e) {
                Log.e(TAG, "Error creando EncryptedSharedPreferences, recreando", e);
                try {
                    app.deleteSharedPreferences(FILE_SECURE);
                    return get(context);
                } catch (Exception e2) {
                    Log.e(TAG, "Fallo total al crear prefs cifradas", e2);
                    instancia = app.getSharedPreferences(FILE_SECURE, Context.MODE_PRIVATE);
                    return instancia;
                }
            }
        }
    }

    private static void migrarDesdeLegacy(Context app, SharedPreferences secure) {
        SharedPreferences legacy = app.getSharedPreferences(FILE_LEGACY, Context.MODE_PRIVATE);

        SharedPreferences.Editor secureEd = secure.edit();
        SharedPreferences.Editor legacyEd = legacy.edit();
        boolean huboMigracion = false;

        huboMigracion |= moverString(legacy, secureEd, legacyEd, K_CF_ACCOUNT);
        huboMigracion |= moverString(legacy, secureEd, legacyEd, K_CF_TOKEN);
        huboMigracion |= moverString(legacy, secureEd, legacyEd, K_GEMINI_KEY);

        huboMigracion |= moverSiNoExisteBool(legacy, secure, secureEd, legacyEd, K_AUTO_ACTIVO);
        huboMigracion |= moverSiNoExisteInt(legacy, secure, secureEd, legacyEd, K_BUBBLE_X);
        huboMigracion |= moverSiNoExisteInt(legacy, secure, secureEd, legacyEd, K_BUBBLE_Y);

        if (huboMigracion) {
            secureEd.apply();
            legacyEd.apply();
            Log.i(TAG, "Migración de prefs completada");
        }
    }

    private static boolean moverString(SharedPreferences legacy,
                                       SharedPreferences.Editor secureEd,
                                       SharedPreferences.Editor legacyEd,
                                       String clave) {
        if (!legacy.contains(clave)) return false;
        String valor = legacy.getString(clave, null);
        if (valor != null) secureEd.putString(clave, valor);
        legacyEd.remove(clave);
        return true;
    }

    private static boolean moverSiNoExisteBool(SharedPreferences legacy,
                                               SharedPreferences secure,
                                               SharedPreferences.Editor secureEd,
                                               SharedPreferences.Editor legacyEd,
                                               String clave) {
        if (!legacy.contains(clave)) return false;
        if (!secure.contains(clave)) {
            secureEd.putBoolean(clave, legacy.getBoolean(clave, false));
        }
        legacyEd.remove(clave);
        return true;
    }

    private static boolean moverSiNoExisteInt(SharedPreferences legacy,
                                              SharedPreferences secure,
                                              SharedPreferences.Editor secureEd,
                                              SharedPreferences.Editor legacyEd,
                                              String clave) {
        if (!legacy.contains(clave)) return false;
        if (!secure.contains(clave)) {
            secureEd.putInt(clave, legacy.getInt(clave, 0));
        }
        legacyEd.remove(clave);
        return true;
    }
}