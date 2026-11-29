package com.layla.bot.service;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.layla.bot.domain.BotStatus;

/**
 * "Sitio donde vive la foto del estado" y donde todos miran.
 *
 * Es un singleton de proceso: hay uno solo en toda la app.
 * - El servicio escribe con {@link #mutar(Mutador)}.
 * - La pantalla se suscribe con {@link #observar()} y recibe la foto
 *   cada vez que cambia.
 *
 * Es thread-safe: se puede llamar desde cualquier hilo.
 */
public final class BotStatusStore {

    private static final BotStatusStore INSTANCIA = new BotStatusStore();

    public static BotStatusStore get() {
        return INSTANCIA;
    }

    private final MutableLiveData<BotStatus> live = new MutableLiveData<>(BotStatus.vacio());

    private BotStatusStore() {}

    /** Devuelve el LiveData para que la pantalla lo observe. */
    public LiveData<BotStatus> observar() {
        return live;
    }

    /** Devuelve la foto actual (para quien no quiera observar). */
    public BotStatus actual() {
        BotStatus s = live.getValue();
        return s != null ? s : BotStatus.vacio();
    }

    /** Aplica un cambio a la foto actual y publica la nueva. */
    public void mutar(Mutador mutador) {
        BotStatus actual = actual();
        BotStatus.Builder b = actual.toBuilder();
        mutador.aplicar(b);
        publicar(b.build());
    }

    /** Reemplaza la foto entera (útil para resetear). */
    public void reemplazar(BotStatus nueva) {
        publicar(nueva);
    }

    private void publicar(BotStatus nueva) {
        live.postValue(nueva);
    }

    public interface Mutador {
        void aplicar(BotStatus.Builder builder);
    }
}