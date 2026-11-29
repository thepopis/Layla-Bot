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
import com.layla.bot.domain.model.Mensaje;
import com.layla.bot.service.BotStatusStore;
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
    private BotStatusStore store;
    private LecturaUseCase lecturaUseCase;
    private ResponderUseCase responderUseCase;
    private DatasetRecorder datasetRecorder;
    private IaRepository iaRepository;
    private BubbleOverlay bubbleOverlay;
    private CooldownNombres cooldown;

    private long primerEventoPendiente = 0;
    private int eventos = 0;
    private int lecturas = 0;
    private String ultimaAccion = "-";

    private long ultimoIntentoManitosMs = 0;
    private boolean rondaManitosEnCurso = false;

    // Estado para evitar responder dos veces al mismo mensaje
    private String ultimaClaveRespondida = null;
    private String ultimoMensajeRespondido = null;
    private String chatActual = null;

    private final SharedPreferences.OnSharedPreferenceChangeListener alCambiarPrefs =
            (sp, clave) -> {
                if (SecurePrefs.K_AUTO_ACTIVO.equals(clave)) {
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

            store = BotStatusStore.get();
            store.mutar(b -> b.errorBurbuja(""));

            chatReader = new ChatReader();
            chatWriter = new ChatWriter(this, handler);
            chatParser = new ChatParser();
            lecturaUseCase = new LecturaUseCase(chatParser, store);
            iaRepository = new IaRepository();
            responderUseCase = new ResponderUseCase(
                    iaRepository, new PromptBuilder(), chatWriter, handler);
            datasetRecorder = new DatasetRecorder(this);
            cooldown = new CooldownNombres(prefs);
            cooldown.limpiar();

            bubbleOverlay = new BubbleOverlay(this, prefs,
                activo -> actualizarBurbuja(),
                error -> {
                    if (store != null) store.mutar(b -> b.errorBurbuja(error));
                }
            );

            eventos = 0;
            lecturas = 0;
            ultimaAccion = "-";
            store.mutar(b -> b
                    .serviceActive(true)
                    .estado("Servicio conectado. Abre un chat en Layla.")
                    .diagnostico("esperando eventos de Layla"));

            handler.postDelayed(() -> {
                if (bubbleOverlay != null) bubbleOverlay.crear();
            }, 500);

            Log.d(TAG, "onServiceConnected completado");
        } catch (Exception e) {
            String error = "onServiceConnected: " + e.getClass().getSimpleName() + ": " + e.getMessage();
            Log.e(TAG, error, e);
            if (store != null) store.mutar(b -> b.errorBurbuja(error));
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
        if (store != null) store.mutar(b -> b.serviceActive(false)
                .estado("Servicio desconectado."));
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
        if (instance == null || instance.store == null) return "Servicio no conectado aún.";
        // BotState.informe() ya no existe; devolvemos un informe mínimo para compatibilidad.
        com.layla.bot.domain.BotStatus s = instance.store.actual();
        return "ESTADO: " + s.estado + "\nDIAGNÓSTICO: " + s.diagnostico;
    }

    public static void reiniciarAutoResponder() {
        // Ya no hay AutoResponderUseCase; el servicio se reinicia solo en cada evento.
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
            String conversacion = chatReader.leerConversacion(root);
            diagnostico(conversacion == null
                    ? "lista de chat NO encontrada"
                    : "lista de chat encontrada");
            lecturaUseCase.procesar(conversacion);

            if (conversacion != null) {
                intentarResponder(root, conversacion);
            } else {
                // No estamos en chat: comprobar si toca ronda de manitos
                if (!rondaManitosEnCurso && !hayBotonSiguienteChat(root)) {
                    long ahora = System.currentTimeMillis();
                    if (ahora - ultimoIntentoManitosMs >= Config.ESPERA_ANTES_DE_MANITOS_MS) {
                        ultimoIntentoManitosMs = ahora;
                        lanzarRondaManitos();
                    }
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Error al leer", e);
            store.mutar(b -> b.estado("Error al leer: " + e));
        } finally {
            NodeUtils.recycle(root);
        }
    }

    private void intentarResponder(AccessibilityNodeInfo root, String conversacion) {
        if (!prefs.getBoolean(SecurePrefs.K_AUTO_ACTIVO, false)) return;
        if (responderUseCase == null) return;

        String nombre = leerNombre(root);
        String cuenta = prefs.getString(SecurePrefs.K_CF_ACCOUNT, "");
        String token = prefs.getString(SecurePrefs.K_CF_TOKEN, "");
        if (cuenta.isEmpty() || token.isEmpty()) return;

        List<Mensaje> mensajes = chatParser.parsear(conversacion);
        if (mensajes.isEmpty()) return;

        // Cambio de chat: resetear claves
        String chatId = nombre != null ? nombre : "";
        if (!chatId.equals(chatActual)) {
            chatActual = chatId;
            ultimaClaveRespondida = null;
            ultimoMensajeRespondido = null;
        }

        Mensaje ultimo = mensajes.get(mensajes.size() - 1);
        boolean ultimoEsEntrante = ultimo.esEntrante();

        if (ultimoEsEntrante) {
            // Comprobar cooldown por nombre
            if (!cooldown.puedeEscribir(nombre)) {
                diagnostico("cooldown activo para " + nombre);
                return;
            }

            String clave = mensajes.size() + "|" + ultimo.getTexto();
            if (clave.equals(ultimaClaveRespondida)) {
                return; // ya respondido
            }
            ultimaClaveRespondida = clave;
            ultimoMensajeRespondido = ultimo.getTexto();
            diagnostico("generando respuesta para: " + ultimo.getTexto());

            responderUseCase.responder(cuenta, token, nombre, conversacion,
                    ultimo.getTexto(),
                    () -> prefs.getBoolean(SecurePrefs.K_AUTO_ACTIVO, false),
                    resultado -> {
                        ultimaAccion = resultado;
                        cooldown.marcarEscrito(nombre);
                        String proveedor = iaRepository.getUltimoProveedor();
                        datasetRecorder.guardar(ultimo.getTexto(), resultado, nombre, proveedor);
                        actualizarBurbuja();
                        diagnostico("auto");
                    });
        } else {
            // Último es mío o desconocido: apertura proactiva si no hemos escrito aún
            if (ultimoMensajeRespondido != null) return;
            if (!cooldown.puedeEscribir(nombre)) return;

            diagnostico("generando apertura");
            responderUseCase.abrirConversacion(cuenta, token, nombre, conversacion,
                    () -> prefs.getBoolean(SecurePrefs.K_AUTO_ACTIVO, false),
                    resultado -> {
                        ultimaAccion = resultado;
                        cooldown.marcarEscrito(nombre);
                        String proveedor = iaRepository.getUltimoProveedor();
                        datasetRecorder.guardar("(apertura)", resultado, nombre, proveedor);
                        actualizarBurbuja();
                        diagnostico("apertura");
                    });
        }
    }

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

    private void lanzarRondaManitos() {
        if (rondaManitosEnCurso) return;
        rondaManitosEnCurso = true;
        diagnostico("lanzando ronda de manitos");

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
                    handler.postDelayed(() -> {
                        chatWriter.pulsarAtras();
                        handler.postDelayed(this::verificarChatYReanudar,
                                Config.ESPERA_DESPUES_DE_RONDA_MS);
                    }, 1000);
                } else {
                    handler.postDelayed(() -> chatWriter.pulsarAtras(), 500);
                }
            });
        }, 500);
    }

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
        store.mutar(b -> b.diagnostico("eventos: " + eventos
                + " · lecturas: " + lecturas
                + " · " + detalle
                + " · bot: " + ultimaAccion
                + " · " + hora));
    }

    private void actualizarBurbuja() {
        if (bubbleOverlay == null) return;
        boolean activo = prefs.getBoolean(SecurePrefs.K_AUTO_ACTIVO, false);
        boolean esperando = false;
        bubbleOverlay.actualizar(activo, esperando);
    }
}