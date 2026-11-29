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
import com.layla.bot.accessibility.DetectorCarteles;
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
    private static final long TICK_MS = 2000;
    private static final long ESPERA_TRAS_RESPONDER_MS = 5000;
    private static final long ESPERA_TRAS_SIGUIENTE_MS = 4000;
    private static final long COOLDOWN_MINIMO_RONDA_MS = 30000;
    private static final long TIMEOUT_RESPUESTA_MS = 90000;
    private static final long TIMEOUT_MINIMO_RONDA_MS = 120000;
    private static final int MAX_FALLOS_LECTURA = 3;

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
    private DetectorCarteles detectorCarteles;

    private int eventos = 0;
    private int lecturas = 0;
    private String ultimaAccion = "-";

    // Evitar responder dos veces al mismo mensaje
    private String ultimaClaveRespondida = null;
    private String ultimoMensajeRespondido = null;
    private String chatActual = null;

    // Rondas de manitos
    private boolean rondaManitosEnCurso = false;
    private long ultimoIntentoManitosMs = 0;

    // Espera activa tras responder (para no spamear)
    private long ultimaRespuestaMs = 0;

    // Control del bucle y de las tareas asíncronas
    private boolean servicioConectado = false;
    private boolean autoAnterior = false;
    private boolean respuestaEnCurso = false;
    private long inicioRespuestaMs = 0;
    private volatile int respuestaId = 0; // invalida generaciones viejas
    private long inicioRondaMs = 0;
    private int rondaId = 0;              // invalida rondas viejas
    private long ultimoSiguienteMs = 0;
    private int fallosLectura = 0;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            try {
                ejecutarTick();
            } catch (Exception e) {
                Log.e(TAG, "Error en tick", e);
            } finally {
                // El bucle sigue aunque auto esté apagado: así detecta la activación
                // aunque el listener de preferencias no llegue a dispararse.
                if (servicioConectado) {
                    handler.removeCallbacks(this);
                    handler.postDelayed(this, TICK_MS);
                }
            }
        }
    };

    private final SharedPreferences.OnSharedPreferenceChangeListener alCambiarPrefs =
            (sp, clave) -> {
                if (SecurePrefs.K_AUTO_ACTIVO.equals(clave)) {
                    arrancarTick(); // aplica el cambio de inmediato (on u off)
                    actualizarBurbuja();
                }
            };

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
            detectorCarteles = new DetectorCarteles();

            bubbleOverlay = new BubbleOverlay(this, prefs,
                activo -> {
                    arrancarTick();
                    actualizarBurbuja();
                },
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
                    .diagnostico("esperando primer tick"));

            handler.postDelayed(() -> {
                if (bubbleOverlay != null) bubbleOverlay.crear();
            }, 500);

            servicioConectado = true;
            arrancarTick();

            Log.d(TAG, "onServiceConnected completado");
        } catch (Exception e) {
            String error = "onServiceConnected: " + e.getClass().getSimpleName() + ": " + e.getMessage();
            Log.e(TAG, error, e);
            if (store != null) store.mutar(b -> b.errorBurbuja(error));
        }
    }

    @Override
    public boolean onUnbind(Intent intent) {
        servicioConectado = false;
        respuestaId++;
        rondaId++;
        handler.removeCallbacksAndMessages(null);
        if (bubbleOverlay != null) bubbleOverlay.quitar();
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        servicioConectado = false;
        respuestaId++;
        rondaId++;
        handler.removeCallbacksAndMessages(null);
        if (bubbleOverlay != null) bubbleOverlay.quitar();
        if (prefs != null) prefs.unregisterOnSharedPreferenceChangeListener(alCambiarPrefs);
        if (store != null) store.mutar(b -> b.serviceActive(false).estado("Servicio desconectado."));
        instance = null;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || event.getPackageName() == null) return;
        if (!Config.LAYLA_PKG.equals(event.getPackageName().toString())) return;
        eventos++;
    }

    @Override
    public void onInterrupt() {}

    public static String informe() {
        if (instance == null || instance.store == null) return "Servicio no conectado aún.";
        com.layla.bot.domain.BotStatus s = instance.store.actual();
        return "ESTADO: " + s.estado + "\nDIAGNÓSTICO: " + s.diagnostico;
    }

    public static void reiniciarAutoResponder() {
        // No-op
    }

    private void arrancarTick() {
        handler.removeCallbacks(tick);
        handler.post(tick);
    }

    private boolean autoActivo() {
        return prefs != null && prefs.getBoolean(SecurePrefs.K_AUTO_ACTIVO, false);
    }

    private void reiniciarEstado() {
        respuestaId++;
        respuestaEnCurso = false;
        ultimaClaveRespondida = null;
        ultimoMensajeRespondido = null;
        chatActual = null;
        ultimaRespuestaMs = 0;
        ultimoSiguienteMs = 0;
        fallosLectura = 0;
        // rondaManitosEnCurso no se toca: la ronda en marcha termina o vence sola
    }

    private void ejecutarTick() {
        boolean activo = autoActivo();
        if (activo != autoAnterior) {
            autoAnterior = activo;
            reiniciarEstado();
            diagnostico(activo ? "auto activado" : "auto desactivado");
            actualizarBurbuja();
        }
        if (!activo) return;

        long ahora = System.currentTimeMillis();

        // Mientras corre la ronda, el tick no toca la pantalla
        if (rondaManitosEnCurso) {
            long timeoutRonda = Math.max(TIMEOUT_MINIMO_RONDA_MS,
                    2L * Config.MANITOS_POR_RONDA * Config.ESPERA_ENTRE_MANITOS_MS + 60000L);
            if (ahora - inicioRondaMs < timeoutRonda) return;
            rondaId++;
            rondaManitosEnCurso = false;
            ultimoIntentoManitosMs = ahora;
            diagnostico("ronda manitos sin respuesta, se libera");
        }

        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) {
            diagnostico("sin ventana activa");
            return;
        }

        try {
            String pkg = String.valueOf(root.getPackageName());
            if (!Config.LAYLA_PKG.equals(pkg)) {
                diagnostico("ventana no es Layla (" + pkg + ")");
                return;
            }

            // 1) Detectar cartel
            DetectorCarteles.Resultado cartel = detectorCarteles.detectar(root);
            if (cartel.tipo == DetectorCarteles.Tipo.SIN_MONEDAS) {
                diagnostico("sin monedas detectado");
                return; // no hacer nada, esperar
            }
            if (cartel.tipo == DetectorCarteles.Tipo.ERROR_RED) {
                diagnostico("error de red detectado");
                return;
            }
            if (cartel.tipo == DetectorCarteles.Tipo.BANNER) {
                if (cartel.nodoCerrar != null) {
                    cartel.nodoCerrar.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                }
                // seguir
            }

            // Mientras se genera/escribe una respuesta no se cambia de pantalla
            if (respuestaEnCurso) {
                if (ahora - inicioRespuestaMs < TIMEOUT_RESPUESTA_MS) return;
                respuestaId++;
                respuestaEnCurso = false;
                ultimaClaveRespondida = null;
                ultimoMensajeRespondido = null;
                diagnostico("la respuesta no terminó a tiempo, se reintentará");
            }

            // Dar tiempo a que cambie la pantalla tras pulsar "siguiente"
            if (ahora - ultimoSiguienteMs < ESPERA_TRAS_SIGUIENTE_MS) return;

            // 2) ¿Hay chat abierto?
            String conversacion = chatReader.leerConversacion(root);
            String nombre = leerNombre(root);

            if (conversacion != null && !conversacion.isEmpty()) {
                // Estamos en un chat
                lecturas++;
                lecturaUseCase.procesar(conversacion);
                procesarChatAbierto(root, conversacion, nombre);
            } else {
                // No se leyó conversación: puede ser lista/"Nuevo" o un fallo puntual
                if (!falloLecturaConfirmado()) return;
                siguienteChatOManitos(root, "sin conversación legible");
            }
        } finally {
            NodeUtils.recycle(root);
        }
    }

    private void procesarChatAbierto(AccessibilityNodeInfo root, String conversacion, String nombre) {
        List<Mensaje> mensajes = chatParser.parsear(conversacion);
        if (mensajes.isEmpty()) {
            // Chat vacío o sin mensajes legibles
            if (!falloLecturaConfirmado()) return;
            siguienteChatOManitos(root, "chat sin mensajes");
            return;
        }
        fallosLectura = 0;

        String chatId = nombre != null ? nombre : "";
        if (!chatId.equals(chatActual)) {
            chatActual = chatId;
            ultimaClaveRespondida = null;
            ultimoMensajeRespondido = null;
        }

        Mensaje ultimo = mensajes.get(mensajes.size() - 1);
        boolean ultimoEsEntrante = ultimo.esEntrante();

        // Acaba de responder: esperar a que el mensaje propio aparezca en pantalla
        if (System.currentTimeMillis() - ultimaRespuestaMs < ESPERA_TRAS_RESPONDER_MS) {
            return;
        }

        if (ultimoEsEntrante) {
            String clave = claveDe(mensajes);
            if (clave.equals(ultimaClaveRespondida)) {
                // Ya respondimos a este mensaje. Ver si hay siguiente chat o manitos.
                siguienteChatOManitos(root, "ya respondido");
                return;
            }
            if (!cooldown.puedeEscribir(nombre)) {
                diagnostico("cooldown activo: " + nombre);
                // cooldown: saltar al siguiente chat si lo hay
                siguienteChatOManitos(root, "cooldown");
                return;
            }
            String cuenta = prefs.getString(SecurePrefs.K_CF_ACCOUNT, "");
            String token = prefs.getString(SecurePrefs.K_CF_TOKEN, "");
            if (cuenta.isEmpty() || token.isEmpty()) {
                // No marcar la clave: se responderá cuando se guarden las claves
                diagnostico("faltan claves de Cloudflare");
                return;
            }
            ultimaClaveRespondida = clave;
            ultimoMensajeRespondido = ultimo.getTexto();
            diagnostico("generando respuesta para: " + ultimo.getTexto());
            int miId = iniciarRespuesta();
            try {
                responderUseCase.responder(cuenta, token, nombre, conversacion, ultimo.getTexto(),
                        () -> miId == respuestaId && autoActivo(),
                        resultado -> {
                            if (miId != respuestaId) return;
                            finalizarRespuesta();
                            ultimaAccion = resultado;
                            cooldown.marcarEscrito(nombre);
                            String proveedor = iaRepository.getUltimoProveedor();
                            datasetRecorder.guardar(ultimo.getTexto(), resultado, nombre, proveedor);
                            actualizarBurbuja();
                            diagnostico("auto");
                        });
            } catch (RuntimeException e) {
                respuestaEnCurso = false;
                ultimaClaveRespondida = null;
                throw e;
            }
        } else {
            // Último es mío. ¿Hay pendientes?
            if (hayBotonSiguienteChat(root)) {
                pulsarSiguienteChat();
                return;
            }
            // Sin pendientes: intentar apertura proactiva solo una vez por chat
            if (ultimoMensajeRespondido != null) {
                intentarRondaManitos(root, "último mío, ya abrí, sin pendientes");
                return;
            }
            if (!cooldown.puedeEscribir(nombre)) {
                intentarRondaManitos(root, "cooldown apertura sin pendientes");
                return;
            }
            String cuenta = prefs.getString(SecurePrefs.K_CF_ACCOUNT, "");
            String token = prefs.getString(SecurePrefs.K_CF_TOKEN, "");
            if (cuenta.isEmpty() || token.isEmpty()) {
                diagnostico("faltan claves de Cloudflare");
                return;
            }
            ultimoMensajeRespondido = "(apertura)";
            diagnostico("generando apertura");
            int miId = iniciarRespuesta();
            try {
                responderUseCase.abrirConversacion(cuenta, token, nombre, conversacion,
                        () -> miId == respuestaId && autoActivo(),
                        resultado -> {
                            if (miId != respuestaId) return;
                            finalizarRespuesta();
                            ultimaAccion = resultado;
                            cooldown.marcarEscrito(nombre);
                            String proveedor = iaRepository.getUltimoProveedor();
                            datasetRecorder.guardar("(apertura)", resultado, nombre, proveedor);
                            actualizarBurbuja();
                            diagnostico("apertura");
                        });
            } catch (RuntimeException e) {
                respuestaEnCurso = false;
                ultimoMensajeRespondido = null;
                throw e;
            }
        }
    }

    private int iniciarRespuesta() {
        respuestaEnCurso = true;
        inicioRespuestaMs = System.currentTimeMillis();
        return ++respuestaId;
    }

    private void finalizarRespuesta() {
        respuestaEnCurso = false;
        ultimaRespuestaMs = System.currentTimeMillis();
    }

    // Clave estable: autor + texto de los dos últimos mensajes (no depende de cuántos se ven)
    private String claveDe(List<Mensaje> mensajes) {
        StringBuilder clave = new StringBuilder();
        for (int i = Math.max(0, mensajes.size() - 2); i < mensajes.size(); i++) {
            Mensaje m = mensajes.get(i);
            clave.append(m.esEntrante() ? "E:" : "P:").append(m.getTexto()).append('\n');
        }
        return clave.toString();
    }

    // true solo tras varios ticks seguidos sin poder leer
    private boolean falloLecturaConfirmado() {
        fallosLectura++;
        if (fallosLectura < MAX_FALLOS_LECTURA) {
            diagnostico("lectura fallida " + fallosLectura + "/" + MAX_FALLOS_LECTURA);
            return false;
        }
        return true;
    }

    private void siguienteChatOManitos(AccessibilityNodeInfo root, String motivo) {
        if (hayBotonSiguienteChat(root)) pulsarSiguienteChat();
        else intentarRondaManitos(root, motivo + ", sin pendientes");
    }

    private void pulsarSiguienteChat() {
        ultimoSiguienteMs = System.currentTimeMillis();
        fallosLectura = 0;
        chatWriter.pulsarSiguienteChat(resultado -> diagnostico("siguiente: " + resultado));
    }

    private void intentarRondaManitos(AccessibilityNodeInfo root, String motivo) {
        if (rondaManitosEnCurso || respuestaEnCurso) return;
        long ahora = System.currentTimeMillis();
        long espera = Math.max(COOLDOWN_MINIMO_RONDA_MS, Config.ESPERA_ANTES_DE_MANITOS_MS);
        if (ahora - ultimoIntentoManitosMs < espera) {
            diagnostico("esperando para otra ronda: " + motivo);
            return;
        }
        ultimoIntentoManitosMs = ahora;
        inicioRondaMs = ahora;
        rondaManitosEnCurso = true;
        int miRonda = ++rondaId;
        diagnostico("lanzando ronda manitos: " + motivo);

        // Salir del chat si estamos dentro
        String conversacion = chatReader.leerConversacion(root);
        if (conversacion != null && !conversacion.isEmpty()) {
            chatWriter.pulsarAtras();
        }

        handler.postDelayed(() -> {
            if (miRonda != rondaId) return;
            if (!autoActivo()) {
                rondaManitosEnCurso = false;
                return;
            }
            try {
                ManitosRonda ronda = new ManitosRonda(
                        this, handler,
                        Config.MANITOS_POR_RONDA,
                        Config.ESPERA_ENTRE_MANITOS_MS);
                ronda.ejecutar((alMenosUna, motivoFin) -> {
                    if (miRonda != rondaId) return;
                    diagnostico("ronda manitos: " + motivoFin);
                    if (alMenosUna) {
                        handler.postDelayed(() -> {
                            if (miRonda != rondaId) return;
                            if (autoActivo()) chatWriter.pulsarAtras();
                            terminarRonda();
                        }, 1000);
                    } else {
                        terminarRonda();
                    }
                });
            } catch (RuntimeException e) {
                Log.e(TAG, "Error en ronda manitos", e);
                terminarRonda();
            }
        }, 800);
    }

    private void terminarRonda() {
        rondaManitosEnCurso = false;
        ultimoIntentoManitosMs = System.currentTimeMillis(); // el cooldown cuenta desde el final
        fallosLectura = 0;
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
        store.mutar(b -> b.diagnostico("tick · " + detalle + " · bot: " + ultimaAccion + " · " + hora));
    }

    private void actualizarBurbuja() {
        if (bubbleOverlay == null) return;
        boolean activo = prefs.getBoolean(SecurePrefs.K_AUTO_ACTIVO, false);
        bubbleOverlay.actualizar(activo, false);
    }
}