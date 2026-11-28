package com.layla.bot.service;

import android.content.Context;
import android.util.Log;

import com.layla.bot.BuildConfig;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class DatasetRecorder {

    private static final String TAG = "DatasetRecorder";
    private static final String NOMBRE_ARCHIVO = "dataset_layla.jsonl";

    private static final ThreadLocal<SimpleDateFormat> FMT = ThreadLocal.withInitial(
            () -> new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.getDefault()));

    private final File archivo;

    public DatasetRecorder(Context context) {
        this.archivo = new File(context.getFilesDir(), NOMBRE_ARCHIVO);
    }

    public synchronized void guardar(String mensajeEntrante, String respuestaEnviada,
                                     String nombreUsuario, String proveedor) {
        if (mensajeEntrante == null || mensajeEntrante.trim().isEmpty()) return;
        if (respuestaEnviada == null || respuestaEnviada.trim().isEmpty()) return;

        try (FileWriter fw = new FileWriter(archivo, true)) {
            JSONObject obj = new JSONObject();
            obj.put("timestamp", FMT.get().format(new Date()));
            obj.put("usuario", nombreUsuario != null ? nombreUsuario : "");
            obj.put("proveedor", proveedor != null ? proveedor : "");
            obj.put("entrante", mensajeEntrante.trim());
            obj.put("respuesta", respuestaEnviada.trim());
            fw.write(obj.toString());
            fw.write("\n");
            if (BuildConfig.DEBUG) {
                Log.d(TAG, "Par guardado");
            }
        } catch (Exception e) {
            Log.e(TAG, "Error guardando par", e);
        }
    }

    public int contarLineas() {
        if (!archivo.exists()) return 0;
        try (BufferedReader br = new BufferedReader(new FileReader(archivo))) {
            int n = 0;
            while (br.readLine() != null) n++;
            return n;
        } catch (IOException e) {
            return 0;
        }
    }

    public File getArchivo() {
        return archivo;
    }
}