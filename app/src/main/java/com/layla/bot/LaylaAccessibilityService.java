package com.layla.bot;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import com.layla.bot.accessibility.ChatReader;
import com.layla.bot.accessibility.ChatWriter;
import com.layla.bot.accessibility.Config;
import com.layla.bot.accessibility.NodeUtils;
import com.layla.bot.data.IaRepository;
import com.layla.bot.data.SecurePrefs;
import com.layla.bot.domain.AutoResponder;
import com.layla.bot.domain.ChatParser;
import com.layla.bot.domain.PromptBuilder;
import com.layla.bot.service.BotEngine;
import com.layla.bot.service.BotState;
import com.layla.bot.service.DatasetRecorder;
import com.layla.bot.service.LecturaUseCase;
import com.layla.bot.service.ResponderUseCase;
import com.layla.bot.ui.BubbleOverlay;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

public class LaylaAccessibilityService extends AccessibilityService {
    private static final String TAG = "LaylaBot";
    private static final long MAX_ESPERA_MS = 3000;

    private static LaylaAccessibilityService instance;

    /** Foto de lo que se leyó de la pantalla. Se crea en el hilo lector. */
    private static final class Lectura {
        boolean leido = false;
        String diagnostico;   // motivo si no se pudo leer
        String pantalla;
        String conversacion;
        String nombre = "";
        String error;
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;
    private ChatReader chatReader;
    private ChatWriter chatWriter;
    private ChatParser chatParser;
    private BotState state;
    private LecturaUseCase lecturaUseCase;
    private ResponderUseCase responderUseCase;
    private DatasetRecorder datasetRecorder;
    private BotEngine botEngine;
    private IaRepository iaRepository;
    private BubbleOverlay bubbleOverlay;

    private ExecutorService lector;
    private boolean destruido = false;

    // Solo se tocan desde el hilo principal
    private boolean leyendo = false;
    private boolean lecturaPendiente = false;
    private long primerEventoPendiente = 0;
    private int eventos = 0;
    private int lecturas = 0;
    private String ultimaAccion = "-";

    private final SharedPreferences.OnSharedPreferenceChangeListener alCambiarPrefs =
            (sp, clave) -> {
                if (SecurePrefs.K_AUTO_ACTIVO.equals(clave)) {
                    if (sp.getBoolean(SecurePrefs.K_AUTO_ACTIVO, false) && botEngine != null) {
                        botEngine.reset();
                    }
                    actualizarBurbuja();
                }
            };

    private final Runnable leer = () -> leerPantalla();

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        try {
            instance = this;
            destruido = false;
            leyendo = false;
            lecturaPendiente = false;

            if (lector != null) lector.shutdownNow();
            lector = Executors.newSingleThreadExecutor();

            prefs = SecurePrefs.get(this);
            prefs.registerOnSharedPreferenceChangeListener(alCambiarPrefs);

            state = new BotState(this);
            state.setErrorBurbuja("");

            chatReader = new ChatReader();
            chatWriter = new ChatWriter(this, handler);
            chatParser = new ChatParser();
            lecturaUseCase = new LecturaUseCase(chatParser, state);
            iaRepository = new IaRepository();
            responderUseCase = new ResponderUseCase(
                    iaRepository, new PromptBuilder(), chatWriter, handler);
            datasetRecorder = new DatasetRecorder(this);
            botEngine = new BotEngine(
                    new AutoResponder(chatParser), chatWriter, responderUseCase,
                    datasetRecorder, iaRepository);

            bubbleOverlay = new BubbleOverlay(this, prefs,
                activo -> {
                    if (activo && botEngine != null) botEngine.reset();
                    actualizarBurbuja();
                },
                error -> {
                    if (state != null) state.setErrorBurbuja(error);
                }
            );

            eventos = 0;
            lecturas = 0;
            ultimaAccion = "-";
            state.marcarServicioActivo(true);
            state.setDiagnostico("esperando eventos de Layla");

            handler.postDelayed(() -> {
                if (bubbleOverlay != null) bubbleOverlay.crear();
            }, 500);

            Log.d(TAG, "onServiceConnected completado");
        } catch (Exception e) {
            String error = "onServiceConnected: " + e.getClass().getSimpleName() + ": " + e.getMessage();
            Log.e(TAG, error, e);
            if (state != null) state.setErrorBurbuja(error);
        }
    }

    @Override
    public boolean onUnbind(Intent intent) {
        if (bubbleOverlay != null) bubbleOverlay.quitar();
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        destruido = true;
        handler.removeCallbacks(leer);
        if (lector != null) lector.shutdownNow();
        if (bubbleOverlay != null) bubbleOverlay.quitar();
        if (prefs != null) prefs.unregisterOnSharedPreferenceChangeListener(alCambiarPrefs);
        if (state != null) state.marcarServicioActivo(false);
        instance = null;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || event.getPackageName() == null) return;
        if (!Config.LAYLA_PKG.equals(event.getPackageName().toString())) return;

        eventos++;
        long ahora = SystemClock.uptimeMillis();
        if (primerEventoPendiente == 0) primerEventoPendiente = ahora;

        long espera = (ahora - primerEventoPendiente >= MAX_ESPERA_MS)
                ? 0
                : Config.DEBOUNCE_MS;

        handler.removeCallbacks(leer);
        handler.postDelayed(leer, espera);
    }

    @Override
    public void onInterrupt() {}

    public static String informe() {
        if (instance == null || instance.state == null) return "Servicio no conectado aún.";
        return instance.state.informe();
    }

    public static void reiniciarAutoResponder() {
        if (instance != null && instance.botEngine != null) {
            instance.botEngine.reset();
        }
    }

    // ---------------------------------------------------------------
    // Lectura: el trabajo pesado va en el hilo lector, el resultado vuelve al principal
    // ---------------------------------------------------------------

    /** Se ejecuta en el hilo principal. Solo reparte el trabajo. */
    private void leerPantalla() {
        primerEventoPendiente = 0;
        if (destruido || lector == null) return;

        if (leyendo) {
            lecturaPendiente = true;
            return;
        }
        leyendo = true;

        try {
            lector.execute(() -> {
                final Lectura resultado = leerEnSegundoPlano();
                handler.post(() -> {
                    leyendo = false;
                    aplicarLectura(resultado);
                    if (lecturaPendiente && !destruido) {
                        lecturaPendiente = false;
                        handler.removeCallbacks(leer);
                        handler.postDelayed(leer, Config.DEBOUNCE_MS);
                    }
                });
            });
        } catch (RejectedExecutionException e) {
            leyendo = false;
        }
    }

    /** Se ejecuta en el hilo lector. No toca estado, ni burbuja, ni UI. */
    private Lectura leerEnSegundoPlano() {
        Lectura r = new Lectura();
        AccessibilityNodeInfo root = null;
        try {
            root = getRootInActiveWindow();
            if (root == null) {
                r.diagnostico = "sin ventana activa";
                return r;
            }
            if (!Config.LAYLA_PKG.equals(String.valueOf(root.getPackageName()))) {
                r.diagnostico = "la ventana activa no es Layla";
                return r;
            }
            r.pantalla = chatReader.volcarPantalla(root);
            r.conversacion = chatReader.leerConversacion(root);
            r.nombre = chatReader.leerNombreUsuario(root);
            r.leido = true;
        } catch (Exception e) {
            r.error = String.valueOf(e);
        } finally {
            NodeUtils.recycle(root);
        }
        return r;
    }

    /** Se ejecuta en el hilo principal. */
    private void aplicarLectura(Lectura r) {
        if (destruido || state == null) return;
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
            state.setPantalla(r.pantalla);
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
        if (botEngine == null) return;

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
        state.setDiagnostico("eventos: " + eventos
                + " · lecturas: " + lecturas
                + " · " + detalle
                + " · bot: " + ultimaAccion
                + " · " + hora);
    }

    private void actualizarBurbuja() {
        if (bubbleOverlay == null) return;
        boolean activo = prefs.getBoolean(SecurePrefs.K_AUTO_ACTIVO, false);
        boolean esperando = botEngine != null && botEngine.isEsperandoRespuesta();
        bubbleOverlay.actualizar(activo, esperando);
    }
}