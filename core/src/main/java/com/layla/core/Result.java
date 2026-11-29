package com.layla.core;

/**
 * Resultado de una operación: éxito con un valor, o error con una causa.
 *
 * Ejemplo:
 *   Result<String, String> r = Result.ok("hola");
 *   if (r.esOk()) System.out.println(r.getValor());
 *
 *   Result<String, String> e = Result.error("sin conexión");
 *   if (r.esError()) System.out.println(r.getError());
 */
public final class Result<T, E> {

    private final T valor;
    private final E error;
    private final boolean ok;

    private Result(T valor, E error, boolean ok) {
        this.valor = valor;
        this.error = error;
        this.ok = ok;
    }

    public static <T, E> Result<T, E> ok(T valor) {
        return new Result<>(valor, null, true);
    }

    public static <T, E> Result<T, E> error(E error) {
        return new Result<>(null, error, false);
    }

    public boolean esOk() { return ok; }
    public boolean esError() { return !ok; }

    /** Devuelve el valor. Lanza si es error. */
    public T getValor() {
        if (!ok) throw new IllegalStateException("Result es error, no tiene valor");
        return valor;
    }

    /** Devuelve el error. Lanza si es ok. */
    public E getError() {
        if (ok) throw new IllegalStateException("Result es ok, no tiene error");
        return error;
    }

    /** Devuelve el valor si es ok, o el valor por defecto si es error. */
    public T getValorO(T porDefecto) {
        return ok ? valor : porDefecto;
    }

    /** Devuelve el error si es error, o null si es ok. */
    public E getErrorO(E porDefecto) {
        return ok ? porDefecto : error;
    }
}