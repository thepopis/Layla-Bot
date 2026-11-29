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
import com.layla.bot.accessibility.ManitosRonda;
import com.layla.bot.accessibility.NodeUtils;
import com.layla.bot.data.IaRepository;
import com.layla.bot.data.SecurePrefs;
import com.layla.bot.domain.ChatParser;
import com.layla.bot.domain.PromptBuilder;
import com.layla.bot.service.AutoResponderUseCase;
import com.layla.bot.service.BotState;
import com.layla.bot.service.CooldownNombres;
import com.layla.bot.service.DatasetRecorder;
import com.layla.bot.service.LecturaUseCase;
import com.layla.bot.service.ResponderUseCase;
import com.layla.bot.ui.BubbleOverlay;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class LaylaAccessibilityService extends AccessibilityService {
    private static final String TAG = "LaylaBot";
    private static final long MAX_ESPERA_MS = 3000;

    private static LaylaAccessibilityService instance;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;
    private ChatReader chatReader;
    private ChatWriter chatWriter;
    private ChatParser chatParser;
    private BotState state;
    private LecturaUseCase lecturaUseCase;
    private ResponderUseCase responderUseCase;
    private DatasetRecorder datasetRecorder;
    private AutoResponderUseCase autoResponderUseCase;
    private IaRepository iaRepository;
    private BubbleOverlay bubbleOverlay;
    private CooldownNombres cooldown;

    private long primerEventoPendiente = 0;
    private int eventos = 0;
    private int lecturas = 0;
    private String ultimaAccion = "-";
    private long ultimoIntentoManitosMs = 0;
    private boolean rondaManitosEnCurso = false;

    private final SharedPreferences.OnSharedPreferenceChangeListener alCambiarPrefs =
            (sp, clave) -> {
                if (SecurePrefs.K_AUTO_ACTIVO.equals(clave)) {
                    if (sp.getBoolean(SecurePrefs.K_AUTO_ACTIVO, false) && autoResponderUseCase != null) {
                        autoResponderUseCase.reset();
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
            cooldown = new CooldownNombres(prefs);
            cooldown.limpiar();
            autoResponderUseCase = new AutoResponderUseCase(
                    chatReader, chatWriter, chatParser, responderUseCase,
                    datasetRecorder, iaRepository);

            bubbleOverlay = new BubbleOverlay(this, prefs,
                activo -> {
                    if (activo && autoResponderUseCase != null) autoResponderUseCase.reset();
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
        if (instance != null && instance.autoResponderUseCase != null) {
            instance.autoResponderUseCase.reset();
        }
    }

    private void leerPantalla() {
        primerEventoPendiente = 0;
        AccessibilityNodeInfo root = null;
        try {
            root = getRootInActiveWindow();
            if (root == null) {
                diagnostico("sin ventana activa");
                return;
            }
            if (!Config.LAYLA_PKG.equals(String.valueOf(root.getPackageName()))) {
                diagnostico("la ventana activa no es Layla");
                return;
            }

            lecturas++;
            state.setPantalla(chatReader.volcarPantalla(root));
            String conversacion = chatReader.leerConversacion(root);
            diagnostico(conversacion == null
                    ? "lista de chat NO encontrada"
                    : "lista de chat encontrada");
            lecturaUseCase.procesar(conversacion);

            intentarResponder(root, conversacion);
        } catch (Exception e) {
            Log.e(TAG, "Error al leer", e);
            state.setEstado("Error al leer: " + e);
        } finally {
            NodeUtils.recycle(root);
        }
    }

    private void intentarResponder(AccessibilityNodeInfo root, String conversacion) {
        if (!prefs.getBoolean(SecurePrefs.K_AUTO_ACTIVO, false)) return;
        if (autoResponderUseCase == null) return;

        String nombre = leerNombre(root);
        String cuenta = prefs.getString(SecurePrefs.K_CF_ACCOUNT, "");
        String token = prefs.getString(SecurePrefs.K_CF_TOKEN, "");

        // ¿Estamos en un chat abierto?
        if (conversacion != null) {
            // Flujo normal de auto-respuesta
            autoResponderUseCase.procesar(conversacion, nombre, cuenta, token,
                    mensaje -> {
                        ultimaAccion = mensaje;
                        actualizarBurbuja();
                        diagnostico("auto");
                    });
            return;
        }

        // No estamos en chat. ¿Está ll_next_unread disponible en algún chat?
        // Si NO hay chats abiertos y no hay ronda en curso, comprobamos si toca
        // lanzar una ronda de manitos.
        if (!rondaManitosEnCurso && !hayBotonSiguienteChat(root)) {
            long ahora = System.currentTimeMillis();
            if (ahora - ultimoIntentoManitosMs >= Config.ESPERA_ANTES_DE_MANITOS_MS) {
                ultimoIntentoManitosMs = ahora;
                lanzarRondaManitos();
            }
        }
    }

    /** Devuelve true si el botón ll_next_unread está presente en algún chat. */
    private boolean hayBotonSiguienteChat(AccessibilityNodeInfo root) {
        if (root == null) return false;
        List<AccessibilityNodeInfo> nodos = null;
        try {
            nodos = root.findAccessibilityNodeInfosByViewId(
                    Config.LAYLA_PKG + ":id/ll_next_unread");
            return nodos != null && !nodos.isEmpty();
        } finally {
            NodeUtils.recycleAll(nodos);
        }
    }

    /**
     * Lanza una ronda de manitos en la pantalla actual (debe ser "Nuevo"
     * o la lista de chats). Al terminar, vuelve al chat y verifica si apareció
     * el botón ll_next_unread. Si no, vuelve a lanzar otra ronda tras un tiempo.
     */
    private void lanzarRondaManitos() {
        if (rondaManitosEnCurso) return;
        rondaManitosEnCurso = true;
        diagnostico("lanzando ronda de manitos");

        // Si no estamos en la pantalla de "Nuevo" o lista, ir a ella: pulsar atrás
        // hasta llegar. Probamos con una pulsación de atrás y luego lanzamos.
        chatWriter.pulsarAtras();
        handler.postDelayed(() -> {
            ManitosRonda ronda = new ManitosRonda(
                    this, handler,
                    Config.MANITOS_POR_RONDA,
                    Config.ESPERA_ENTRE_MANITOS_MS);
            ronda.ejecutar((alMenosUna, motivo) -> {
                rondaManitosEnCurso = false;
                diagnostico("ronda manitos: " + motivo);
                if (alMenosUna) {
                    // Volver al chat y verificar
                    handler.postDelayed(() -> {
                        chatWriter.pulsarAtras();
                        handler.postDelayed(this::verificarChatYReanudar,
                                Config.ESPERA_DESPUES_DE_RONDA_MS);
                    }, 1000);
                } else {
                    // No se tocó nada: probablemente sin monedas o sin manitos.
                    // Volver al chat normal.
                    handler.postDelayed(() -> chatWriter.pulsarAtras(), 500);
                }
            });
        }, 500);
    }

    /** Vuelve a mirar si hay ll_next_unread. Si no, relanza ronda. */
    private void verificarChatYReanudar() {
        AccessibilityNodeInfo root = null;
        try {
            root = getRootInActiveWindow();
            if (root == null) {
                handler.postDelayed(this::verificarChatYReanudar, 2000);
                return;
            }
            if (hayBotonSiguienteChat(root)) {
                diagnostico("ll_next_unread vuelve a aparecer");
                return;
            }
            if (!prefs.getBoolean(SecurePrefs.K_AUTO_ACTIVO, false)) return;
            // Seguir con otra ronda
            handler.postDelayed(this::lanzarRondaManitos, Config.ESPERA_ANTES_DE_MANITOS_MS);
        } finally {
            NodeUtils.recycle(root);
        }
    }

    private String leerNombre(AccessibilityNodeInfo root) {
        List<AccessibilityNodeInfo> nodos =
                root.findAccessibilityNodeInfosByViewId(Config.LAYLA_PKG + ":id/tv_nickname");
        if (nodos == null || nodos.isEmpty()) return "";
        try {
            CharSequence t = nodos.get(0).getText();
            return t != null ? t.toString().trim() : "";
        } finally {
            NodeUtils.recycleAll(nodos);
        }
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
        boolean esperando = autoResponderUseCase != null
                && autoResponderUseCase.isEsperandoRespuesta();
        bubbleOverlay.actualizar(activo, esperando);
    }
}