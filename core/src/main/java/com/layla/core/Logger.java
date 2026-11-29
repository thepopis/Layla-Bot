package com.layla.core;

/**
 * Logger mínimo. En :core (Java puro) imprime a consola.
 * En :app se puede sustituir por una implementación con android.util.Log.
 *
 * La idea: el dominio llama a Logger.d(...) sin saber si está en Android o en JVM.
 */
public interface Logger {

    void d(String tag, String mensaje);

    void w(String tag, String mensaje);

    void e(String tag, String mensaje, Throwable error);

    /** Implementación por defecto: imprime a consola (útil en :core y en tests). */
    static Logger consola() {
        return new Logger() {
            @Override
            public void d(String tag, String mensaje) {
                System.out.println("D/" + tag + ": " + mensaje);
            }

            @Override
            public void w(String tag, String mensaje) {
                System.out.println("W/" + tag + ": " + mensaje);
            }

            @Override
            public void e(String tag, String mensaje, Throwable error) {
                System.err.println("E/" + tag + ": " + mensaje);
                if (error != null) error.printStackTrace(System.err);
            }
        };
    }

    /** Implementación nula: no imprime nada. Útil en tests. */
    static Logger nulo() {
        return new Logger() {
            @Override public void d(String tag, String mensaje) {}
            @Override public void w(String tag, String mensaje) {}
            @Override public void e(String tag, String mensaje, Throwable error) {}
        };
    }
}