package com.layla.bot.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.layla.bot.domain.model.Mensaje;

import org.junit.Test;

import java.util.List;

public class ChatParserTest {

    private final ChatParser parser = new ChatParser();

    @Test
    public void parsea_yo_y_el() {
        List<Mensaje> m = parser.parsear("YO: hola\nEL: qué tal");
        assertThat(m).hasSize(2);
        assertThat(m.get(0).getAutor()).isEqualTo(Mensaje.Autor.YO);
        assertThat(m.get(0).getTexto()).isEqualTo("hola");
        assertThat(m.get(1).getAutor()).isEqualTo(Mensaje.Autor.ELLOS);
        assertThat(m.get(1).getTexto()).isEqualTo("qué tal");
    }

    @Test
    public void acepta_el_con_acento_y_ellos() {
        List<Mensaje> m = parser.parsear("ÉL: hola\nELLOS: ey");
        assertThat(m).hasSize(2);
        assertThat(m.get(0).getAutor()).isEqualTo(Mensaje.Autor.ELLOS);
        assertThat(m.get(1).getAutor()).isEqualTo(Mensaje.Autor.ELLOS);
    }

    @Test
    public void ignora_lineas_sin_dos_puntos() {
        List<Mensaje> m = parser.parsear("YO: hola\nsin formato\nEL: ey");
        assertThat(m).hasSize(2);
    }

    @Test
    public void ignora_lineas_vacias() {
        List<Mensaje> m = parser.parsear("\n\nYO: hola\n\n");
        assertThat(m).hasSize(1);
    }

    @Test
    public void prefijo_desconocido() {
        List<Mensaje> m = parser.parsear("XYZ: hola");
        assertThat(m).hasSize(1);
        assertThat(m.get(0).getAutor()).isEqualTo(Mensaje.Autor.DESCONOCIDO);
    }

    @Test
    public void ultimo_entrante_devuelve_el_ultimo_el() {
        Mensaje u = parser.ultimoEntrante("YO: a\nEL: b\nYO: c\nEL: d");
        assertThat(u).isNotNull();
        assertThat(u.getTexto()).isEqualTo("d");
    }

    @Test
    public void ultimo_entrante_sin_el_devuelve_null() {
        assertThat(parser.ultimoEntrante("YO: a\nYO: b")).isNull();
    }

    @Test
    public void volcado_vacio_devuelve_lista_vacia() {
        assertThat(parser.parsear(null)).isEmpty();
        assertThat(parser.parsear("")).isEmpty();
    }
}