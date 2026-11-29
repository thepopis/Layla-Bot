package com.layla.bot;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;
import androidx.lifecycle.ViewModelProvider;

import com.layla.bot.data.IaRepository;
import com.layla.bot.data.SecurePrefs;
import com.layla.bot.domain.PromptBuilder;
import com.layla.bot.domain.model.Mensaje;
import com.layla.bot.ui.MainUiState;
import com.layla.bot.ui.MainViewModel;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    private TextView aviso;
    private TextView tvServicio;
    private TextView tvEstado;
    private TextView tvUltimo;
    private TextView tvResultadoIa;
    private TextView tvIaEstado;
    private LinearLayout llChat;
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
        llChat = findViewById(R.id.ll_chat);
        TextView tvFecha = findViewById(R.id.tv_fecha);

        Button actualizar = findViewById(R.id.btn_actualizar);
        Button ajustes = findViewById(R.id.btn_ajustes);
        EditText etCfAccount = findViewById(R.id.et_cf_account);
        EditText etCfToken = findViewById(R.id.et_cf_token);
        EditText etKey = findViewById(R.id.et_api_key);
        Button guardarKey = findViewById(R.id.btn_guardar_key);
        Button probarIa = findViewById(R.id.btn_probar_ia);

        tvFecha.setText(new SimpleDateFormat("d MMM yyyy", new Locale("es")).format(new Date()));
        actualizarEstadoIa();
        agregarInterruptorAuto();

        // ViewModel + observación del estado
        viewModel = new ViewModelProvider(this).get(MainViewModel.class);
        viewModel.getUiState().observe(this, this::render);

        // El botón "Actualizar" ya no hace falta (la UI se actualiza sola),
        // pero lo dejamos como no-op para no romper el layout. En el Cambio 4
        // lo quitamos del XML.
        actualizar.setVisibility(View.GONE);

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

    /**
     * Pinta la pantalla a partir de un MainUiState.
     * Se llama cada vez que el BotStatusStore publica un cambio.
     */
    private void render(MainUiState ui) {
        if (ui == null) return;

        boolean inactivo = !ui.serviceActive;
        aviso.setVisibility(inactivo ? View.VISIBLE : View.GONE);
        tvServicio.setText(inactivo ? "Servicio desconectado" : "Servicio conectado");
        tvServicio.setTextColor(inactivo ? 0xFFC0392B : 0xFF1E8E5A);

        tvEstado.setText(ui.estado.isEmpty() ? "—" : ui.estado);
        tvUltimo.setText(ui.ultimoEntrante.isEmpty() ? "—" : ui.ultimoEntrante);

        // Reconstruir burbujas del chat
        llChat.removeAllViews();
        if (ui.mensajes.isEmpty()) {
            TextView vacio = new TextView(this);
            vacio.setText("Sin mensajes visibles");
            vacio.setTextColor(0xFF6B7785);
            vacio.setTextSize(13);
            llChat.addView(vacio);
        } else {
            for (Mensaje m : ui.mensajes) {
                boolean mio = m.getAutor() == Mensaje.Autor.YO;
                agregarBurbuja(m.getTexto(), mio);
            }
        }
    }

    private void agregarInterruptorAuto() {
        swAuto = new SwitchCompat(this);
        swAuto.setText("Respuesta automática con IA");
        swAuto.setTextColor(0xFF1F2933);
        swAuto.setTextSize(15);
        swAuto.setPadding(dp(4), dp(14), dp(4), dp(4));
        swAuto.setChecked(prefs.getBoolean(SecurePrefs.K_AUTO_ACTIVO, false));
        swAuto.setOnCheckedChangeListener((boton, activo) -> {
            if (activo == prefs.getBoolean(SecurePrefs.K_AUTO_ACTIVO, false)) return;
            prefs.edit().putBoolean(SecurePrefs.K_AUTO_ACTIVO, activo).apply();
            Toast.makeText(this,
                    activo ? "Respuesta automática ACTIVADA" : "Respuesta automática apagada",
                    Toast.LENGTH_SHORT).show();
        });
        ViewGroup contenido = (ViewGroup) aviso.getParent();
        contenido.addView(swAuto, contenido.indexOfChild(aviso));
    }

    private void actualizarEstadoIa() {
        boolean cf = !prefs.getString(SecurePrefs.K_CF_ACCOUNT, "").isEmpty()
                && !prefs.getString(SecurePrefs.K_CF_TOKEN, "").isEmpty();
        boolean gem = !prefs.getString(SecurePrefs.K_GEMINI_KEY, "").isEmpty();
        tvIaEstado.setText("Cloudflare: " + (cf ? "guardado ✓" : "falta")
                + "   ·   Gemini: " + (gem ? "guardado ✓" : "no (opcional)"));
    }

    private void agregarBurbuja(String texto, boolean mio) {
        TextView t = new TextView(this);
        t.setText(texto);
        t.setTextSize(14);
        t.setTextColor(mio ? Color.WHITE : 0xFF1F2933);

        GradientDrawable fondo = new GradientDrawable();
        fondo.setColor(mio ? 0xFF4C8DF6 : 0xFFFFFFFF);
        float grande = dp(18);
        float chico = dp(4);
        if (mio) {
            fondo.setCornerRadii(new float[]{grande, grande, grande, grande,
                    chico, chico, grande, grande});
        } else {
            fondo.setCornerRadii(new float[]{grande, grande, grande, grande,
                    grande, grande, chico, chico});
            fondo.setStroke(dp(1), 0xFFE1E7EE);
        }
        t.setBackground(fondo);

        t.setPadding(dp(14), dp(10), dp(14), dp(10));
        t.setMaxWidth(dp(260));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.gravity = mio ? Gravity.END : Gravity.START;
        lp.topMargin = dp(6);
        llChat.addView(t, lp);
    }

    private int dp(int valor) {
        return Math.round(valor * getResources().getDisplayMetrics().density);
    }
}