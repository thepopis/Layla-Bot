package com.layla.bot.data;

import android.content.Context;
import android.util.Log;

import com.layla.bot.accessibility.Config;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;

/**
 * Persistencia del volcado del modo espía.
 *  - try-with-resources en todo.
 *  - Lectura completa garantizada (bucle) y sin el bug de read() == -1.
 *  - Recorte alineado a salto de línea / carácter UTF-8 y vía archivo temporal.
 *  - Sincronizado: pensado para llamarse desde un hilo de fondo.
 */
public final class DumpRepository {

    private static final String TAG = "DumpRepository";
    private static final Object LOCK = new Object();

    private final File archivo;

    public DumpRepository(Context context) {
        this.archivo = new File(context.getApplicationContext().getFilesDir(), Config.ARCHIVO_DUMP);
    }

    public File archivo() {
        return archivo;
    }

    public boolean estaVacio() {
        return !archivo.exists() || archivo.length() == 0;
    }

    public void agregar(String dump) {
        synchronized (LOCK) {
            try (FileOutputStream fos = new FileOutputStream(archivo, true)) {
                fos.write(dump.getBytes(StandardCharsets.UTF_8));
                fos.write('\n');
            } catch (IOException e) {
                Log.e(TAG, "No pude guardar el volcado", e);
                return;
            }
            recortarSiHaceFalta();
        }
    }

    public String leer() {
        synchronized (LOCK) {
            if (!archivo.exists()) return "";
            try (FileInputStream in = new FileInputStream(archivo);
                 ByteArrayOutputStream out = new ByteArrayOutputStream((int) Math.max(archivo.length(), 32))) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
                return new String(out.toByteArray(), StandardCharsets.UTF_8);
            } catch (IOException e) {
                Log.e(TAG, "No pude leer el volcado", e);
                return "";
            }
        }
    }

    public void limpiar() {
        synchronized (LOCK) {
            if (archivo.exists() && !archivo.delete()) {
                Log.w(TAG, "No se pudo borrar el volcado");
            }
        }
    }

    // ------------------------------------------------------------------

    /** Conserva la mitad final del archivo, empezando en una línea completa. */
    private void recortarSiHaceFalta() {
        if (archivo.length() <= Config.MAX_BYTES_DUMP) return;

        File tmp = new File(archivo.getParentFile(), archivo.getName() + ".tmp");
        try (RandomAccessFile raf = new RandomAccessFile(archivo, "r")) {
            long total = raf.length();
            long desde = total / 2;
            byte[] resto = new byte[(int) (total - desde)];
            raf.seek(desde);
            raf.readFully(resto);

            int inicio = 0;
            while (inicio < resto.length && resto[inicio] != '\n') inicio++;
            if (inicio < resto.length) {
                inicio++; // saltar el '\n'
            } else {
                inicio = 0; // sin saltos de línea: al menos no partir un carácter UTF-8
                while (inicio < resto.length && (resto[inicio] & 0xC0) == 0x80) inicio++;
            }

            try (FileOutputStream fos = new FileOutputStream(tmp, false)) {
                fos.write(resto, inicio, resto.length - inicio);
            }
        } catch (IOException e) {
            Log.e(TAG, "No pude recortar el volcado", e);
            tmp.delete();
            return;
        }

        if (!tmp.renameTo(archivo)) {
            Log.e(TAG, "No pude reemplazar el volcado recortado");
            tmp.delete();
        }
    }
}
