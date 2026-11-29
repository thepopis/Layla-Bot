package com.layla.bot.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.Test;

public class PromptBuilderTest {

    private final PromptBuilder builder = new PromptBuilder();

    @Test
    public void system_prompt_no_es_vacio() {
        assertThat(builder.getSystemPrompt()).isNotEmpty();
        assertThat(builder.getSystemPrompt()).contains("Eva");
    }

    @Test
    public void construir_incluye_nombre() {
        String p = builder.construir("Juan", "YO: hola", "hola");
        assertThat(p).contains("Juan");
    }

    @Test
    public void construir_sin_nombre() {
        String p = builder.construir("", "YO: hola", "hola");
        assertThat(p).doesNotContain("El nombre del chico");
    }

    @Test
    public void construir_incluye_ultimo_mensaje() {
        String p = builder.construir("Juan", "YO: hola\nEL: ey", "ey");
        assertThat(p).contains("ey");
    }

    @Test
    public void construir_apertura_incluye_nombre() {
        String p = builder.construirApertura("Juan", "");
        assertThat(p).contains("Juan");
        assertThat(p).contains("romper el hielo");
    }

    @Test
    public void construir_apertura_con_historial() {
        String p = builder.construirApertura("Juan", "YO: hola");
        assertThat(p).contains("historial");
        assertThat(p).contains("YO: hola");
    }
}