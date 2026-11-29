package com.layla.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.Test;

public class ResultTest {

    @Test
    public void ok_guarda_valor() {
        Result<String, String> r = Result.ok("hola");
        assertThat(r.esOk()).isTrue();
        assertThat(r.esError()).isFalse();
        assertThat(r.getValor()).isEqualTo("hola");
    }

    @Test
    public void error_guarda_error() {
        Result<String, String> r = Result.error("sin conexión");
        assertThat(r.esError()).isTrue();
        assertThat(r.esOk()).isFalse();
        assertThat(r.getError()).isEqualTo("sin conexión");
    }

    @Test
    public void getValor_en_error_lanza() {
        Result<String, String> r = Result.error("x");
        assertThatThrownBy(r::getValor).isInstanceOf(IllegalStateException.class);
    }

    @Test
    public void getError_en_ok_lanza() {
        Result<String, String> r = Result.ok("x");
        assertThatThrownBy(r::getError).isInstanceOf(IllegalStateException.class);
    }

    @Test
    public void getValorO_devuelve_valor_o_default() {
        assertThat(Result.ok("hola").getValorO("def")).isEqualTo("hola");
        assertThat(Result.error("x").getValorO("def")).isEqualTo("def");
    }

    @Test
    public void getErrorO_devuelve_error_o_default() {
        assertThat(Result.error("err").getErrorO("def")).isEqualTo("err");
        assertThat(Result.ok("x").getErrorO("def")).isEqualTo("def");
    }
}