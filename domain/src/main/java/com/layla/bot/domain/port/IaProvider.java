package com.layla.bot.domain.port;

import com.layla.core.Result;

/**
 * Contrato de un proveedor de IA.
 * :app implementa este puerto con CloudflareRepository (y en el futuro, otros).
 */
public interface IaProvider {

    /** Nombre legible del proveedor: "Cloudflare", "OpenAI", etc. */
    String nombre();

    /**
     * Genera una respuesta a partir de un system prompt y un mensaje.
     * No lanza excepciones: devuelve Result.ok o Result.error con un mensaje.
     */
    Result<String, String> generar(String systemPrompt, String mensaje);
}