package com.layla.bot.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.Before;
import org.junit.Test;

public class AutoResponderTest {

    private static final long T0 = 1_000_000L;
    private AutoResponder bot;

    @Before
    public void setUp() {
        bot = new AutoResponder(new ChatParser());
    }

    @Test
    public void chatNuevoSinMensajes_abreConversacion() {
        Decision d = bot.decidir("", "Juan", T0);

        assertThat(d.tipo).isEqualTo(Decision.Tipo.ABRIR);
        assertThat(d.aviso).contains("Nuevo chat detectado: Juan");
    }

    @Test
    public void aperturaYaEnviada_noRepite() {
        bot.decidir("", "Juan", T0);

        Decision d = bot.decidir("", "Juan", T0 + 1000);

        assertThat(d.tipo).isEqualTo(Decision.Tipo.NADA);
    }

    @Test
    public void despuesDeEnviar_esperaRespuesta() {
        bot.decidir("", "Juan", T0);
        bot.registrarEnvioTerminado(T0 + 2000);

        Decision d = bot.decidir("", "Juan", T0 + 5000);

        assertThat(d.tipo).isEqualTo(Decision.Tipo.ESPERAR);
        assertThat(bot.isEsperandoRespuesta()).isTrue();
    }

    @Test
    public void sinRespuestaTras15s_saltaAlSiguienteChat() {
        bot.decidir("", "Juan", T0);
        bot.registrarEnvioTerminado(T0 + 2000);

        Decision d = bot.decidir("", "Juan", T0 + 2000 + 15001);

        assertThat(d.tipo).isEqualTo(Decision.Tipo.SALTAR);
        assertThat(bot.isEsperandoRespuesta()).isFalse();
    }

    @Test
    public void cambioDeChat_vuelveAAbrir() {
        bot.decidir("", "Juan", T0);

        Decision d = bot.decidir("", "Pedro", T0 + 10);

        assertThat(d.tipo).isEqualTo(Decision.Tipo.ABRIR);
    }

    @Test
    public void reset_limpiaLaEspera() {
        bot.decidir("", "Juan", T0);
        bot.registrarEnvioTerminado(T0 + 1000);

        bot.reset();

        assertThat(bot.isEsperandoRespuesta()).isFalse();
    }
}