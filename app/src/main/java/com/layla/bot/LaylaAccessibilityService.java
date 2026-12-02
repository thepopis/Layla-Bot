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
import com.layla.bot.accessibility.TreeDumper;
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

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class LaylaAccessibilityService extends AccessibilityService {
    private static final String TAG = "LaylaBot";
    private static final long TICK_MS = 2000;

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

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            try {
                ejecutarTick();
            } catch (Exception e) {
                Log.e(TAG, "Error en tick", e);
            } finally {
                if (prefs != null) {
                    boolean auto = prefs.getBoolean(SecurePrefs.K_AUTO_ACTIVO, false);
                    boolean espia = prefs.getBoolean(Config.K_MODO_ESPIA, false);
                    if (auto || espia) {
                        handler.postDelayed(this, TICK_MS);
                    }
                }
            }
        }
    };

    private final SharedPreferences.OnSharedPreferenceChangeListener alCambiarPrefs =
            (sp, clave) -> {
                if (SecurePrefs.K_AUTO_ACTIVO.equals(clave)) {
                    boolean activo = sp.getBoolean(SecurePrefs.K_AUTO_ACTIVO, false);
                    if (activo) {
                        arrancarTick();
                    } else {
                        pararTick();
                    }
                    actualizarBurbuja();
                } else if (Config.K_MODO_ESPIA.equals(clave)) {
                    boolean espia = sp.getBoolean(Config.K_MODO_ESPIA, false);
                    if (espia) {
                        arrancarTick();
                    } else {
                        boolean auto = sp.getBoolean(SecurePrefs.K_AUTO_ACTIVO, false);
                        if (!auto) pararTick();
                    }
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
                    if (activo) arrancarTick(); else pararTick();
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

            if (prefs.getBoolean(SecurePrefs.K_AUTO_ACTIVO, false)
                    || prefs.getBoolean(Config.K_MODO_ESPIA, false)) {
                arrancarTick();
            }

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
        pararTick();
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        pararTick();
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

    private void pararTick() {
        handler.removeCallbacks(tick);
    }

    private void ejecutarTick() {
        // ---- MODO ESPÍA: solo volcar Layla, nunca actuar ni volcar tu propia app ----
        if (prefs.getBoolean(Config.K_MODO_ESPIA, false)) {
            AccessibilityNodeInfo rootEspia = getRootInActiveWindow();
            if (rootEspia != null) {
                try {
                    String pkgEspia = String.valueOf(rootEspia.getPackageName());
                    if (Config.LAYLA_PKG.equals(pkgEspia)) {
                        String dump = TreeDumper.dump(rootEspia);
                        guardarDumpEnArchivo(dump);
                        diagnostico("espía · volcado Layla (" + dump.length() + " chars)");
                    } else {
                        // Es tu app u otra: no ensuciar el archivo
                        diagnostico("espía · ignorado pkg=" + pkgEspia);
                    }
                } finally {
                    NodeUtils.recycle(rootEspia);
                }
            } else {
                diagnostico("espía · sin ventana activa");
            }
            return;
        }

        if (!prefs.getBoolean(SecurePrefs.K_AUTO_ACTIVO, false)) return;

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
                return;
            }
            if (cartel.tipo == DetectorCarteles.Tipo.ERROR_RED) {
                diagnostico("error de red detectado");
                return;
            }
            if (cartel.tipo == DetectorCarteles.Tipo.BANNER) {
                if (cartel.nodoCerrar != null) {
                    cartel.nodoCerrar.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                }
            }

            // 2) ¿Hay chat abierto?
            String conversacion = chatReader.leerConversacion(root);
            String nombre = leerNombre(root);

            if (conversacion != null && !conversacion.isEmpty()) {
                lecturas++;
                lecturaUseCase.procesar(conversacion);
                procesarChatAbierto(root, conversacion, nombre);
            } else {
                if (hayBotonSiguienteChat(root)) {
                    diagnostico("fuera de chat con ll_next_unread disponible");
                } else {
                    intentarRondaManitos(root, "fuera de chat, sin ll_next_unread");
                }
            }
        } finally {
            NodeUtils.recycle(root);
        }
    }

    private void procesarChatAbierto(AccessibilityNodeInfo root, String conversacion, String nombre) {
        List<Mensaje> mensajes = chatParser.parsear(conversacion);
        if (mensajes.isEmpty()) {
            if (!hayBotonSiguienteChat(root)) {
                intentarRondaManitos(root, "chat sin mensajes");
            }
            return;
        }

        String chatId = nombre != null ? nombre : "";
        if (!chatId.equals(chatActual)) {
            chatActual = chatId;
            ultimaClaveRespondida = null;
            ultimoMensajeRespondido = null;
        }

        Mensaje ultimo = mensajes.get(mensajes.size() - 1);
        boolean ultimoEsEntrante = ultimo.esEntrante();

        if (ultimoEsEntrante) {
            if (!cooldown.puedeEscribir(nombre)) {
                diagnostico("cooldown activo: " + nombre);
                if (hayBotonSiguienteChat(root)) pulsarSiguienteChat();
                else intentarRondaManitos(root, "cooldown sin pendientes");
                return;
            }
            String clave = mensajes.size() + "|" + ultimo.getTexto();
            if (clave.equals(ultimaClaveRespondida)) {
                if (System.currentTimeMillis() - ultimaRespuestaMs < 5000) {
                    return;
                }
                if (hayBotonSiguienteChat(root)) pulsarSiguienteChat();
                else intentarRondaManitos(root, "ya respondido, sin pendientes");
                return;
            }
            ultimaClaveRespondida = clave;
            ultimoMensajeRespondido = ultimo.getTexto();
            String cuenta = prefs.getString(SecurePrefs.K_CF_ACCOUNT, "");
            String token = prefs.getString(SecurePrefs.K_CF_TOKEN, "");
            if (cuenta.isEmpty() || token.isEmpty()) {
                diagnostico("faltan claves de Cloudflare");
                return;
            }
            diagnostico("generando respuesta para: " + ultimo.getTexto());
            ultimaRespuestaMs = System.currentTimeMillis();
            responderUseCase.responder(cuenta, token, nombre, conversacion, ultimo.getTexto(),
                    () -> prefs.getBoolean(SecurePrefs.K_AUTO_ACTIVO, false),
                    resultado -> {
                        ultimaAccion = resultado;
                        cooldown.marcarEscrito(nombre);
                        String proveedor = iaRepository.getUltimoProveedor();
                        datasetRecorder.guardar(ultimo.getTexto(), resultado, nombre, proveedor);
                        actualizarBurbuja();
                        diagnostico("auto");
                        ultimaRespuestaMs = System.currentTimeMillis();
                    });
        } else {
            if (hayBotonSiguienteChat(root)) {
                pulsarSiguienteChat();
                return;
            }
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
            if (cuenta.isEmpty() || token.isEmpty()) return;
            diagnostico("generando apertura");
            ultimaRespuestaMs = System.currentTimeMillis();
            responderUseCase.abrirConversacion(cuenta, token, nombre, conversacion,
                    () -> prefs.getBoolean(SecurePrefs.K_AUTO_ACTIVO, false),
                    resultado -> {
                        ultimaAccion = resultado;
                        cooldown.marcarEscrito(nombre);
                        String proveedor = iaRepository.getUltimoProveedor();
                        datasetRecorder.guardar("(apertura)", resultado, nombre, proveedor);
                        actualizarBurbuja();
                        diagnostico("apertura");
                        ultimaRespuestaMs = System.currentTimeMillis();
                    });
        }
    }

    private void pulsarSiguienteChat() {
        chatWriter.pulsarSiguienteChat(resultado -> diagnostico("siguiente: " + resultado));
    }

    private void intentarRondaManitos(AccessibilityNodeInfo root, String motivo) {
        if (rondaManitosEnCurso) return;
        long ahora = System.currentTimeMillis();
        if (ahora - ultimoIntentoManitosMs < Config.ESPERA_ANTES_DE_MANITOS_MS) {
            return;
        }
        ultimoIntentoManitosMs = ahora;
        rondaManitosEnCurso = true;
        diagnostico("lanzando ronda manitos: " + motivo);

        String conversacion = chatReader.leerConversacion(root);
        if (conversacion != null && !conversacion.isEmpty()) {
            chatWriter.pulsarAtras();
        }

        handler.postDelayed(() -> {
            ManitosRonda ronda = new ManitosRonda(
                    this, handler,
                    Config.MANITOS_POR_RONDA,
                    Config.ESPERA_ENTRE_MANITOS_MS);
            ronda.ejecutar((alMenosUna, motivoFin) -> {
                rondaManitosEnCurso = false;
                diagnostico("ronda manitos: " + motivoFin);
                if (alMenosUna) {
                    handler.postDelayed(() -> {
                        chatWriter.pulsarAtras();
                    }, 1000);
                }
            });
        }, 800);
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

    // ---- Modo espía: persistencia del volcado ----

    private void guardarDumpEnArchivo(String dump) {
        try {
            File f = new File(getFilesDir(), Config.ARCHIVO_DUMP);
            FileOutputStream fos = new FileOutputStream(f, true);
            fos.write(dump.getBytes("UTF-8"));
            fos.write("\n".getBytes("UTF-8"));
            fos.close();

            if (f.length() > Config.MAX_BYTES_DUMP) {
                byte[] all = new byte[(int) f.length()];
                FileInputStream fis = new FileInputStream(f);
                int leidos = fis.read(all);
                fis.close();
                if (leidos > 0) {
                    int desde = leidos / 2;
                    FileOutputStream fos2 = new FileOutputStream(f, false);
                    fos2.write(all, desde, leidos - desde);
                    fos2.close();
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "No pude guardar dump", e);
        }
    }

    /** Devuelve el contenido actual del archivo de volcado (para compartir). */
    public static String leerDump(android.content.Context ctx) {
        try {
            File f = new File(ctx.getFilesDir(), Config.ARCHIVO_DUMP);
            if (!f.exists()) return "";
            byte[] buf = new byte[(int) f.length()];
            FileInputStream fis = new FileInputStream(f);
            int n = fis.read(buf);
            fis.close();
            return new String(buf, 0, n, "UTF-8");
        } catch (Exception e) {
            return "ERROR leyendo dump: " + e.getMessage();
        }
    }

    /** Borra el archivo de volcado (para empezar limpio). */
    public static void limpiarDump(android.content.Context ctx) {
        try {
            File f = new File(ctx.getFilesDir(), Config.ARCHIVO_DUMP);
            if (f.exists()) f.delete();
        } catch (Exception ignored) {}
    }
}