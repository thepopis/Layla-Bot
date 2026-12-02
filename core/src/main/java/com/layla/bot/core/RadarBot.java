package com.layla.bot.core;

import android.content.Context;
import android.util.Log;
import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class RadarBot {
    private static final String TAG = "LaylaBot";
    private static final String ARCHIVO = "radar_bot.txt";

    public static void log(Context context, String mensaje) {
        // 1. Lo mandamos a Logcat por si acaso
        Log.i(TAG, mensaje);

        // 2. Lo guardamos en el archivo interno
        if (context == null) return;
        try {
            String hora = new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date());
            String linea = "[" + hora + "] " + mensaje + "\n";
            
            File archivo = new File(context.getFilesDir(), ARCHIVO);
            
            // Si el archivo pesa más de 100KB, lo vaciamos para que no llene la memoria
            if (archivo.exists() && archivo.length() > 100 * 1024) {
                archivo.delete();
            }

            FileOutputStream fos = new FileOutputStream(archivo, true);
            fos.write(linea.getBytes());
            fos.close();
        } catch (Exception e) {
            Log.e(TAG, "Error escribiendo en Radar", e);
        }
    }

    public static String leerTodo(Context context) {
        try {
            File archivo = new File(context.getFilesDir(), ARCHIVO);
            if (!archivo.exists()) return "El radar está vacío.";
            
            byte[] buffer = new byte[(int) archivo.length()];
            java.io.FileInputStream fis = new java.io.FileInputStream(archivo);
            fis.read(buffer);
            fis.close();
            return new String(buffer, "UTF-8");
        } catch (Exception e) {
            return "Error leyendo radar: " + e.getMessage();
        }
    }
    
    public static void limpiar(Context context) {
        try {
            File archivo = new File(context.getFilesDir(), ARCHIVO);
            if (archivo.exists()) archivo.delete();
        } catch (Exception ignored) {}
    }
}