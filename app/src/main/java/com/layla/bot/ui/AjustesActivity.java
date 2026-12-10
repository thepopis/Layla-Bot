package com.layla.bot.ui;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.layla.bot.R;
import com.layla.bot.data.SecurePrefs;

public class AjustesActivity extends AppCompatActivity {

    private EditText etHoraInicio, etHoraFin, etLimite, etEdadMin, etEdadMax, etPrompt;
    private SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_ajustes);

        prefs = SecurePrefs.get(this);

        etHoraInicio = findViewById(R.id.et_hora_inicio);
        etHoraFin = findViewById(R.id.et_hora_fin);
        etLimite = findViewById(R.id.et_limite_saludos);
        etEdadMin = findViewById(R.id.et_edad_min);
        etEdadMax = findViewById(R.id.et_edad_max);
        etPrompt = findViewById(R.id.et_prompt);
        Button btnGuardar = findViewById(R.id.btn_guardar_ajustes);

        // Cargar datos actuales
        etHoraInicio.setText(prefs.getString("hora_inicio", "08:00"));
        etHoraFin.setText(prefs.getString("hora_fin", "22:00"));
        etLimite.setText(String.valueOf(prefs.getInt("limite_saludos", 20)));
        etEdadMin.setText(String.valueOf(prefs.getInt("edad_min", 18)));
        etEdadMax.setText(String.valueOf(prefs.getInt("edad_max", 99)));
        etPrompt.setText(prefs.getString("prompt_personalizado", ""));

        btnGuardar.setOnClickListener(v -> {
            SharedPreferences.Editor ed = prefs.edit();
            ed.putString("hora_inicio", etHoraInicio.getText().toString());
            ed.putString("hora_fin", etHoraFin.getText().toString());
            ed.putInt("limite_saludos", parseInt(etLimite.getText().toString(), 20));
            ed.putInt("edad_min", parseInt(etEdadMin.getText().toString(), 18));
            ed.putInt("edad_max", parseInt(etEdadMax.getText().toString(), 99));
            ed.putString("prompt_personalizado", etPrompt.getText().toString());
            ed.apply();

            Toast.makeText(this, "Configuración guardada", Toast.LENGTH_SHORT).show();
            finish();
        });
    }

    private int parseInt(String s, int defecto) {
        try { return Integer.parseInt(s); } catch (Exception e) { return defecto; }
    }
}