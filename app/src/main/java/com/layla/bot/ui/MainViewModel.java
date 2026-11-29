package com.layla.bot.ui;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Observer;
import androidx.lifecycle.ViewModel;

import com.layla.bot.domain.ChatParser;
import com.layla.bot.domain.model.Mensaje;
import com.layla.bot.service.BotStatus;
import com.layla.bot.service.BotStatusStore;

import java.util.List;

/**
 * Prepara los datos para MainActivity.
 *
 * Escucha BotStatusStore (la foto cruda) y publica MainUiState
 * (la foto ya procesada para la pantalla).
 */
public class MainViewModel extends ViewModel {

    private final ChatParser chatParser = new ChatParser();
    private final BotStatusStore store = BotStatusStore.get();

    private final MutableLiveData<MainUiState> uiState = new MutableLiveData<>();

    private final Observer<BotStatus> observer = this::onStatusChanged;

    public MainViewModel() {
        // Observamos el store. observeForever se usa porque el ViewModel
        // no tiene ciclo de vida propio; onCleared() quita el observer.
        store.observar().observeForever(observer);
    }

    public LiveData<MainUiState> getUiState() {
        return uiState;
    }

    private void onStatusChanged(BotStatus status) {
        if (status == null) status = BotStatus.vacio();
        List<Mensaje> mensajes = chatParser.parsear(status.conversacion);
        uiState.postValue(new MainUiState(
                status.serviceActive,
                status.estado,
                status.diagnostico,
                status.ultimoEntrante,
                mensajes,
                status.errorBurbuja,
                status.ultimaAccion
        ));
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        store.observar().removeObserver(observer);
    }
}