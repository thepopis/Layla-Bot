package com.layla.bot.util;

import android.content.Context;
import android.util.Log;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class RadarBot {
    private static final String TAG = "LaylaRadar";
    private static final String ARCHIVO = "radar_bot.txt";

    private static File obtenerArchivo(Context context) {
        File dir = context.getExternalFilesDir(null);
        if (dir == null) {
            dir = context.getFilesDir();
        }
        return new File(dir, ARCHIVO);
    }

    public static void log(Context context, String mensaje) {
        Log.i(TAG, mensaje);
        if (context == null) return;
        try {
            String hora = new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date());
            String linea = "[" + hora + "] " + mensaje + "\n";
            
            File archivo = obtenerArchivo(context);
            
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
            File archivo = obtenerArchivo(context);
            if (!archivo.exists()) return "El radar está vacío.";
            
            byte[] buffer = new byte[(int) archivo.length()];
            FileInputStream fis = new FileInputStream(archivo);
            fis.read(buffer);
            fis.close();
            return new String(buffer, "UTF-8");
        } catch (Exception e) {
            return "Error leyendo radar: " + e.getMessage();
        }
    }
    
    public static void limpiar(Context context) {
        try {
            File archivo = obtenerArchivo(context);
            if (archivo.exists()) archivo.delete();
        } catch (Exception ignored) {}
    }
}