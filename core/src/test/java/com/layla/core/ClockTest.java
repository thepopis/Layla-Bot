package com.layla.core;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.Test;

public class ClockTest {

    @Test
    public void falso_empieza_en_el_valor_dado() {
        Clock.Falso c = new Clock.Falso(1000);
        assertThat(c.ahoraMs()).isEqualTo(1000);
    }

    @Test
    public void falso_avanza_manualmente() {
        Clock.Falso c = new Clock.Falso(0);
        c.avanzar(500);
        assertThat(c.ahoraMs()).isEqualTo(500);
        c.avanzar(1500);
        assertThat(c.ahoraMs()).isEqualTo(2000);
    }

    @Test
    public void real_devuelve_algo_razonable() {
        long t = Clock.real().ahoraMs();
        // Cualquier fecha razonable: entre 2020 y 2100.
        assertThat(t).isGreaterThan(1577836800000L); // 2020-01-01
        assertThat(t).isLessThan(4102444800000L);    // 2100-01-01
    }
}