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
        // Sigue esperando: si el salto falla, se reintenta
        assertThat(bot.isEsperandoRespuesta()).isTrue();
    }

    @Test
    public void saltoFallido_reintentaCada5s() {
        bot.decidir("", "Juan", T0);
        bot.registrarEnvioTerminado(T0);
        long t = T0 + 15001;

        assertThat(bot.decidir("", "Juan", t).tipo).isEqualTo(Decision.Tipo.SALTAR);
        assertThat(bot.decidir("", "Juan", t + 1000).tipo).isEqualTo(Decision.Tipo.ESPERAR);
        assertThat(bot.decidir("", "Juan", t + 4999).tipo).isEqualTo(Decision.Tipo.ESPERAR);
        assertThat(bot.decidir("", "Juan", t + 5000).tipo).isEqualTo(Decision.Tipo.SALTAR);
        assertThat(bot.decidir("", "Juan", t + 10000).tipo).isEqualTo(Decision.Tipo.SALTAR);
    }

    @Test
    public void saltoFallido_noAbreOtraConversacionEnElMismoChat() {
        bot.decidir("EL: hola", "Juan", T0);
        bot.registrarEnvioTerminado(T0 + 1000);
        String chat = "EL: hola\nYO: buenas";

        bot.decidir(chat, "Juan", T0 + 1000 + 15001);
        for (int i = 1; i <= 20; i++) {
            Decision d = bot.decidir(chat, "Juan", T0 + 1000 + 15001 + i * 3000L);
            assertThat(d.tipo).isNotEqualTo(Decision.Tipo.ABRIR);
        }
    }

    @Test
    public void esperandoMuchoTiempo_siElEscribe_respondeAunAsi() {
        bot.decidir("EL: hola", "Juan", T0);
        bot.registrarEnvioTerminado(T0 + 1000);
        bot.decidir("EL: hola\nYO: buenas", "Juan", T0 + 20000);

        Decision d = bot.decidir("EL: hola\nYO: buenas\nEL: que tal", "Juan", T0 + 90000);

        assertThat(d.tipo).isEqualTo(Decision.Tipo.RESPONDER);
        assertThat(d.textoEntrante).isEqualTo("que tal");
        assertThat(bot.isEsperandoRespuesta()).isFalse();
    }

    @Test
    public void tras_saltar_alAbrirOtroChat_empiezaDeCero() {
        bot.decidir("EL: hola", "Juan", T0);
        bot.registrarEnvioTerminado(T0 + 1000);
        bot.decidir("EL: hola\nYO: buenas", "Juan", T0 + 20000);

        Decision d = bot.decidir("EL: buenas noches", "Pedro", T0 + 21000);

        assertThat(d.tipo).isEqualTo(Decision.Tipo.RESPONDER);
        assertThat(d.aviso).contains("Nuevo chat detectado: Pedro");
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

    @Test
    public void ultimoMensajeEsDeEl_responde() {
        Decision d = bot.decidir("EL: hola", "Juan", T0);

        assertThat(d.tipo).isEqualTo(Decision.Tipo.RESPONDER);
        assertThat(d.textoEntrante).isEqualTo("hola");
    }

    @Test
    public void mismoMensajeDeEl_noSeRespondeDosVeces() {
        bot.decidir("EL: hola", "Juan", T0);

        Decision d = bot.decidir("EL: hola", "Juan", T0 + 1000);

        assertThat(d.tipo).isEqualTo(Decision.Tipo.NADA);
        assertThat(d.estado).isEqualTo("Ya respondí a este mensaje.");
    }

    @Test
    public void ultimoMensajeEsMio_abreConversacion() {
        Decision d = bot.decidir("EL: hola\nYO: buenas", "Juan", T0);

        assertThat(d.tipo).isEqualTo(Decision.Tipo.ABRIR);
    }

    @Test
    public void esperandoYElMismoMensajeSigue_sigueEsperando() {
        bot.decidir("EL: hola", "Juan", T0);
        bot.registrarEnvioTerminado(T0 + 1000);

        Decision d = bot.decidir("EL: hola", "Juan", T0 + 5000);

        assertThat(d.tipo).isEqualTo(Decision.Tipo.ESPERAR);
    }

    @Test
    public void esperandoYElEscribeNuevo_respondeAlNuevo() {
        bot.decidir("EL: hola", "Juan", T0);
        bot.registrarEnvioTerminado(T0 + 1000);

        Decision d = bot.decidir("EL: hola\nYO: buenas\nEL: que tal", "Juan", T0 + 3000);

        assertThat(d.tipo).isEqualTo(Decision.Tipo.RESPONDER);
        assertThat(d.textoEntrante).isEqualTo("que tal");
        assertThat(d.aviso).contains("El usuario respondió");
        assertThat(bot.isEsperandoRespuesta()).isFalse();
    }

    @Test
    public void lineaDesconocida_noCuentaComoEntrante() {
        Decision d = bot.decidir("OTRO: hola", "Juan", T0);

        assertThat(d.tipo).isEqualTo(Decision.Tipo.ABRIR);
    }
}