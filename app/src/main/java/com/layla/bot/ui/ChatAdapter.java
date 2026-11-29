package com.layla.bot.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.layla.bot.R;
import com.layla.bot.domain.model.Mensaje;

import java.util.Objects;

/**
 * Adapter del chat: pinta una burbuja por mensaje.
 * Usa ListAdapter + DiffUtil para repintar solo lo que cambia.
 */
public class ChatAdapter extends ListAdapter<Mensaje, ChatAdapter.VH> {

    public ChatAdapter() {
        super(DIFF);
    }

    private static final DiffUtil.ItemCallback<Mensaje> DIFF =
            new DiffUtil.ItemCallback<Mensaje>() {
                @Override
                public boolean areItemsTheSame(@NonNull Mensaje a, @NonNull Mensaje b) {
                    // No tenemos id; comparamos autor + texto.
                    return a.getAutor() == b.getAutor()
                            && Objects.equals(a.getTexto(), b.getTexto());
                }

                @Override
                public boolean areContentsTheSame(@NonNull Mensaje a, @NonNull Mensaje b) {
                    return areItemsTheSame(a, b);
                }
            };

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_chat, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH holder, int position) {
        Mensaje m = getItem(position);
        boolean mio = m.getAutor() == Mensaje.Autor.YO;
        holder.bind(m.getTexto(), mio);
    }

    static class VH extends RecyclerView.ViewHolder {
        final TextView tvEl;
        final TextView tvYo;

        VH(@NonNull View itemView) {
            super(itemView);
            tvEl = itemView.findViewById(R.id.tv_burbuja_el);
            tvYo = itemView.findViewById(R.id.tv_burbuja_yo);
        }

        void bind(String texto, boolean mio) {
            if (mio) {
                tvYo.setText(texto);
                tvYo.setVisibility(View.VISIBLE);
                tvEl.setVisibility(View.GONE);
            } else {
                tvEl.setText(texto);
                tvEl.setVisibility(View.VISIBLE);
                tvYo.setVisibility(View.GONE);
            }
        }
    }
}