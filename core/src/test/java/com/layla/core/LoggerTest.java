package com.layla.core;

import static org.assertj.core.api.Assertions.assertThatCode;

import org.junit.Test;

public class LoggerTest {

    @Test
    public void consola_no_explota() {
        Logger l = Logger.consola();
        assertThatCode(() -> {
            l.d("tag", "debug");
            l.w("tag", "warn");
            l.e("tag", "error", new RuntimeException("x"));
            l.e("tag", "error sin causa", null);
        }).doesNotThrowAnyException();
    }

    @Test
    public void nulo_no_explota() {
        Logger l = Logger.nulo();
        assertThatCode(() -> {
            l.d("tag", "debug");
            l.w("tag", "warn");
            l.e("tag", "error", new RuntimeException("x"));
        }).doesNotThrowAnyException();
    }
}