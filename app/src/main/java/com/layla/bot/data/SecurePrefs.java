package com.layla.bot.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import androidx.security.crypto.EncryptedSharedPreferences;
import androidx.security.crypto.MasterKey;

import java.util.Map;

/**
 * Acceso único a las preferencias de la app (cifradas cuando es posible).
 *
 * Cambios respecto a la versión anterior:
 *  - Sin recursión: un único reintento tras borrar el archivo corrupto.
 *  - La migración desde el archivo legacy vive aparte y NUNCA borra datos cifrados.
 *  - Migración genérica con getAll() en lugar de tres métodos casi idénticos.
 *  - El fallback sin cifrar usa un archivo distinto y es detectable con estaCifrado().
 *  - precargar() permite inicializar en segundo plano desde Application.onCreate().
 */
public final class SecurePrefs {

    private static final String TAG = "SecurePrefs";

    public static final String FILE_SECURE   = "layla_secure_prefs";
    public static final String FILE_LEGACY   = "layla_prefs";
    public static final String FILE_FALLBACK = "layla_prefs_fallback_sin_cifrar";

    public static final String K_CF_ACCOUNT = "cf_account";
    public static final String K_CF_TOKEN   = "cf_token";

    public static final String K_AUTO_ACTIVO = "auto_activo";
    public static final String K_BUBBLE_X    = "bubble_x";
    public static final String K_BUBBLE_Y    = "bubble_y";

    /** Último nombre al que se escribió (para el cooldown). */
    public static final String K_ULTIMO_NOMBRE = "ultimo_nombre";

    private static final String[] CLAVES_MIGRABLES = {
            K_CF_ACCOUNT, K_CF_TOKEN, K_AUTO_ACTIVO, K_BUBBLE_X, K_BUBBLE_Y, K_ULTIMO_NOMBRE
    };

    private static volatile SharedPreferences instancia;
    private static volatile boolean cifrado;

    private SecurePrefs() {}

    /** Inicializa en un hilo secundario para no bloquear el arranque (llamar desde Application). */
    public static void precargar(Context context) {
        final Context app = context.getApplicationContext();
        new Thread(() -> get(app), "SecurePrefsInit").start();
    }

    public static SharedPreferences get(Context context) {
        SharedPreferences local = instancia;
        if (local != null) return local;
        synchronized (SecurePrefs.class) {
            if (instancia == null) {
                instancia = crear(context.getApplicationContext());
            }
            return instancia;
        }
    }

    /** false si se está usando el fallback sin cifrar (el UI puede avisar al usuario). */
    public static boolean estaCifrado() {
        return cifrado;
    }

    // ------------------------------------------------------------------

    private static SharedPreferences crear(Context app) {
        SharedPreferences secure = crearCifradas(app);

        if (secure == null) {
            // Keystore corrupto (típico tras restaurar un backup): se borra y se reintenta UNA vez.
            Log.w(TAG, "Prefs cifradas inaccesibles, recreando archivo");
            app.deleteSharedPreferences(FILE_SECURE);
            secure = crearCifradas(app);
        }

        if (secure == null) {
            Log.e(TAG, "No se pudo crear almacenamiento cifrado; usando fallback SIN cifrar");
            cifrado = false;
            return app.getSharedPreferences(FILE_FALLBACK, Context.MODE_PRIVATE);
        }

        cifrado = true;
        try {
            migrarDesdeLegacy(app, secure);
        } catch (Exception e) {
            // Un fallo de migración nunca debe tumbar ni borrar las prefs cifradas.
            Log.e(TAG, "Migración legacy fallida (se ignora)", e);
        }
        return secure;
    }

    private static SharedPreferences crearCifradas(Context app) {
        try {
            MasterKey masterKey = new MasterKey.Builder(app)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build();
            return EncryptedSharedPreferences.create(
                    app,
                    FILE_SECURE,
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            );
        } catch (Exception e) {
            Log.e(TAG, "Error creando EncryptedSharedPreferences", e);
            return null;
        }
    }

    /**
     * Copia las claves conocidas del archivo legacy (sin pisar lo que ya exista en el cifrado)
     * y elimina el archivo legacy completo, incluida la antigua "gemini_key".
     */
    private static void migrarDesdeLegacy(Context app, SharedPreferences secure) {
        SharedPreferences legacy = app.getSharedPreferences(FILE_LEGACY, Context.MODE_PRIVATE);
        Map<String, ?> todo = legacy.getAll();
        if (todo.isEmpty()) return;

        SharedPreferences.Editor ed = secure.edit();
        for (String clave : CLAVES_MIGRABLES) {
            Object valor = todo.get(clave);
            if (valor == null || secure.contains(clave)) continue;

            if (valor instanceof String)       ed.putString(clave, (String) valor);
            else if (valor instanceof Boolean) ed.putBoolean(clave, (Boolean) valor);
            else if (valor instanceof Integer) ed.putInt(clave, (Integer) valor);
            else if (valor instanceof Long)    ed.putLong(clave, (Long) valor);
            else if (valor instanceof Float)   ed.putFloat(clave, (Float) valor);
        }

        // Solo se borra el legacy si lo copiado quedó realmente persistido.
        if (ed.commit()) {
            legacy.edit().clear().commit();
            app.deleteSharedPreferences(FILE_LEGACY);
            Log.i(TAG, "Migración de prefs completada");
        }
    }
}
