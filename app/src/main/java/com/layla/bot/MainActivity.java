package com.layla.bot;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;
import androidx.core.content.FileProvider;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.layla.bot.accessibility.Config;
import com.layla.bot.data.IaRepository;
import com.layla.bot.data.SecurePrefs;
import com.layla.bot.domain.PromptBuilder;
import com.layla.bot.ui.AjustesActivity;
import com.layla.bot.ui.ChatAdapter;
import com.layla.bot.ui.MainUiState;
import com.layla.bot.ui.MainViewModel;
import com.layla.bot.util.RadarBot;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    private TextView aviso, tvServicio, tvEstado, tvUltimo, tvResultadoIa, tvIaEstado, tvChatVacio;
    private RecyclerView rvChat;
    private ChatAdapter chatAdapter;
    private SwitchCompat swAuto, swEspia;
    private Button btnProbarIa;

    private SharedPreferences prefs;
    private MainViewModel viewModel;
    private boolean probandoIa = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (getSupportActionBar() != null) getSupportActionBar().hide();
        setContentView(R.layout.activity_main);

        prefs = SecurePrefs.get(this);

        bindViews();
        configurarRecyclerYFecha();
        configurarListeners();

        viewModel = new ViewModelProvider(this).get(MainViewModel.class);
        viewModel.getUiState().observe(this, this::render);

        actualizarEstadoIa();
        sincronizarSwitches();
    }

    @Override
    protected void onResume() {
        super.onResume();
        actualizarEstadoIa();
        sincronizarSwitches();
    }

    private void bindViews() {
        aviso = findViewById(R.id.aviso);
        tvServicio = findViewById(R.id.tv_servicio);
        tvEstado = findViewById(R.id.tv_estado);
        tvUltimo = findViewById(R.id.tv_ultimo);
        tvResultadoIa = findViewById(R.id.tv_resultado_ia);
        tvIaEstado = findViewById(R.id.tv_ia_estado);
        tvChatVacio = findViewById(R.id.tv_chat_vacio);
        rvChat = findViewById(R.id.rv_chat);
        swAuto = findViewById(R.id.sw_auto);
        swEspia = findViewById(R.id.sw_espia);
        btnProbarIa = findViewById(R.id.btn_probar_ia);
    }

    private void configurarRecyclerYFecha() {
        TextView tvFecha = findViewById(R.id.tv_fecha);
        if (tvFecha != null) {
            tvFecha.setText(new SimpleDateFormat("d MMM yyyy", new Locale("es")).format(new Date()));
        }

        chatAdapter = new ChatAdapter();
        rvChat.setLayoutManager(new LinearLayoutManager(this));
        rvChat.setAdapter(chatAdapter);
    }

    private void configurarListeners() {
        Button btnAjustes = findViewById(R.id.btn_ajustes);
        EditText etCfAccount = findViewById(R.id.et_cf_account);
        EditText etCfToken = findViewById(R.id.et_cf_token);
        Button btnGuardarKey = findViewById(R.id.btn_guardar_key);

        Button btnVerDump = findViewById(R.id.btn_ver_dump);
        Button btnLimpiarDump = findViewById(R.id.btn_limpiar_dump);
        Button btnCompartirDump = findViewById(R.id.btn_compartir_dump);
        Button btnVerRadar = findViewById(R.id.btn_ver_radar);
        Button btnConfigurar = findViewById(R.id.btn_configurar);

        View.OnClickListener abrirAccesibilidad = v ->
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        btnAjustes.setOnClickListener(abrirAccesibilidad);
        aviso.setOnClickListener(abrirAccesibilidad);

        swAuto.setOnCheckedChangeListener((boton, activo) -> {
            if (activo == prefs.getBoolean(SecurePrefs.K_AUTO_ACTIVO, false)) return;
            prefs.edit().putBoolean(SecurePrefs.K_AUTO_ACTIVO, activo).apply();
            Toast.makeText(
                    this,
                    activo ? "Respuesta automática ACTIVADA" : "Respuesta automática apagada",
                    Toast.LENGTH_SHORT
            ).show();
        });

        swEspia.setOnCheckedChangeListener((boton, activo) -> {
            if (activo == prefs.getBoolean(Config.K_MODO_ESPIA, false)) return;
            prefs.edit().putBoolean(Config.K_MODO_ESPIA, activo).apply();
            Toast.makeText(
                    this,
                    activo ? "Modo espía ACTIVADO (bot no actúa)" : "Modo espía apagado",
                    Toast.LENGTH_SHORT
            ).show();
        });

        btnGuardarKey.setOnClickListener(v -> guardarClavesIa(etCfAccount, etCfToken));
        btnProbarIa.setOnClickListener(v -> probarConexionIa());

        btnVerDump.setOnClickListener(v -> mostrarDialogoVolcado());
        btnLimpiarDump.setOnClickListener(v -> {
            LaylaAccessibilityService.limpiarDump(this);
            Toast.makeText(this, "Volcado borrado", Toast.LENGTH_SHORT).show();
        });
        btnCompartirDump.setOnClickListener(v -> compartirDump());

        btnVerRadar.setOnClickListener(v -> mostrarDialogoRadar());
        btnConfigurar.setOnClickListener(v ->
                startActivity(new Intent(this, AjustesActivity.class)));
    }

    private void sincronizarSwitches() {
        if (swAuto != null) {
            boolean auto = prefs.getBoolean(SecurePrefs.K_AUTO_ACTIVO, false);
            if (swAuto.isChecked() != auto) swAuto.setChecked(auto);
        }
        if (swEspia != null) {
            boolean espia = prefs.getBoolean(Config.K_MODO_ESPIA, false);
            if (swEspia.isChecked() != espia) swEspia.setChecked(espia);
        }
    }

    private void guardarClavesIa(EditText etCfAccount, EditText etCfToken) {
        String cuenta = etCfAccount.getText().toString().trim();
        String token = etCfToken.getText().toString().trim();

        if (cuenta.isEmpty() && token.isEmpty()) {
            Toast.makeText(this, "Pega primero el Account ID o el Token", Toast.LENGTH_SHORT).show();
            return;
        }

        SharedPreferences.Editor ed = prefs.edit();
        if (!cuenta.isEmpty()) ed.putString(SecurePrefs.K_CF_ACCOUNT, cuenta);
        if (!token.isEmpty()) ed.putString(SecurePrefs.K_CF_TOKEN, token);
        ed.apply();

        etCfAccount.setText("");
        etCfToken.setText("");
        actualizarEstadoIa();
        Toast.makeText(this, "Guardado", Toast.LENGTH_SHORT).show();
    }

    private void probarConexionIa() {
        if (probandoIa) return;

        String cuenta = prefs.getString(SecurePrefs.K_CF_ACCOUNT, "");
        String token = prefs.getString(SecurePrefs.K_CF_TOKEN, "");
        if (cuenta.isEmpty() || token.isEmpty()) {
            Toast.makeText(this, "Guarda primero Account ID y Token de Cloudflare", Toast.LENGTH_SHORT).show();
            return;
        }

        probandoIa = true;
        btnProbarIa.setEnabled(false);
        tvResultadoIa.setText("Probando... (puede tardar si la conexión está lenta)");

        new Thread(() -> {
            IaRepository ia = new IaRepository();
            String resultado;
            try {
                PromptBuilder promptBuilder = new PromptBuilder();
                String systemPrompt = promptBuilder.getSystemPrompt(prefs);
                String mensaje = "Saluda en una frase corta en español, siguiendo las reglas de estilo.";
                String r = ia.generar(cuenta, token, systemPrompt, mensaje);
                String textoRespuesta = r != null ? r.trim() : "";
                resultado = "[" + ia.getUltimoProveedor() + "] " + textoRespuesta;
            } catch (Exception e) {
                String msg = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
                resultado = "Error: " + msg;
            }

            final String salidaFinal = resultado;
            runOnUiThread(() -> {
                probandoIa = false;
                if (isFinishing() || isDestroyed()) return;
                btnProbarIa.setEnabled(true);
                tvResultadoIa.setText(salidaFinal);
            });
        }).start();
    }

    private void mostrarDialogoVolcado() {
        String dump = LaylaAccessibilityService.leerDump(this);
        if (TextUtils.isEmpty(dump)) {
            Toast.makeText(this, "Volcado vacío", Toast.LENGTH_SHORT).show();
            return;
        }
        mostrarDialogoTexto(
                "Volcado (" + dump.length() + " chars)",
                dump,
                "Layla dump",
                () -> LaylaAccessibilityService.limpiarDump(this),
                true
        );
    }

    private void mostrarDialogoRadar() {
        String logs = RadarBot.leerTodo(this);
        mostrarDialogoTexto(
                "Radar del Bot",
                TextUtils.isEmpty(logs) ? "El radar está vacío." : logs,
                "Logs Layla Bot",
                () -> RadarBot.limpiar(this),
                false
        );
    }

    private void mostrarDialogoTexto(String titulo,
                                     String contenido,
                                     String etiquetaCopia,
                                     Runnable alLimpiar,
                                     boolean incluirCompartir) {
        TextView tv = new TextView(this);
        tv.setText(contenido);
        tv.setTextSize(10.5f);
        tv.setTextIsSelectable(true);
        int pad = (int) (12 * getResources().getDisplayMetrics().density);
        tv.setPadding(pad, pad, pad, pad);

        ScrollView sv = new ScrollView(this);
        sv.addView(tv);

        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle(titulo)
                .setView(sv)
                .setPositiveButton("Copiar todo", (d, w) -> {
                    ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) {
                        cm.setPrimaryClip(ClipData.newPlainText(etiquetaCopia, contenido));
                        Toast.makeText(this, "Copiado", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Cerrar", null);

        if (alLimpiar != null) {
            builder.setNeutralButton("Limpiar", (d, w) -> {
                alLimpiar.run();
                Toast.makeText(this, "Limpiado", Toast.LENGTH_SHORT).show();
            });
        }

        if (incluirCompartir) {
            builder.setNeutralButton("Compartir", (d, w) -> compartirDump());
        }

        builder.show();
    }

    private void compartirDump() {
        try {
            File f = new File(getFilesDir(), Config.ARCHIVO_DUMP);
            if (!f.exists() || f.length() == 0) {
                Toast.makeText(this, "Volcado vacío", Toast.LENGTH_SHORT).show();
                return;
            }
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", f);
            Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType("text/plain");
            intent.putExtra(Intent.EXTRA_STREAM, uri);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(intent, "Compartir volcado"));
        } catch (Exception e) {
            Toast.makeText(this, "Error al compartir: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void render(MainUiState ui) {
        if (ui == null) return;

        boolean inactivo = !ui.serviceActive;
        aviso.setVisibility(inactivo ? View.VISIBLE : View.GONE);
        tvServicio.setText(inactivo ? "Servicio desconectado" : "Servicio conectado");
        tvServicio.setTextColor(inactivo ? 0xFFC0392B : 0xFF1E8E5A);

        tvEstado.setText(TextUtils.isEmpty(ui.estado) ? "—" : ui.estado);
        tvUltimo.setText(TextUtils.isEmpty(ui.ultimoEntrante) ? "—" : ui.ultimoEntrante);

        chatAdapter.submitList(ui.mensajes);
        boolean vacio = ui.mensajes == null || ui.mensajes.isEmpty();
        tvChatVacio.setVisibility(vacio ? View.VISIBLE : View.GONE);
        rvChat.setVisibility(vacio ? View.GONE : View.VISIBLE);
    }

    private void actualizarEstadoIa() {
        boolean cf = !prefs.getString(SecurePrefs.K_CF_ACCOUNT, "").isEmpty()
                && !prefs.getString(SecurePrefs.K_CF_TOKEN, "").isEmpty();
        tvIaEstado.setText("Cloudflare: " + (cf ? "guardado ✓" : "falta"));
    }
}
