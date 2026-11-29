package com.layla.bot.data;

import java.io.IOException;

public class IaRepository {

    private final CloudflareRepository cloudflare = new CloudflareRepository();
    private volatile String ultimoProveedor = "";

    public String getUltimoProveedor() {
        return ultimoProveedor;
    }

    /** Llamar desde un hilo secundario. */
    public String generar(String cfAccount, String cfToken,
                          String systemPrompt, String mensaje) throws IOException {
        boolean hayCloudflare = !vacio(cfAccount) && !vacio(cfToken);
        if (!hayCloudflare) {
            throw new IOException("No hay clave de Cloudflare guardada");
        }

        String promptCompleto = systemPrompt + "\n\n" + mensaje;
        String r = cloudflare.generarRespuesta(
                cfAccount.trim(), cfToken.trim(), promptCompleto);
        ultimoProveedor = "Cloudflare";
        return r;
    }

    private boolean vacio(String s) {
        return s == null || s.trim().isEmpty();
    }
}