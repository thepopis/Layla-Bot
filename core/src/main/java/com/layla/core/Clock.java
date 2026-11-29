package com.layla.core;

/**
 * Reloj inyectable. En producción se usa el reloj real.
 * En tests se usa un reloj falso para no esperar de verdad.
 */
public interface Clock {

    /** Milisegundos desde epoch. */
    long ahoraMs();

    /** Implementación real. */
    static Clock real() {
        return System::currentTimeMillis;
    }

    /** Reloj falso para tests: empieza en un valor y solo avanza si tú lo avanzas. */
    final class Falso implements Clock {
        private long actual;

        public Falso(long inicioMs) {
            this.actual = inicioMs;
        }

        @Override
        public long ahoraMs() {
            return actual;
        }

        /** Avanza el reloj. Solo para tests. */
        public void avanzar(long ms) {
            actual += ms;
        }
    }
}