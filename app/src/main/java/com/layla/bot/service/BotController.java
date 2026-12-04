package com.layla.bot.service;

import android.accessibilityservice.AccessibilityService;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityEvent;

import com.layla.bot.accessibility.*;
import com.layla.bot.data.IaRepository;
import com.layla.bot.data.SecurePrefs;
import com.layla.bot.domain.*;
import com.layla.bot.domain.port.ChatGateway;
import com.layla.bot.ui.BubbleOverlay;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class BotController {
    private static final long LATIDO_MS = 500; // Reacción rápida
    private static final long MAX_IA_MS = 40000; // si la IA no termina en este tiempo, se libera

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final AccessibilityService service;
    private final SharedPreferences prefs;
    private final BotStatusStore store = BotStatusStore.get();

    private final PantallaLector lector;
    private final LecturaUseCase lecturaUseCase;
    private final AutoResponder cerebro;
    private final ManitosController dedos;
    private final BotEngine motorTexto;
    private final ChatGateway chatGateway;
    private final BubbleOverlay burbuja;
    private final ExecutorService hilo = Executors.newSingleThreadExecutor();

    private boolean destruido = false;
    private boolean leyendo = false;
    private boolean pausaLectura = false;
    private int genPausa = 0;               // invalida temporizadores de pausa antiguos
    private boolean iaEnProceso = false;    // Evita el spam de mensajes
    private long iaDesdeMs = 0;
    private long ultimaPantallaDesconocidaMs = 0;
    private boolean ultimaHayBoton = false; // ll_next_unread visible en la última lectura
    private int saltosSeguidos = 0;         // intentos de salir del chat sin que cambie nada
    private String ultimoNombreChat = null;

    private final Runnable latido = new Runnable() {
        @Override
        public void run() {
            if (destruido) return;
            if (iaEnProceso && System.currentTimeMillis() - iaDesdeMs > MAX_IA_MS) {
                iaEnProceso = false; // watchdog: la IA nunca devolvió el callback
            }
            if (autoActivo() && !pausaLectura && !iaEnProceso) { // No leer si la IA está escribiendo
                leerPantalla();
            }
            handler.postDelayed(this, LATIDO_MS);
        }
    };

    public BotController(AccessibilityService service) {
        this.service = service;
        prefs = SecurePrefs.get(service);

        ChatParser parser = new ChatParser();
        ChatReader reader = new ChatReader();
        ChatWriter writer = new ChatWriter(service, handler);
        this.chatGateway = new AccessibilityChatGateway(service, reader, writer);
        IaRepository ia = new IaRepository();
        ResponderUseCase responder = new ResponderUseCase(ia, new PromptBuilder(), chatGateway, handler);

        this.cerebro = new AutoResponder(parser);
        this.dedos = new ManitosController(service, handler);
        this.lecturaUseCase = new LecturaUseCase(parser, store);
        this.lector = new PantallaLector(service, reader);
        this.motorTexto = new BotEngine(cerebro, chatGateway, responder, new DatasetRecorder(service), ia, dedos);

        burbuja = new BubbleOverlay(service, prefs,
                activo -> { if (activo) cerebro.reset(); actualizarBurbuja(); },
                error -> setErrorBurbuja(error));
    }

    public void iniciar() {
        setEstado("Servicio iniciado.");
        handler.postDelayed(() -> { if (!destruido) burbuja.crear(); }, 500);
        handler.postDelayed(latido, LATIDO_MS);
    }
    public void detener() { destruido = true; handler.removeCallbacks(latido); hilo.shutdownNow(); burbuja.quitar(); }
    public void alEvento(AccessibilityEvent event) {}
    public void quitarBurbuja() { burbuja.quitar(); }
    public void reiniciar() { cerebro.reset(); }
    private boolean autoActivo() { return prefs.getBoolean(SecurePrefs.K_AUTO_ACTIVO, false); }

    /** Pausa la lectura; si nadie la reanuda antes de maxMs, se libera sola. */
    private void pausarLectura(long maxMs) {
        pausaLectura = true;
        final int gen = ++genPausa;
        handler.postDelayed(() -> { if (gen == genPausa) pausaLectura = false; }, maxMs);
    }

    /** Reanuda la lectura dentro de enMs (cancela el límite anterior). */
    private void reanudarLectura(long enMs) {
        final int gen = ++genPausa;
        handler.postDelayed(() -> { if (gen == genPausa) pausaLectura = false; }, enMs);
    }

    private void leerPantalla() {
        if (leyendo) return;
        leyendo = true;

        hilo.execute(() -> {
            final PantallaLector.Lectura r = lector.leer();
            handler.post(() -> {
                leyendo = false;
                if (r.leido) procesarLectura(r);
            });
        });
    }

    /** Sale del chat: botón "siguiente chat" si se ve (salta a un chat con respuesta); si no, o si falla, Atrás. */
    private void salirDelChat() {
        saltosSeguidos++;
        cerebro.nuevoChat(); // lo siguiente será otro chat: no arrastrar "ya respondí"
        ultimoNombreChat = null;
        pausarLectura(8000);
        if (ultimaHayBoton && saltosSeguidos <= 2) {
            setEstado("Pasando al siguiente chat...");
            chatGateway.pulsarSiguienteChat(res -> setEstado("Siguiente chat: " + res));
        } else {
            setEstado("Saliendo del chat con Atrás...");
            service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK);
        }
        reanudarLectura(3000);
    }

    private void procesarLectura(PantallaLector.Lectura r) {
        String cuenta = prefs.getString(SecurePrefs.K_CF_ACCOUNT, "");
        String token = prefs.getString(SecurePrefs.K_CF_TOKEN, "");
        long ahora = System.currentTimeMillis();
        ultimaHayBoton = r.hayBotonSiguiente;

        if (r.tipo == PantallaTipo.CHAT) {
            if (r.nombre != null && !r.nombre.equals(ultimoNombreChat)) {
                ultimoNombreChat = r.nombre;
                saltosSeguidos = 0;
            }
            // Mantiene al día "Conversación visible" y "Último mensaje entrante" del panel
            if (r.conversacion != null && !r.conversacion.isEmpty()) {
                lecturaUseCase.procesar(r.conversacion);
            }
            setEstado("Chat: " + r.nombre);
            Decision d = cerebro.decidirChat(r.conversacion, r.nombre, ahora);
            setEstado("Chat: " + r.nombre + " · " + cerebro.getDiagnosticoChat() + " · " + d.tipo);

            if (d.tipo == Decision.Tipo.RESPONDER) {
                iaEnProceso = true; // Bloqueamos el bot para que no envíe otro mensaje
                iaDesdeMs = ahora;
                setEstado("IA escribiendo...");
                // Ejecuta LA MISMA decisión (no volver a decidir: el estado del AutoResponder ya cambió)
                motorTexto.ejecutarYa(d, r.conversacion, r.nombre, cuenta, token, msg -> {
                    setEstado("IA: " + msg);
                    // Solo se libera al terminar el envío (o al fallar), no en los avisos intermedios
                    if (msg != null && msg.startsWith("IA respondió")) iaEnProceso = false;
                });
            } else if (d.tipo == Decision.Tipo.SALTAR || d.tipo == Decision.Tipo.SALIR_DEL_CHAT) {
                salirDelChat();
            } else {
                setEstado(d.estado);
            }

        } else if (r.tipo == PantallaTipo.DESCONOCIDA) {
            ultimoNombreChat = null;
            // Si aparece un anuncio o pantalla rara, pulsamos Atrás
            if (ahora - ultimaPantallaDesconocidaMs > 3000) {
                setEstado("Pantalla desconocida. Pulsando Atrás...");
                service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK);
                ultimaPantallaDesconocidaMs = ahora;
            }
        } else {
            ultimoNombreChat = null;
            saltosSeguidos = 0;
            setEstado("Pantalla: " + r.tipo);
            Decision d = cerebro.decidirPantalla(r.tipo, r.hayBotonSiguiente);

            if (d.tipo == Decision.Tipo.SALTAR) {
                // Bandeja con el botón "siguiente chat" visible
                pausarLectura(8000);
                setEstado("Abriendo el siguiente chat pendiente...");
                chatGateway.pulsarSiguienteChat(res -> setEstado("Siguiente chat: " + res));
                reanudarLectura(3500);
            } else if (d.tipo == Decision.Tipo.ABRIR) {
                pausarLectura(10000);
                setEstado("Abriendo un chat de la bandeja...");
                dedos.abrirPrimerChat(res -> { setEstado(res); reanudarLectura(3000); });
            } else if (d.tipo == Decision.Tipo.IR_A_MANITOS) {
                pausarLectura(15000);
                setEstado("Navegando a manitos...");
                dedos.irATabDescubrir(res -> { setEstado("En manitos. " + res); reanudarLectura(3000); });
            } else if (d.tipo == Decision.Tipo.LANZAR_RONDA_MANITOS) {
                pausarLectura(60000); // Pausamos mientras saludamos
                setEstado("Lanzando ronda de manitos...");
                dedos.lanzarRonda(res -> {
                    setEstado("Ronda: " + res);
                    cerebro.registrarRondaTerminada();
                    reanudarLectura(2000); // Reanudamos al terminar
                });
            } else if (d.tipo == Decision.Tipo.VOLVER_A_MENSAJES) {
                pausarLectura(15000);
                setEstado("Volviendo a mensajes...");
                dedos.irATabMensajes(res -> { setEstado("En mensajes. " + res); reanudarLectura(3000); });
            } else {
                setEstado(d.estado);
            }
        }
    }

    private void setErrorBurbuja(String error) { store.mutar(b -> b.errorBurbuja(error != null ? error : "")); }

    private final java.util.LinkedList<String> historial = new java.util.LinkedList<>();

    private void setEstado(String estado) {
        android.util.Log.d("LaylaBot", estado);
        final String hora = new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date());
        // Historial de los últimos estados distintos: ayuda a ver qué pasó justo antes de un fallo
        if (historial.isEmpty() || !historial.getLast().endsWith(" " + estado)) {
            historial.add(hora + " " + estado);
            while (historial.size() > 8) historial.removeFirst();
        }
        final StringBuilder sb = new StringBuilder();
        for (String h : historial) sb.append(h).append('\n');
        final String diag = sb.toString().trim();
        store.mutar(b -> b.estado(estado).diagnostico(diag));
    }

    private void actualizarBurbuja() { burbuja.actualizar(autoActivo(), cerebro.isEsperandoRespuesta()); }
}
