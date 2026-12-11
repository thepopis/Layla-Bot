package com.layla.bot.ui;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;
import androidx.lifecycle.MutableLiveData;

import com.layla.bot.R;
import com.layla.bot.data.IaRepository;
import com.layla.bot.data.SecurePrefs;
import com.layla.bot.data.SettingsRepository;
import com.layla.bot.domain.BotStatus;
import com.layla.bot.domain.ChatParser;
import com.layla.bot.domain.PromptBuilder;
import com.layla.bot.domain.model.Mensaje;
import com.layla.bot.service.BotStatusStore;

import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Cambios:
 *  - El chat solo se re-parsea cuando cambia la conversación (no en cada tick de diagnóstico).
 *  - La prueba de IA vive aquí: sobrevive a rotaciones y no retiene la Activity.
 *  - La lista de mensajes nunca es null.
 */
public class MainViewModel extends AndroidViewModel {

    private final ChatParser chatParser = new ChatParser();
    private final BotStatusStore store = BotStatusStore.get();
    private final SettingsRepository ajustes;
    private final ExecutorService io = Executors.newSingleThreadExecutor();

    private final MediatorLiveData<MainUiState> uiState = new MediatorLiveData<>();
    private final MutableLiveData<IaTestState> iaTest = new MutableLiveData<>(IaTestState.inactivo());

    private boolean hayCache;
    private Object ultimaConversacion;
    private List<Mensaje> ultimosMensajes = Collections.emptyList();

    public MainViewModel(@NonNull Application app) {
        super(app);
        ajustes = new SettingsRepository(app);
        uiState.addSource(store.observar(), this::onStatusChanged);
    }

    public LiveData<MainUiState> getUiState() {
        return uiState;
    }

    public LiveData<IaTestState> getIaTest() {
        return iaTest;
    }

    // ------------------------------------------------------------------

    private void onStatusChanged(BotStatus status) {
        BotStatus actual = status != null ? status : BotStatus.vacio();

        if (!hayCache || !Objects.equals(ultimaConversacion, actual.conversacion)) {
            List<Mensaje> parseados = chatParser.parsear(actual.conversacion);
            ultimosMensajes = parseados != null ? parseados : Collections.<Mensaje>emptyList();
            ultimaConversacion = actual.conversacion;
            hayCache = true;
        }

        uiState.setValue(new MainUiState(
                actual.serviceActive,
                actual.estado,
                actual.diagnostico,
                actual.ultimoEntrante,
                ultimosMensajes,
                actual.errorBurbuja,
                actual.ultimaAccion
        ));
    }

    public void probarIa() {
        IaTestState actual = iaTest.getValue();
        if (actual != null && actual.ejecutando) return;

        final Application app = getApplication();
        if (!ajustes.tieneCredencialesIa()) {
            iaTest.setValue(IaTestState.resultado(app.getString(R.string.ia_faltan_credenciales)));
            return;
        }
        iaTest.setValue(IaTestState.ejecutando(app.getString(R.string.ia_probando)));

        io.execute(() -> {
            String salida;
            try {
                IaRepository ia = new IaRepository();
                String systemPrompt = new PromptBuilder().getSystemPrompt(SecurePrefs.get(app));
                String respuesta = ia.generar(
                        ajustes.getCfAccount(),
                        ajustes.getCfToken(),
                        systemPrompt,
                        "Saluda en una frase corta en español, siguiendo las reglas de estilo."
                );
                String texto = respuesta != null ? respuesta.trim() : "";
                salida = "[" + ia.getUltimoProveedor() + "] " + texto;
            } catch (Exception e) {
                String msg = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
                salida = app.getString(R.string.ia_error, msg);
            }
            iaTest.postValue(IaTestState.resultado(salida));
        });
    }

    @Override
    protected void onCleared() {
        io.shutdownNow();
    }
}
