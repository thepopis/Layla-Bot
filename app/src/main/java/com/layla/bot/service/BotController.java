package com.layla.bot.service;

import android.accessibilityservice.AccessibilityService;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;

import com.layla.bot.accessibility.AccessibilityEventSource;
import com.layla.bot.accessibility.ChatReader;
import com.layla.bot.accessibility.ChatWriter;
import com.layla.bot.accessibility.PantallaLector;
import com.layla.bot.data.IaRepository;
import com.layla.bot.data.SecurePrefs;
import com.layla.bot.domain.AutoResponder;
import com.layla.bot.domain.ChatParser;
import com.layla.bot.domain.PromptBuilder;
import com.layla.bot.ui.BubbleOverlay;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

/**
 * Conecta todas las piezas del bot. El servicio de accesibilidad
 * solo crea esto y le pasa los eventos.
 */
public class BotController {
    private static final String TAG = "LaylaBot";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final SharedPreferences prefs;
    private final BotState state;
    private final PantallaLector lector;
    private final LecturaUseCase lecturaUseCase;
    private final BotEngine botEngine;
    private final BubbleOverlay burbuja;
    private final AccessibilityEventSource eventos = new AccessibilityEventSource(handler);
    private final ExecutorService hilo = Executors.newSingleThreadExecutor();

    private final SharedPreferences.OnSharedPreferenceChangeListener listenerPrefs =
            this::alCambiarPrefs;

    // Solo se tocan desde el hilo principal
    private boolean destruido = false;
    private boolean leyendo = false;
    private boolean lecturaPendiente = false;
    private int lecturas = 0;
    private String ultimaAccion = "-";

    public BotController(AccessibilityService service) {
        prefs = SecurePrefs.get(service);
        state = new BotState(service);

        ChatParser parser = new ChatParser();
        ChatWriter writer = new ChatWriter(service, handler);
        IaRepository ia = new IaRepository();
        ResponderUseCase responder =
                new ResponderUseCase(ia, new PromptBuilder(), writer, handler);

        botEngine = new BotEngine(new AutoResponder(parser), writer, responder,
                new DatasetRecorder(service), ia);
        lecturaUseCase = new LecturaUseCase(parser, state);
        lector = new PantallaLector(service, new ChatReader());

        burbuja = new BubbleOverlay(service, prefs,
                activo -> {
                    if (activo) botEngine.reset();
                    actualizarBurbuja();
                },
                error -> state.setErrorBurbuja(error));

        eventos.setListener(this::leerPantalla);
    }

    public void iniciar() {
        prefs.registerOnSharedPreferenceChangeListener(listenerPrefs);
        state.setErrorBurbuja("");
        state.marcarServicioActivo(true);
        state.setDiagnostico("esperando eventos de Layla");
        handler.postDelayed(() -> burbuja.crear(), 500);
    }

    public void detener() {
        destruido = true;
        eventos.detener();
        hilo.shutdownNow();
        burbuja.quitar();
        prefs.unregisterOnSharedPreferenceChangeListener(listenerPrefs);
        state.marcarServicioActivo(false);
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

    public String informe() {
        return state.informe();
    }

    // ---------------------------------------------------------------

    private void alCambiarPrefs(SharedPreferences sp, String clave) {
        if (SecurePrefs.K_AUTO_ACTIVO.equals(clave)) {
            if (sp.getBoolean(SecurePrefs.K_AUTO_ACTIVO, false)) botEngine.reset();
            actualizarBurbuja();
        }
    }

    /** Hilo principal: reparte el trabajo al hilo lector. */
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

    /** Hilo principal: actualiza estado y decide si responder. */
    private void aplicarLectura(PantallaLector.Lectura r) {
        if (destruido) return;
        try {
            if (r.error != null) {
                Log.e(TAG, "Error al leer: " + r.error);
                state.setEstado("Error al leer: " + r.error);
                return;
            }
            if (!r.leido) {
                diagnostico(r.diagnostico);
                return;
            }

            lecturas++;
            diagnostico(r.conversacion == null
                    ? "lista de chat NO encontrada"
                    : "lista de chat encontrada");
            lecturaUseCase.procesar(r.conversacion);
            intentarResponder(r.nombre, r.conversacion);
        } catch (Exception e) {
            Log.e(TAG, "Error al aplicar lectura", e);
            state.setEstado("Error al leer: " + e);
        }
    }

    private void intentarResponder(String nombre, String conversacion) {
        if (!prefs.getBoolean(SecurePrefs.K_AUTO_ACTIVO, false)) return;

        String cuenta = prefs.getString(SecurePrefs.K_CF_ACCOUNT, "");
        String token = prefs.getString(SecurePrefs.K_CF_TOKEN, "");

        botEngine.procesar(conversacion, nombre, cuenta, token,
                mensaje -> {
                    ultimaAccion = mensaje;
                    actualizarBurbuja();
                    diagnostico("auto");
                });
    }

    private void diagnostico(String detalle) {
        String hora = new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date());
        state.setDiagnostico("eventos: " + eventos.getEventos()
                + " · lecturas: " + lecturas
                + " · " + detalle
                + " · bot: " + ultimaAccion
                + " · " + hora);
    }

    private void actualizarBurbuja() {
        boolean activo = prefs.getBoolean(SecurePrefs.K_AUTO_ACTIVO, false);
        burbuja.actualizar(activo, botEngine.isEsperandoRespuesta());
    }
}