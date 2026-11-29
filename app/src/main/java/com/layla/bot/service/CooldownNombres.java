package com.layla.bot.service;

import android.content.SharedPreferences;

/**
 * Lleva un cooldown por nombre de usuario para no volver a escribirle
 * antes de X minutos. Se guarda en SecurePrefs para sobrevivir al proceso.
 */
public class CooldownNombres {

    /** Intervalo mínimo entre dos mensajes al mismo nombre. */
    public static final long INTERVALO_MS = 30 * 60 * 1000L; // 30 minutos

    private final SharedPreferences prefs;

    public CooldownNombres(SharedPreferences prefs) {
        this.prefs = prefs;
    }

    /** ¿Han pasado más de 30 min desde el último mensaje a este nombre? */
    public boolean puedeEscribir(String nombre) {
        if (nombre == null || nombre.trim().isEmpty()) return true; // sin nombre, permitir
        long ultimo = prefs.getLong(clave(nombre), 0);
        if (ultimo == 0) return true;
        return System.currentTimeMillis() - ultimo >= INTERVALO_MS;
    }

    /** Marca que se le acaba de escribir a este nombre. */
    public void marcarEscrito(String nombre) {
        if (nombre == null || nombre.trim().isEmpty()) return;
        prefs.edit().putLong(clave(nombre), System.currentTimeMillis()).apply();
    }

    /** Limpia nombres antiguos (más de 24h) para no crecer sin fin. */
    public void limpiar() {
        long ahora = System.currentTimeMillis();
        SharedPreferences.Editor ed = prefs.edit();
        for (String k : prefs.getAll().keySet()) {
            if (!k.startsWith("cd_")) continue;
            long t = prefs.getLong(k, 0);
            if (ahora - t > 24 * 60 * 60 * 1000L) {
                ed.remove(k);
            }
        }
        ed.apply();
    }

    private String clave(String nombre) {
        return "cd_" + nombre.trim().toLowerCase();
    }
}