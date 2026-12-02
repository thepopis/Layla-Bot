package com.layla.bot.service.flujo;

import com.layla.bot.accessibility.Config;
import com.layla.bot.accessibility.nav.PantallaActual;
// ... resto igual

/**
 * Máquina de estados del bot. Pura: sin Android, sin Handler, sin nodos.
 * Recibe un snapshot de pantalla y el tiempo, devuelve la acción a ejecutar.
 */
public class BotFlow {

    private EstadoBot estado = EstadoBot.IDLE;
    private long primerTickAgotadoMs = 0;
    private long ultimaNavegacionManitosMs = 0;
    private long ultimaRondaManitosMs = 0;
    private long ultimoRetornoMensajesMs = 0;
    private boolean rondaEnCurso = false;

    public EstadoBot getEstado() { return estado; }
    public boolean isRondaEnCurso() { return rondaEnCurso; }

    public void setRondaEnCurso(boolean v) { this.rondaEnCurso = v; }

    public AccionBot decidir(PantallaActual p, long now, boolean modoEspia) {
        if (modoEspia) { estado = EstadoBot.MODO_ESPIA; return AccionBot.VOLCAR_ARBOL; }
        if (!p.esLayla) { estado = EstadoBot.IDLE; return AccionBot.NINGUNA; }

        // 1) Chat abierto → procesar
        if (p.hayChatAbierto) {
            estado = EstadoBot.BANDEJA_MENSAJES;
            primerTickAgotadoMs = 0;
            return AccionBot.PROCESAR_CHAT;
        }

        // 2) Mensajes con siguiente
        if (p.haySiguienteChat && !p.enBandejaManitos) {
            estado = EstadoBot.BANDEJA_MENSAJES;
            primerTickAgotadoMs = 0;
            return AccionBot.NINGUNA; // el chat lo maneja ChatWriter
        }

        // 3) Mensajes sin pendientes → agotada
        if (p.enBandejaMensajes && !p.haySiguienteChat && !p.enBandejaManitos) {
            if (estado != EstadoBot.BANDEJA_MENSAJES_AGOTADA) {
                estado = EstadoBot.BANDEJA_MENSAJES_AGOTADA;
                primerTickAgotadoMs = now;
                return AccionBot.ESPERAR;
            }
            if (now - primerTickAgotadoMs < Config.ESPERA_ANTES_DE_MANITOS_MS) return AccionBot.ESPERAR;
            if (now - ultimaNavegacionManitosMs < Config.COOLDOWN_NAV_MANITOS_MS) return AccionBot.ESPERAR;
            estado = EstadoBot.NAVEGANDO_A_MANITOS;
            ultimaNavegacionManitosMs = now;
            return AccionBot.IR_A_MANITOS;
        }

        // 4) Navegando a manitos
        if (estado == EstadoBot.NAVEGANDO_A_MANITOS) {
            if (p.enBandejaManitos) { estado = EstadoBot.EN_BANDEJA_MANITOS; return AccionBot.ESPERAR; }
            return AccionBot.ESPERAR;
        }

        // 5) En manitos → ronda
        if (p.enBandejaManitos || estado == EstadoBot.EN_BANDEJA_MANITOS) {
            estado = EstadoBot.EN_BANDEJA_MANITOS;
            if (rondaEnCurso) return AccionBot.ESPERAR;
            if (now - ultimaRondaManitosMs < Config.COOLDOWN_RONDA_MANITOS_MS) {
                if (now - ultimaRondaManitosMs > Config.ESPERA_DESPUES_DE_RONDA_MS
                        && now - ultimoRetornoMensajesMs > Config.COOLDOWN_NAV_MANITOS_MS) {
                    estado = EstadoBot.VOLVIENDO_A_MENSAJES;
                    ultimoRetornoMensajesMs = now;
                    return AccionBot.VOLVER_A_MENSAJES;
                }
                return AccionBot.ESPERAR;
            }
            ultimaRondaManitosMs = now;
            rondaEnCurso = true;
            return AccionBot.LANZAR_RONDA_MANITOS;
        }

        // 6) Volviendo a mensajes
        if (estado == EstadoBot.VOLVIENDO_A_MENSAJES) {
            if (p.enBandejaMensajes) {
                estado = EstadoBot.BANDEJA_MENSAJES;
                primerTickAgotadoMs = 0;
            }
            return AccionBot.ESPERAR;
        }

        return AccionBot.NINGUNA;
    }
}