package com.layla.bot;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.layla.bot.data.DumpRepository;
import com.layla.bot.data.SettingsRepository;
import com.layla.bot.databinding.ActivityMainBinding;
import com.layla.bot.ui.AjustesActivity;
import com.layla.bot.ui.ChatAdapter;
import com.layla.bot.ui.IaTestState;
import com.layla.bot.ui.MainUiState;
import com.layla.bot.ui.MainViewModel;
import com.layla.bot.util.RadarBot;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {

    /** Máximo de caracteres que se pintan en los diálogos (el copiado sí lleva todo). */
    private static final int MAX_CHARS_DIALOGO = 30_000;

    private ActivityMainBinding binding;
    private ChatAdapter chatAdapter;
    private MainViewModel viewModel;
    private SettingsRepository ajustes;
    private DumpRepository dumps;

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private int ultimoTotalMensajes = 0;

    private final CompoundButton.OnCheckedChangeListener alCambiarAuto = (boton, activo) -> {
        ajustes.setAutoActivo(activo);
        toast(activo ? R.string.resp_auto_on : R.string.resp_auto_off);
    };

    private final CompoundButton.OnCheckedChangeListener alCambiarEspia = (boton, activo) -> {
        ajustes.setModoEspia(activo);
        toast(activo ? R.string.modo_espia_on : R.string.modo_espia_off);
    };

    // ------------------------------------------------------------------
    // Ciclo de vida
    // ------------------------------------------------------------------

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // Ideal: usar un tema Theme.*.NoActionBar y borrar esta línea.
        if (getSupportActionBar() != null) getSupportActionBar().hide();

        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        ajustes = new SettingsRepository(this);
        dumps = new DumpRepository(this);

        configurarChatYFecha();
        configurarListeners();

        viewModel = new ViewModelProvider(this).get(MainViewModel.class);
        viewModel.getUiState().observe(this, this::render);
        viewModel.getIaTest().observe(this, this::renderIaTest);
        // actualizarEstadoIa() y sincronizarSwitches() los ejecuta onResume, que siempre sigue a onCreate.
    }

    @Override
    protected void onResume() {
        super.onResume();
        actualizarEstadoIa();
        sincronizarSwitches();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        io.shutdownNow();
        binding = null;
    }

    // ------------------------------------------------------------------
    // Configuración de vistas
    // ------------------------------------------------------------------

    private void configurarChatYFecha() {
        binding.tvFecha.setText(
                new SimpleDateFormat("d MMM yyyy", Locale.forLanguageTag("es")).format(new Date()));

        chatAdapter = new ChatAdapter();
        binding.rvChat.setLayoutManager(new LinearLayoutManager(this));
        binding.rvChat.setAdapter(chatAdapter);
    }

    private void configurarListeners() {
        View.OnClickListener abrirAccesibilidad = v -> {
            try {
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            } catch (Exception e) {
                Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show();
            }
        };
        binding.btnAjustes.setOnClickListener(abrirAccesibilidad);
        binding.aviso.setOnClickListener(abrirAccesibilidad);

        binding.btnGuardarKey.setOnClickListener(v -> guardarClavesIa());
        binding.btnProbarIa.setOnClickListener(v -> viewModel.probarIa());

        binding.btnVerDump.setOnClickListener(v -> mostrarDialogoVolcado());
        binding.btnLimpiarDump.setOnClickListener(v -> {
            io.execute(dumps::limpiar);
            toast(R.string.volcado_borrado);
        });
        binding.btnCompartirDump.setOnClickListener(v -> compartirDump());

        binding.btnVerRadar.setOnClickListener(v -> mostrarDialogoRadar());
        binding.btnConfigurar.setOnClickListener(v ->
                startActivity(new Intent(this, AjustesActivity.class)));
    }

    /** Cambia el estado del switch sin disparar el listener (evita el parche de comparar con prefs). */
    private void setCheckedSilencioso(CompoundButton boton, boolean valor,
                                      CompoundButton.OnCheckedChangeListener listener) {
        boton.setOnCheckedChangeListener(null);
        boton.setChecked(valor);
        boton.setOnCheckedChangeListener(listener);
    }

    private void sincronizarSwitches() {
        setCheckedSilencioso(binding.swAuto, ajustes.isAutoActivo(), alCambiarAuto);
        setCheckedSilencioso(binding.swEspia, ajustes.isModoEspia(), alCambiarEspia);
    }

    // ------------------------------------------------------------------
    // IA
    // ------------------------------------------------------------------

    private void guardarClavesIa() {
        String cuenta = binding.etCfAccount.getText().toString().trim();
        String token = binding.etCfToken.getText().toString().trim();

        if (cuenta.isEmpty() && token.isEmpty()) {
            toast(R.string.falta_datos_cf);
            return;
        }
        if (!cuenta.isEmpty() && !SettingsRepository.esCuentaValida(cuenta)) {
            toast(R.string.cuenta_invalida);
            return;
        }

        ajustes.guardarCredenciales(cuenta, token);
        binding.etCfAccount.setText("");
        binding.etCfToken.setText("");
        actualizarEstadoIa();
        toast(R.string.guardado);
    }

    private void actualizarEstadoIa() {
        String estado = getString(ajustes.tieneCredencialesIa() ? R.string.guardado_marca : R.string.falta);
        binding.tvIaEstado.setText(getString(R.string.cloudflare_estado, estado));
    }

    private void renderIaTest(IaTestState estado) {
        if (estado == null) return;
        binding.btnProbarIa.setEnabled(!estado.ejecutando);
        if (!estado.texto.isEmpty()) binding.tvResultadoIa.setText(estado.texto);
    }

    // ------------------------------------------------------------------
    // Diálogos (lecturas de archivo siempre fuera del hilo principal)
    // ------------------------------------------------------------------

    private void mostrarDialogoVolcado() {
        io.execute(() -> {
            String dump = dumps.leer();
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (TextUtils.isEmpty(dump)) {
                    toast(R.string.volcado_vacio);
                    return;
                }
                mostrarDialogoTexto(
                        getString(R.string.volcado_titulo, dump.length()),
                        dump,
                        getString(R.string.etiqueta_volcado),
                        () -> io.execute(dumps::limpiar),
                        this::compartirDump
                );
            });
        });
    }

    private void mostrarDialogoRadar() {
        io.execute(() -> {
            String logs = RadarBot.leerTodo(this);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                mostrarDialogoTexto(
                        getString(R.string.radar_titulo),
                        TextUtils.isEmpty(logs) ? getString(R.string.radar_vacio) : logs,
                        getString(R.string.etiqueta_logs),
                        () -> io.execute(() -> RadarBot.limpiar(this)),
                        null
                );
            });
        });
    }

    /**
     * @param alLimpiar   acción del botón neutral (null = sin botón)
     * @param alCompartir acción del botón negativo; si es null el botón es "Cerrar"
     */
    private void mostrarDialogoTexto(String titulo,
                                     String contenido,
                                     String etiquetaCopia,
                                     Runnable alLimpiar,
                                     Runnable alCompartir) {
        String visible = contenido.length() > MAX_CHARS_DIALOGO
                ? "…\n" + contenido.substring(contenido.length() - MAX_CHARS_DIALOGO)
                : contenido;

        TextView tv = new TextView(this);
        tv.setText(visible);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        tv.setTextIsSelectable(true);
        int pad = (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, 12, getResources().getDisplayMetrics());
        tv.setPadding(pad, pad, pad, pad);

        ScrollView sv = new ScrollView(this);
        sv.addView(tv);

        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle(titulo)
                .setView(sv)
                .setPositiveButton(R.string.copiar_todo, (d, w) -> copiar(etiquetaCopia, contenido))
                .setNegativeButton(
                        alCompartir != null ? R.string.compartir : R.string.cerrar,
                        (d, w) -> { if (alCompartir != null) alCompartir.run(); });

        if (alLimpiar != null) {
            builder.setNeutralButton(R.string.limpiar, (d, w) -> {
                alLimpiar.run();
                toast(R.string.limpiado);
            });
        }
        builder.show();
    }

    private void copiar(String etiqueta, String contenido) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm == null) return;
        cm.setPrimaryClip(ClipData.newPlainText(etiqueta, contenido));
        toast(R.string.copiado);
    }

    private void compartirDump() {
        try {
            if (dumps.estaVacio()) {
                toast(R.string.volcado_vacio);
                return;
            }
            Uri uri = FileProvider.getUriForFile(
                    this, getPackageName() + ".fileprovider", dumps.archivo());
            Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType("text/plain");
            intent.putExtra(Intent.EXTRA_STREAM, uri);
            intent.setClipData(ClipData.newRawUri("", uri));
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(intent, getString(R.string.compartir_volcado)));
        } catch (Exception e) {
            Toast.makeText(this, getString(R.string.error_compartir, e.getMessage()), Toast.LENGTH_LONG).show();
        }
    }

    // ------------------------------------------------------------------
    // Render
    // ------------------------------------------------------------------

    private void render(MainUiState ui) {
        if (ui == null) return;

        boolean inactivo = !ui.serviceActive;
        binding.aviso.setVisibility(inactivo ? View.VISIBLE : View.GONE);
        binding.tvServicio.setText(inactivo ? R.string.servicio_desconectado : R.string.servicio_conectado);
        binding.tvServicio.setTextColor(ContextCompat.getColor(
                this, inactivo ? R.color.estado_error : R.color.estado_ok));

        binding.tvEstado.setText(TextUtils.isEmpty(ui.estado) ? "—" : ui.estado);
        binding.tvUltimo.setText(TextUtils.isEmpty(ui.ultimoEntrante) ? "—" : ui.ultimoEntrante);

        List<?> mensajes = ui.mensajes;
        int total = mensajes == null ? 0 : mensajes.size();
        boolean vacio = total == 0;

        chatAdapter.submitList(ui.mensajes);
        binding.tvChatVacio.setVisibility(vacio ? View.VISIBLE : View.GONE);
        binding.rvChat.setVisibility(vacio ? View.GONE : View.VISIBLE);

        // Baja al último mensaje solo cuando llegan nuevos.
        if (total > ultimoTotalMensajes) {
            final int ultimo = total - 1;
            binding.rvChat.post(() -> {
                if (binding != null) binding.rvChat.scrollToPosition(ultimo);
            });
        }
        ultimoTotalMensajes = total;
    }

    private void toast(@StringRes int mensaje) {
        Toast.makeText(this, mensaje, Toast.LENGTH_SHORT).show();
    }
}
