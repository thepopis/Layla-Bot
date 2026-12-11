package com.layla.bot.ui;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;
import androidx.lifecycle.ViewModel;

import com.layla.bot.domain.BotStatus;
import com.layla.bot.domain.ChatParser;
import com.layla.bot.domain.model.Mensaje;
import com.layla.bot.service.BotStatusStore;

import java.util.List;

public class MainViewModel extends ViewModel {

    private final ChatParser chatParser = new ChatParser();
    private final BotStatusStore store = BotStatusStore.get();
    private final MediatorLiveData<MainUiState> uiState = new MediatorLiveData<>();

    public MainViewModel() {
        uiState.addSource(store.observar(), this::onStatusChanged);
    }

    public LiveData<MainUiState> getUiState() {
        return uiState;
    }

    private void onStatusChanged(BotStatus status) {
        BotStatus actual = status != null ? status : BotStatus.vacio();
        List<Mensaje> mensajes = chatParser.parsear(actual.conversacion);
        uiState.setValue(new MainUiState(
                actual.serviceActive,
                actual.estado,
                actual.diagnostico,
                actual.ultimoEntrante,
                mensajes,
                actual.errorBurbuja,
                actual.ultimaAccion
        ));
    }
}
