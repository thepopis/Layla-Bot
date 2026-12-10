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
    private static final long LATIDO_MS = 500;
    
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
    private boolean iaEnProceso = false; 
    private long ultimaPantallaDesconocidaMs = 0;

    private final Runnable latido = new Runnable() {
        @Override
        public void run() {
            if (destruido) return;
            if (autoActivo() && !pausaLectura && !iaEnProceso) { 
                if (puedeTrabajar()) {
                    leerPantalla();
                } else {
                    setEstado("Fuera de horario o límite alcanzado");
                }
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

    public void iniciar() { setEstado("Servicio iniciado."); handler.postDelayed(latido, LATIDO_MS); }
    public void detener() { destruido = true; handler.removeCallbacks(latido); hilo.shutdownNow(); burbuja.quitar(); }
    public void alEvento(AccessibilityEvent event) {}
    public void quitarBurbuja() { burbuja.quitar(); }
    public void reiniciar() { cerebro.reset(); }
    private boolean autoActivo() { return prefs.getBoolean(SecurePrefs.K_AUTO_ACTIVO, false); }

    private boolean puedeTrabajar() {
        // 1. Horario
        String horaInicio = prefs.getString("hora_inicio", "08:00");
        String horaFin = prefs.getString("hora_fin", "22:00");
        String horaActual = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date());
        if (horaActual.compareTo(horaInicio) < 0 || horaActual.compareTo(horaFin) > 0) return false;

        // 2. Límite de saludos
        int limite = prefs.getInt("limite_saludos", 20);
        int saludosHoy = prefs.getInt("saludos_hoy", 0);
        if (saludosHoy >= limite) return false;

        return true;
    }

    private void leerPantalla() {
        if (leyendo) return;
        leyendo = true;

        hilo.execute(() -> {
            final PantallaLector.Lectura r = lector.leer();
            handler.post(() -> {
                leyendo = false;
                if (r.leido && r.error == null) procesarLectura(r);
            });
        });
    }

    private void procesarLectura(PantallaLector.Lectura r) {
        String cuenta = prefs.getString(SecurePrefs.K_CF_ACCOUNT, "");
        String token = prefs.getString(SecurePrefs.K_CF_TOKEN, "");
        long ahora = System.currentTimeMillis();

        if (r.tipo == PantallaTipo.CHAT) {
            setEstado("Chat: " + r.nombre);
            Decision d = cerebro.decidirChat(r.conversacion, r.nombre, ahora);
            
            if (d.tipo == Decision.Tipo.RESPONDER) {
                iaEnProceso = true;
                setEstado("IA escribiendo...");
                motorTexto.procesar(r.conversacion, r.nombre, cuenta, token, msg -> {
                    setEstado("IA: " + msg);
                    iaEnProceso = false;
                });
            } else if (d.tipo == Decision.Tipo.SALTAR) {
                chatGateway.pulsarSiguienteChat(res -> setEstado("Saltando..."));
            } else if (d.tipo == Decision.Tipo.SALIR_DEL_CHAT) {
                setEstado("Saliendo del chat con Atrás...");
                service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK);
                pausaLectura = true;
                handler.postDelayed(() -> pausaLectura = false, 2000);
            } else {
                setEstado(d.estado);
            }

        } else if (r.tipo == PantallaTipo.DESCONOCIDA) {
            if (ahora - ultimaPantallaDesconocidaMs > 3000) {
                setEstado("Pantalla desconocida. Pulsando Atrás...");
                service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK);
                ultimaPantallaDesconocidaMs = ahora;
            }
        } else {
            setEstado("Pantalla: " + r.tipo);
            Decision d = cerebro.decidirPantalla(r.tipo, r.hayBotonSiguiente);

            if (d.tipo == Decision.Tipo.IR_A_MANITOS) {
                pausaLectura = true;
                setEstado("Navegando a manitos...");
                dedos.irATabDescubrir(res -> handler.postDelayed(() -> pausaLectura = false, 3000));
            } else if (d.tipo == Decision.Tipo.LANZAR_RONDA_MANITOS) {
                pausaLectura = true;
                setEstado("Lanzando ronda de manitos...");
                dedos.lanzarRonda(res -> { 
                    setEstado("Ronda: " + res); 
                    cerebro.registrarRondaTerminada(); 
                    pausaLectura = false;
                    // Sumar un saludo enviado al contador
                    int saludosHoy = prefs.getInt("saludos_hoy", 0);
                    prefs.edit().putInt("saludos_hoy", saludosHoy + 1).apply();
                });
            } else if (d.tipo == Decision.Tipo.VOLVER_A_MENSAJES) {
                pausaLectura = true;
                setEstado("Volviendo a mensajes...");
                dedos.irATabMensajes(res -> handler.postDelayed(() -> pausaLectura = false, 3000));
            } else {
                setEstado(d.estado);
            }
        }
    }

    private void setErrorBurbuja(String error) { store.mutar(b -> b.errorBurbuja(error != null ? error : "")); }
    private void setEstado(String estado) { store.mutar(b -> b.estado(estado)); }
    private void actualizarBurbuja() { burbuja.actualizar(autoActivo(), cerebro.isEsperandoRespuesta()); }
}