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

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class BotController {
    private static final long LATIDO_MS = 2000;
    
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final AccessibilityService service;
    private final SharedPreferences prefs;
    private final BotStatusStore store = BotStatusStore.get();
    
    private final PantallaLector lector;
    private final LecturaUseCase lecturaUseCase;
    private final AutoResponder cerebro;
    private final ManitosController dedos;
    private final BubbleOverlay burbuja;
    private final ExecutorService hilo = Executors.newSingleThreadExecutor();

    private final SharedPreferences.OnSharedPreferenceChangeListener listenerPrefs = this::alCambiarPrefs;

    private boolean destruido = false;
    private boolean leyendo = false;
    private boolean pausaLectura = false; // Bloquea la lectura mientras navega

    private final Runnable latido = new Runnable() {
        @Override
        public void run() {
            if (destruido) return;
            if (autoActivo() && !pausaLectura) {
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
        ChatGateway chat = new AccessibilityChatGateway(service, reader, writer);
        IaRepository ia = new IaRepository();
        ResponderUseCase responder = new ResponderUseCase(ia, new PromptBuilder(), chat, handler);
        
        this.cerebro = new AutoResponder(parser);
        this.dedos = new ManitosController(service, handler);
        this.lecturaUseCase = new LecturaUseCase(parser, store);
        this.lector = new PantallaLector(service, reader);

        // Creamos el BotEngine (solo para que ejecute las respuestas de texto)
        BotEngine motorTexto = new BotEngine(cerebro, chat, responder, new DatasetRecorder(service), ia, dedos);

        burbuja = new BubbleOverlay(service, prefs,
                activo -> { if (activo) cerebro.reset(); actualizarBurbuja(); },
                error -> setErrorBurbuja(error));

        // Redirigimos las decisiones a nuestro nuevo Árbitro
        this.ejecutarDecision = (d, conv, nombre, cuenta, token) -> {
            switch (d.tipo) {
                case SALTAR:
                    chat.pulsarSiguienteChat(res -> setEstado("Saltando: " + res));
                    break;
                case RESPONDER:
                    motorTexto.procesar(conv, nombre, cuenta, token, msg -> setEstado("IA: " + msg));
                    break;
                case IR_A_MANITOS:
                    pausaLectura = true;
                    setEstado("Navegando a manitos (Pausando lectura)...");
                    dedos.irATabDescubrir(res -> {
                        setEstado("En manitos. " + res);
                        handler.postDelayed(() -> { pausaLectura = false; }, 3000);
                    });
                    break;
                case LANZAR_RONDA_MANITOS:
                    setEstado("Lanzando ronda de manitos...");
                    dedos.lanzarRonda(res -> setEstado("Ronda: " + res));
                    break;
                case VOLVER_A_MENSAJES:
                    pausaLectura = true;
                    setEstado("Volviendo a mensajes (Pausando lectura)...");
                    dedos.irATabMensajes(res -> {
                        setEstado("En mensajes. " + res);
                        handler.postDelayed(() -> { pausaLectura = false; }, 3000);
                    });
                    break;
                default:
                    setEstado(d.estado);
            }
        };
    }

    private EjecutorDecision ejecutarDecision;

    interface EjecutorDecision {
        void ejecutar(Decision d, String conv, String nombre, String cuenta, String token);
    }

    public void iniciar() {
        setEstado("Servicio iniciado. Esperando lectura...");
        prefs.registerOnSharedPreferenceChangeListener(listenerPrefs);
        handler.postDelayed(latido, LATIDO_MS);
    }

    public void detener() {
        destruido = true;
        handler.removeCallbacks(latido);
        hilo.shutdownNow();
        burbuja.quitar();
        prefs.unregisterOnSharedPreferenceChangeListener(listenerPrefs);
    }

    public void alEvento(AccessibilityEvent event) {} // Sin uso por ahora
    public void quitarBurbuja() { burbuja.quitar(); }
    public void reiniciar() { cerebro.reset(); }

    private boolean autoActivo() { return prefs.getBoolean(SecurePrefs.K_AUTO_ACTIVO, false); }
    private void alCambiarPrefs(SharedPreferences sp, String clave) {
        if (SecurePrefs.K_AUTO_ACTIVO.equals(clave)) {
            if (sp.getBoolean(SecurePrefs.K_AUTO_ACTIVO, false)) cerebro.reset();
            actualizarBurbuja();
        }
    }

    private void leerPantalla() {
        if (leyendo) return;
        leyendo = true;

        hilo.execute(() -> {
            final PantallaLector.Lectura r = lector.leer();
            handler.post(() -> {
                leyendo = false;
                if (r.leido && !r.error.equals("null")) procesarLectura(r);
            });
        });
    }

    private void procesarLectura(PantallaLector.Lectura r) {
        String cuenta = prefs.getString(SecurePrefs.K_CF_ACCOUNT, "");
        String token = prefs.getString(SecurePrefs.K_CF_TOKEN, "");
        long ahora = System.currentTimeMillis();

        if (r.tipo == PantallaTipo.CHAT) {
            setEstado("Chat abierto con: " + r.nombre);
            Decision d = cerebro.decidirChat(r.conversacion, r.nombre, ahora);
            ejecutarDecision.ejecutar(d, r.conversacion, r.nombre, cuenta, token);
        } else {
            setEstado("Pantalla: " + r.tipo);
            Decision d = cerebro.decidirPantalla(r.tipo, r.hayBotonSiguiente);
            ejecutarDecision.ejecutar(d, "", "", cuenta, token);
        }
    }

    private void setErrorBurbuja(String error) { store.mutar(b -> b.errorBurbuja(error != null ? error : "")); }
    private void setEstado(String estado) { store.mutar(b -> b.estado(estado)); }
    private void actualizarBurbuja() { burbuja.actualizar(autoActivo(), cerebro.isEsperandoRespuesta()); }
}