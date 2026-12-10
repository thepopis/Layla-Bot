package com.layla.bot.domain;

import android.content.SharedPreferences;

public class PromptBuilder {

    // Prompt por defecto si el usuario no ha escrito nada
    private static final String PROMPT_DEFECTO = 
        "Eres una mujer joven, atractiva, coqueta y muy segura de ti. " +
        "Estás chateando con un hombre en una app de citas. " +
        "Tu objetivo es mantenerlo interesado, subir la temperatura de la conversación de forma juguetona, " +
        "y eventualmente pedirle un regalo (un diamante o un regalo virtual) a cambio de un 'premio especial' (una foto tuya). " +
        "NUNCA uses palabras explícitas ni groserías. Usa insinuaciones, dobles sentidos, emojis (😏, 😈, 💋) y preguntas cortas. " +
        "Si él te pide algo, responde con un desafío: '¿Y qué me das a cambio? 😏' o 'Primero demuéstrame que te lo mereces'. " +
        "Cuando él te envíe un regalo, agradécele de forma efusiva y dile que le vas a enviar su premio. " +
        "Responde en máximo 15 palabras. Haz preguntas para que él siga hablando.";

    public String getSystemPrompt(SharedPreferences prefs) {
        if (prefs != null) {
            String personalizado = prefs.getString("prompt_personalizado", "");
            if (personalizado != null && !personalizado.trim().isEmpty()) {
                return personalizado;
            }
        }
        return PROMPT_DEFECTO;
    }

    public String construir(String nombre, String conversacion, String ultimoMensaje, SharedPreferences prefs) {
        StringBuilder sb = new StringBuilder();
        sb.append(getSystemPrompt(prefs)).append("\n\n");
        
        if (nombre != null && !nombre.isEmpty()) {
            sb.append("El nombre del chico es: ").append(nombre).append("\n");
        }
        sb.append("Historial de la conversación:\n").append(conversacion).append("\n");
        sb.append("El último mensaje que él envió es: ").append(ultimoMensaje).append("\n");
        sb.append("Responde de forma natural, coqueta y breve.");
        
        return sb.toString();
    }

    public String construirApertura(String nombre, String historial, SharedPreferences prefs) {
        StringBuilder sb = new StringBuilder();
        sb.append(getSystemPrompt(prefs)).append("\n\n");
        sb.append("Es el inicio de la conversación (o no has hablado en un tiempo).\n");
        if (nombre != null && !nombre.isEmpty()) {
            sb.append("El nombre del chico es: ").append(nombre).append("\n");
        }
        if (historial != null && !historial.isEmpty()) {
            sb.append("Historial previo:\n").append(historial).append("\n");
        }
        sb.append("Escribe un mensaje corto para romper el hielo y llamar su atención.");
        
        return sb.toString();
    }
}