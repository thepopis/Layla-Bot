package com.layla.bot;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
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
import com.layla.bot.core.RadarBot;
import com.layla.bot.data.IaRepository;
import com.layla.bot.data.SecurePrefs;
import com.layla.bot.domain.PromptBuilder;
import com.layla.bot.ui.ChatAdapter;
import com.layla.bot.ui.MainUiState;
import com.layla.bot.ui.MainViewModel;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    private TextView aviso;
    private TextView tvServicio;
    private TextView tvEstado;
    private TextView tvUltimo;
    private TextView tvResultadoIa;
    private TextView tvIaEstado;
    private TextView tvChatVacio;
    private RecyclerView rvChat;
    private ChatAdapter chatAdapter;
    private SwitchCompat swAuto;

    // ---- Modo espía y Radar ----
    private SwitchCompat swEspia;
    private Button btnVerDump;
    private Button btnLimpiarDump;
    private Button btnCompartirDump;
    private Button btnVerRadar;

    private SharedPreferences prefs;
    private MainViewModel viewModel;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (getSupportActionBar() != null) getSupportActionBar().hide();
        setContentView(R.layout.activity_main);

        prefs = SecurePrefs.get(this);

        aviso = findViewById(R.id.aviso);
        tvServicio = findViewById(R.id.tv_servicio);
        tvEstado = findViewById(R.id.tv_estado);
        tvUltimo = findViewById(R.id.tv_ultimo);
        tvResultadoIa = findViewById(R.id.tv_resultado_ia);
        tvIaEstado = findViewById(R.id.tv_ia_estado);
        tvChatVacio = findViewById(R.id.tv_chat_vacio);
        rvChat = findViewById(R.id.rv_chat);
        swAuto = findViewById(R.id.sw_auto);
        TextView tvFecha = findViewById(R.id.tv_fecha);

        Button ajustes = findViewById(R.id.btn_ajustes);
        EditText etCfAccount = findViewById(R.id.et_cf_account);
        EditText etCfToken = findViewById(R.id.et_cf_token);
        Button guardarKey = findViewById(R.id.btn_guardar_key);
        Button probarIa = findViewById(R.id.btn_probar_ia);

        chatAdapter = new ChatAdapter();
        rvChat.setLayoutManager(new LinearLayoutManager(this));
        rvChat.setAdapter(chatAdapter);

        tvFecha.setText(new SimpleDateFormat("d MMM yyyy", new Locale("es")).format(new Date()));
        actualizarEstadoIa();
        configurarSwitch();
        configurarModoEspia();
        configurarRadar();

        viewModel = new ViewModelProvider(this).get(MainViewModel.class);
        viewModel.getUiState().observe(this, this::render);

        View.OnClickListener abrirAjustes = v ->
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        ajustes.setOnClickListener(abrirAjustes);
        aviso.setOnClickListener(abrirAjustes);

        guardarKey.setOnClickListener(v -> {
            String cuenta = etCfAccount.getText().toString().trim();
            String token = etCfToken.getText().toString().trim();
            if (cuenta.isEmpty() && token.isEmpty()) {
                Toast.makeText(this, "Pega primero algún dato", Toast.LENGTH_SHORT).show();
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
        });

        probarIa.setOnClickListener(v -> {
            String cuenta = prefs.getString(SecurePrefs.K_CF_ACCOUNT, "");
            String token = prefs.getString(SecurePrefs.K_CF_TOKEN, "");
            if (cuenta.isEmpty() || token.isEmpty()) {
                Toast.makeText(this, "Guarda primero las claves de Cloudflare", Toast.LENGTH_SHORT).show();
                return;
            }
            tvResultadoIa.setText("Probando... (puede tardar si la conexión está lenta)");
            new Thread(() -> {
                IaRepository ia = new IaRepository();
                String resultado;
                try {
                    PromptBuilder promptBuilder = new PromptBuilder();
                    String systemPrompt = promptBuilder.getSystemPrompt();
                    String mensaje = "Saluda en una frase corta en español, "
                            + "siguiendo las reglas de estilo.";
                    String r = ia.generar(cuenta, token, systemPrompt, mensaje);
                    resultado = "[" + ia.getUltimoProveedor() + "] " + r.trim();
                } catch (Exception e) {
                    resultado = "Error: " + e.getMessage();
                }
                final String texto = resultado;
                runOnUiThread(() -> tvResultadoIa.setText(texto));
            }).start();
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        actualizarEstadoIa();
        if (swAuto != null) {
            swAuto.setChecked(prefs.getBoolean(SecurePrefs.K_AUTO_ACTIVO, false));
        }
        if (swEspia != null) {
            swEspia.setChecked(prefs.getBoolean(Config.K_MODO_ESPIA, false));
        }
    }

    private void configurarSwitch() {
        swAuto.setChecked(prefs.getBoolean(SecurePrefs.K_AUTO_ACTIVO, false));
        swAuto.setOnCheckedChangeListener((boton, activo) -> {
            if (activo == prefs.getBoolean(SecurePrefs.K_AUTO_ACTIVO, false)) return;
            prefs.edit().putBoolean(SecurePrefs.K_AUTO_ACTIVO, activo).apply();
            Toast.makeText(this,
                    activo ? "Respuesta automática ACTIVADA" : "Respuesta automática apagada",
                    Toast.LENGTH_SHORT).show();
        });
    }

    // ---- Modo espía ----

    private void configurarModoEspia() {
        swEspia = new SwitchCompat(this);
        swEspia.setText("Modo espía (volcar árbol, no actuar)");
        swEspia.setChecked(prefs.getBoolean(Config.K_MODO_ESPIA, false));
        swEspia.setOnCheckedChangeListener((boton, activo) -> {
            prefs.edit().putBoolean(Config.K_MODO_ESPIA, activo).apply();
            Toast.makeText(this,
                    activo ? "Modo espía ACTIVADO (bot no actúa)" : "Modo espía apagado",
                    Toast.LENGTH_SHORT).show();
        });

        btnVerDump = new Button(this);
        btnVerDump.setText("Ver volcado");
        btnVerDump.setOnClickListener(v -> {
            String dump = LaylaAccessibilityService.leerDump(this);
            if (dump.isEmpty()) {
                Toast.makeText(this, "Volcado vacío", Toast.LENGTH_SHORT).show();
                return;
            }

            TextView tv = new TextView(this);
            tv.setText(dump);
            tv.setTextSize(10);
            tv.setTextIsSelectable(true);

            ScrollView sv = new ScrollView(this);
            sv.addView(tv);

            new AlertDialog.Builder(this)
                    .setTitle("Volcado (" + dump.length() + " chars)")
                    .setView(sv)
                    .setPositiveButton("Copiar todo", (d, w) -> {
                        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                        if (cm != null) {
                            cm.setPrimaryClip(ClipData.newPlainText("Layla dump", dump));
                            Toast.makeText(this, "Copiado al portapapeles", Toast.LENGTH_SHORT).show();
                        }
                    })
                    .setNeutralButton("Compartir", (d, w) -> compartirDump())
                    .setNegativeButton("Cerrar", null)
                    .show();
        });

        btnLimpiarDump = new Button(this);
        btnLimpiarDump.setText("Limpiar volcado");
        btnLimpiarDump.setOnClickListener(v -> {
            LaylaAccessibilityService.limpiarDump(this);
            Toast.makeText(this, "Volcado borrado", Toast.LENGTH_SHORT).show();
        });

        btnCompartirDump = new Button(this);
        btnCompartirDump.setText("Compartir volcado");
        btnCompartirDump.setOnClickListener(v -> compartirDump());

        LinearLayout contenedor = buscarLinearLayoutRaiz();
        if (contenedor != null) {
            contenedor.addView(swEspia);
            contenedor.addView(btnVerDump);
            contenedor.addView(btnLimpiarDump);
            contenedor.addView(btnCompartirDump);
        }
    }

    // ---- Radar del Bot (Logs internos) ----

    private void configurarRadar() {
        btnVerRadar = new Button(this);
        btnVerRadar.setText("🛠️ Ver Radar del Bot (Logs)");
        btnVerRadar.setOnClickListener(v -> {
            String logs = RadarBot.leerTodo(this);

            TextView tv = new TextView(this);
            tv.setText(logs);
            tv.setTextSize(10);
            tv.setTextIsSelectable(true);

            ScrollView sv = new ScrollView(this);
            sv.addView(tv);

            new AlertDialog.Builder(this)
                    .setTitle("Radar del Bot")
                    .setView(sv)
                    .setPositiveButton("Copiar Todo", (d, w) -> {
                        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                        if (cm != null) {
                            cm.setPrimaryClip(ClipData.newPlainText("Logs Layla Bot", logs));
                            Toast.makeText(this, "Logs copiados", Toast.LENGTH_SHORT).show();
                        }
                    })
                    .setNeutralButton("Limpiar", (d, w) -> {
                        RadarBot.limpiar(this);
                        Toast.makeText(this, "Radar limpiado", Toast.LENGTH_SHORT).show();
                    })
                    .setNegativeButton("Cerrar", null)
                    .show();
        });

        LinearLayout contenedor = buscarLinearLayoutRaiz();
        if (contenedor != null) {
            contenedor.addView(btnVerRadar);
        } else {
            ViewGroup root = findViewById(android.R.id.content);
            if (root != null) root.addView(btnVerRadar);
        }
    }

    private void compartirDump() {
        try {
            File f = new File(getFilesDir(), Config.ARCHIVO_DUMP);
            if (!f.exists() || f.length() == 0) {
                Toast.makeText(this, "Volcado vacío o inexistente", Toast.LENGTH_SHORT).show();
                return;
            }
            android.net.Uri uri = FileProvider.getUriForFile(
                    this,
                    getPackageName() + ".fileprovider",
                    f);

            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("text/plain");
            i.putExtra(Intent.EXTRA_STREAM, uri);
            i.putExtra(Intent.EXTRA_SUBJECT, "Layla dump");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

            if (f.length() < 50 * 1024) {
                String texto = LaylaAccessibilityService.leerDump(this);
                i.putExtra(Intent.EXTRA_TEXT, texto);
            }

            startActivity(Intent.createChooser(i, "Compartir volcado"));
        } catch (Exception e) {
            Toast.makeText(this, "No se pudo compartir: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private LinearLayout buscarLinearLayoutRaiz() {
        ViewGroup root = findViewById(android.R.id.content);
        if (root == null) return null;
        return buscarLinearLayout(root, 0);
    }

    private LinearLayout buscarLinearLayout(View v, int nivel) {
        if (v == null || nivel > 6) return null;
        if (v instanceof LinearLayout) {
            LinearLayout ll = (LinearLayout) v;
            if (ll.getOrientation() == LinearLayout.VERTICAL) return ll;
        }
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                LinearLayout res = buscarLinearLayout(vg.getChildAt(i), nivel + 1);
                if (res != null) return res;
            }
        }
        return null;
    }

    private void render(MainUiState ui) {
        if (ui == null) return;

        boolean inactivo = !ui.serviceActive;
        aviso.setVisibility(inactivo ? View.VISIBLE : View.GONE);
        tvServicio.setText(inactivo ? "Servicio desconectado" : "Servicio conectado");
        tvServicio.setTextColor(inactivo ? 0xFFC0392B : 0xFF1E8E5A);

        tvEstado.setText(ui.estado.isEmpty() ? "—" : ui.estado);
        tvUltimo.setText(ui.ultimoEntrante.isEmpty() ? "—" : ui.ultimoEntrante);

        chatAdapter.submitList(ui.mensajes);
        boolean vacio = ui.mensajes.isEmpty();
        tvChatVacio.setVisibility(vacio ? View.VISIBLE : View.GONE);
        rvChat.setVisibility(vacio ? View.GONE : View.VISIBLE);
    }

    private void actualizarEstadoIa() {
        boolean cf = !prefs.getString(SecurePrefs.K_CF_ACCOUNT, "").isEmpty()
                && !prefs.getString(SecurePrefs.K_CF_TOKEN, "").isEmpty();
        tvIaEstado.setText("Cloudflare: " + (cf ? "guardado ✓" : "falta"));
    }
}