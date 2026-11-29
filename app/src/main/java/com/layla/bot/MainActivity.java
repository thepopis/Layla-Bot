package com.layla.bot;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.layla.bot.data.IaRepository;
import com.layla.bot.data.SecurePrefs;
import com.layla.bot.domain.PromptBuilder;
import com.layla.bot.ui.ChatAdapter;
import com.layla.bot.ui.MainUiState;
import com.layla.bot.ui.MainViewModel;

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
        EditText etKey = findViewById(R.id.et_api_key);
        Button guardarKey = findViewById(R.id.btn_guardar_key);
        Button probarIa = findViewById(R.id.btn_probar_ia);

        // RecyclerView del chat
        chatAdapter = new ChatAdapter();
        rvChat.setLayoutManager(new LinearLayoutManager(this));
        rvChat.setAdapter(chatAdapter);

        tvFecha.setText(new SimpleDateFormat("d MMM yyyy", new Locale("es")).format(new Date()));
        actualizarEstadoIa();
        configurarSwitch();

        viewModel = new ViewModelProvider(this).get(MainViewModel.class);
        viewModel.getUiState().observe(this, this::render);

        View.OnClickListener abrirAjustes = v ->
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        ajustes.setOnClickListener(abrirAjustes);
        aviso.setOnClickListener(abrirAjustes);

        guardarKey.setOnClickListener(v -> {
            String cuenta = etCfAccount.getText().toString().trim();
            String token = etCfToken.getText().toString().trim();
            String gemini = etKey.getText().toString().trim();
            if (cuenta.isEmpty() && token.isEmpty() && gemini.isEmpty()) {
                Toast.makeText(this, "Pega primero algún dato", Toast.LENGTH_SHORT).show();
                return;
            }
            SharedPreferences.Editor ed = prefs.edit();
            if (!cuenta.isEmpty()) ed.putString(SecurePrefs.K_CF_ACCOUNT, cuenta);
            if (!token.isEmpty()) ed.putString(SecurePrefs.K_CF_TOKEN, token);
            if (!gemini.isEmpty()) ed.putString(SecurePrefs.K_GEMINI_KEY, gemini);
            ed.apply();
            etCfAccount.setText("");
            etCfToken.setText("");
            etKey.setText("");
            actualizarEstadoIa();
            Toast.makeText(this, "Guardado", Toast.LENGTH_SHORT).show();
        });

        probarIa.setOnClickListener(v -> {
            String cuenta = prefs.getString(SecurePrefs.K_CF_ACCOUNT, "");
            String token = prefs.getString(SecurePrefs.K_CF_TOKEN, "");
            String gemini = prefs.getString(SecurePrefs.K_GEMINI_KEY, "");
            if (cuenta.isEmpty() && token.isEmpty() && gemini.isEmpty()) {
                Toast.makeText(this, "Guarda primero las claves", Toast.LENGTH_SHORT).show();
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
                    String r = ia.generar(cuenta, token, gemini, systemPrompt, mensaje);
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
        boolean gem = !prefs.getString(SecurePrefs.K_GEMINI_KEY, "").isEmpty();
        tvIaEstado.setText("Cloudflare: " + (cf ? "guardado ✓" : "falta")
                + "   ·   Gemini: " + (gem ? "guardado ✓" : "no (opcional)"));
    }
}