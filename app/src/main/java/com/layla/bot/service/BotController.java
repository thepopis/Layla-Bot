package com.layla.bot.service;

import android.accessibilityservice.AccessibilityService;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;

import com.layla.bot.accessibility.AccessibilityChatGateway;
import com.layla.bot.accessibility.AccessibilityEventSource;
import com.layla.bot.accessibility.ChatReader;
import com.layla.bot.accessibility.ChatWriter;
import com.layla.bot.accessibility.ManitosController;
import com.layla.bot.accessibility.PantallaLector;
import com.layla.bot.data.IaRepository;
import com.layla.bot.data.SecurePrefs;
import com.layla.bot.domain.AutoResponder;
import com.layla.bot.domain.ChatParser;
import com.layla.bot.domain.PromptBuilder;
import com.layla.bot.domain.port.ChatGateway;
import com.layla.bot.ui.BubbleOverlay;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

public class BotController {
    private static final String TAG = "LaylaBot";
    private static final String PREFS_ANTIGUAS = "layla_bot_state";
    private static final long LATIDO_MS = 5000;

    private static final boolean VOLCAR_LISTA = true;
    private static final long VOLCADO_MIN_INTERVALO_MS = 3000;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final AccessibilityService service;
    private final SharedPreferences prefs;
    private final BotStatusStore store = BotStatusStore.get();
    private final PantallaLector lector;
    private final LecturaUseCase lecturaUseCase;
    private final BotEngine botEngine;
    private final BubbleOverlay burbuja;
    private final AccessibilityEventSource eventos = new AccessibilityEventSource(handler);
    private final ExecutorService hilo = Executors.newSingleThreadExecutor();

    private final SharedPreferences.OnSharedPreferenceChangeListener listenerPrefs =
            this::alCambiarPrefs;

    private final Runnable latido = new Runnable() {
        @Override
        public void run() {
            if (destruido) return;
            if (autoActivo()) {
                leerPantalla();
            }
            handler.postDelayed(this, LATIDO_MS);
        }
    };

    private boolean destruido = false;
    private boolean leyendo = false;
    private boolean lecturaPendiente = false;
    private int lecturas = 0;
    private String ultimaAccion = "-";
    private String ultimoVolcado = "";
    private long ultimoVolcadoMs = 0;
    private long ultimoLanzamientoRondaMs = 0;

    public BotController(AccessibilityService service) {
        this.service = service;
        prefs = SecurePrefs.get(service);

        ChatParser parser = new ChatParser();
        ChatReader reader = new ChatReader();
        ChatWriter writer = new ChatWriter(service, handler);
        ChatGateway chat = new AccessibilityChatGateway(service, reader, writer);
        IaRepository ia = new IaRepository();
        ResponderUseCase responder =
                new ResponderUseCase(ia, new PromptBuilder(), chat, handler);

        ManitosController manitos = new ManitosController(service, handler);

        botEngine = new BotEngine(new AutoResponder(parser), chat, responder,
                new DatasetRecorder(service), ia, manitos);
        lecturaUseCase = new LecturaUseCase(parser, store);
        lector = new PantallaLector(service, reader);

        burbuja = new BubbleOverlay(service, prefs,
                activo -> {
                    if (activo) botEngine.reset();
                    actualizarBurbuja();
                },
                error -> setErrorBurbuja(error));

        eventos.setListener(this::leerPantalla);
    }

    public void iniciar() {
        try {
            service.deleteSharedPreferences(PREFS_ANTIGUAS);
        } catch (Exception e) {
            Log.w(TAG, "No se pudo borrar " + PREFS_ANTIGUAS, e);
        }

        prefs.registerOnSharedPreferenceChangeListener(listenerPrefs);
        setErrorBurbuja("");
        store.mutar(b -> b
                .serviceActive(true)
                .estado("Servicio conectado. Abre un chat en Layla.")
                .diagnostico("esperando eventos de Layla"));
        handler.postDelayed(() -> burbuja.crear(), 500);
        handler.postDelayed(latido, LATIDO_MS);
    }

    public void detener() {
        destruido = true;
        handler.removeCallbacks(latido);
        eventos.detener();
        hilo.shutdownNow();
        burbuja.quitar();
        prefs.unregisterOnSharedPreferenceChangeListener(listenerPrefs);
        store.mutar(b -> b
                .serviceActive(false)
                .estado("Servicio desconectado."));
    }

    public void quitarBurbuja() {
        burbuja.quitar();
    }

    public void alEvento(AccessibilityEvent event) {
        eventos.alRecibirEvento(event);
    }

    public void reiniciar() {
        botEngine.reset();
    }

    // ---------------------------------------------------------------

    private boolean autoActivo() {
        return prefs.getBoolean(SecurePrefs.K_AUTO_ACTIVO, false);
    }

    private void alCambiarPrefs(SharedPreferences sp, String clave) {
        if (SecurePrefs.K_AUTO_ACTIVO.equals(clave)) {
            if (sp.getBoolean(SecurePrefs.K_AUTO_ACTIVO, false)) botEngine.reset();
            actualizarBurbuja();
        }
    }

    private void leerPantalla() {
        if (destruido) return;
        if (leyendo) {
            lecturaPendiente = true;
            return;
        }
        leyendo = true;

        try {
            hilo.execute(() -> {
                final PantallaLector.Lectura r = lector.leer();
                handler.post(() -> {
                    leyendo = false;
                    aplicarLectura(r);
                    if (lecturaPendiente && !destruido) {
                        lecturaPendiente = false;
                        eventos.reprogramar();
                    }
                });
            });
        } catch (RejectedExecutionException e) {
            leyendo = false;
        }
    }

    private void aplicarLectura(PantallaLector.Lectura r) {
        if (destruido) return;
        try {
            if (r.error != null) {
                Log.e(TAG, "Error al leer: " + r.error);
                setEstado("Error al leer: " + r.error);
                return;
            }
            if (!r.leido) {
                diagnostico(r.diagnostico);
                return;
            }

            lecturas++;
            String cuenta = prefs.getString(SecurePrefs.K_CF_ACCOUNT, "");
            String token = prefs.getString(SecurePrefs.K_CF_TOKEN, "");

            // ---- Chat abierto → procesar normalmente ----
            if (r.tipo == PantallaLector.PantallaTipo.CHAT) {
                diagnostico("chat abierto (" + r.nombre + ")");
                lecturaUseCase.procesar(r.conversacion);
                botEngine.procesar(r.conversacion, r.nombre, cuenta, token,
                        mensaje -> {
                            ultimaAccion = mensaje;
                            actualizarBurbuja();
                            diagnostico("auto");
                        });
                return;
            }

            // ---- Sin chat → delegar a procesarPantalla ----
            if (VOLCAR_LISTA && !autoActivo()) {
                volcarAlPortapapeles(r.pantalla);
            }

            if (!autoActivo()) {
                diagnostico("bot apagado, tipo=" + r.tipo);
                return;
            }

            diagnostico("pantalla tipo=" + r.tipo);
            botEngine.procesarPantalla(r.tipo, r.hayBotonSiguiente, cuenta, token,
                    mensaje -> {
                        ultimaAccion = mensaje;
                        actualizarBurbuja();
                        diagnostico("pantalla");
                    });

            // ---- Si estamos en manitos y no hay ronda en curso → lanzarla ----
            if (r.tipo == PantallaLector.PantallaTipo.BANDEJA_MANITOS) {
                long ahora = SystemClock.uptimeMillis();
                if (ahora - ultimoLanzamientoRondaMs > 45000L) {
                    ultimoLanzamientoRondaMs = ahora;
                    botEngine.lanzarRondaManitos(msg -> {
                        ultimaAccion = msg;
                        actualizarBurbuja();
                        diagnostico("manitos");
                    });
                }
            }

        } catch (Exception e) {
            Log.e(TAG, "Error al aplicar lectura", e);
            setEstado("Error al leer: " + e);
        }
    }

    private void volcarAlPortapapeles(String pantalla) {
        if (pantalla == null || pantalla.isEmpty()) return;
        if (pantalla.equals(ultimoVolcado)) return;
        long ahora = SystemClock.uptimeMillis();
        if (ahora - ultimoVolcadoMs < VOLCADO_MIN_INTERVALO_MS) return;

        try {
            ClipboardManager cm = (ClipboardManager)
                    service.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm == null) return;
            cm.setPrimaryClip(ClipData.newPlainText("layla-lista", pantalla));
            ultimoVolcado = pantalla;
            ultimoVolcadoMs = ahora;
            diagnostico("volcado copiado (" + pantalla.length() + " chars)");
        } catch (Exception e) {
            Log.w(TAG, "No se pudo copiar el volcado", e);
        }
    }

    private void setEstado(String estado) {
        store.mutar(b -> b.estado(estado));
    }

    private void setErrorBurbuja(String error) {
        final String e = error != null ? error : "";
        store.mutar(b -> b.errorBurbuja(e));
    }

    private void diagnostico(String detalle) {
        String hora = new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date());
        final String texto = "eventos: " + eventos.getEventos()
                + " · lecturas: " + lecturas
                + " · " + detalle
                + " · bot: " + ultimaAccion
                + " · " + hora;
        store.mutar(b -> b.diagnostico(texto));
    }

    private void actualizarBurbuja() {
        burbuja.actualizar(autoActivo(), botEngine.isEsperandoRespuesta());
    }
}