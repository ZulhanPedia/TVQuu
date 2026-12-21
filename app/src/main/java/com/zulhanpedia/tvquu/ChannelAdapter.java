package com.zulhanpedia.tvquu;

import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class ChannelAdapter extends RecyclerView.Adapter<ChannelAdapter.ViewHolder> {
    public interface OnItemActionListener {
        void onPlayChannel(Channel channel);
        void onToggleFavorite(Channel channel);
    }

    private final List<Channel> channels = new ArrayList<>();
    private Set<String> favorites = new HashSet<>();
    private final OnItemActionListener listener;
    private int textMode = 0; // 0=Normal, 1=Besar (STB), 2=TV Tabung

    public ChannelAdapter(OnItemActionListener listener) {
        this.listener = listener;
    }

    public void setTextMode(int mode) {
        this.textMode = mode;
        notifyDataSetChanged();
    }

    public void setChannelData(List<Channel> list, Set<String> favs) {
        channels.clear();
        if (list != null) channels.addAll(list);
        favorites = favs != null ? new HashSet<>(favs) : new HashSet<String>();
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_channel, parent, false);
        return new ViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder h, int position) {
        float nameSp = textMode == 2 ? 20f : (textMode == 1 ? 16.5f : 14f);
        float metaSp = textMode == 2 ? 14f : (textMode == 1 ? 12.5f : 11.5f);
        float numSp = textMode == 2 ? 13f : (textMode == 1 ? 12f : 11f);
        float initSp = textMode == 2 ? 20f : (textMode == 1 ? 18f : 16f);
        float favSp = textMode == 2 ? 24f : (textMode == 1 ? 22f : 20f);
        int stageDp = textMode == 2 ? 120 : (textMode == 1 ? 106 : 96);

        h.txtName.setTextSize(TypedValue.COMPLEX_UNIT_SP, nameSp);
        h.txtMeta.setTextSize(TypedValue.COMPLEX_UNIT_SP, metaSp);
        h.txtNumber.setTextSize(TypedValue.COMPLEX_UNIT_SP, numSp);
        h.txtInitials.setTextSize(TypedValue.COMPLEX_UNIT_SP, initSp);
        h.btnFavorite.setTextSize(TypedValue.COMPLEX_UNIT_SP, favSp);

        float density = h.itemView.getResources().getDisplayMetrics().density;
        ViewGroup.LayoutParams slp = h.logoStage.getLayoutParams();
        slp.height = Math.round(stageDp * density);
        h.logoStage.setLayoutParams(slp);

        Channel ch = channels.get(position);
        h.txtInitials.setText(ch.getInitials());
        h.txtNumber.setText(String.format(Locale.US, "%02d", ch.number));
        h.txtName.setText(ch.name);
        int count = Math.max(1, ch.sources.size());
        h.txtMeta.setText(ch.category + " · " + count + " link");

        LogoLoader.load(ch.logoUrl, h.imgLogo, h.txtInitials);

        boolean isFav = favorites.contains(ch.id);
        h.btnFavorite.setText(isFav ? "♥" : "♡");
        h.btnFavorite.setTextColor(isFav ? 0xFFE11D48 : 0xFF94A3B8);

        h.itemView.setOnClickListener(view -> listener.onPlayChannel(ch));
        h.btnFavorite.setOnClickListener(view -> listener.onToggleFavorite(ch));
    }

    @Override
    public int getItemCount() {
        return channels.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final FrameLayout logoStage;
        final ImageView imgLogo;
        final TextView txtInitials;
        final TextView txtNumber;
        final TextView txtName;
        final TextView txtMeta;
        final TextView btnFavorite;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            logoStage = itemView.findViewById(R.id.logoStage);
            imgLogo = itemView.findViewById(R.id.imgChannelLogo);
            txtInitials = itemView.findViewById(R.id.txtInitials);
            txtNumber = itemView.findViewById(R.id.txtNumber);
            txtName = itemView.findViewById(R.id.txtName);
            txtMeta = itemView.findViewById(R.id.txtMeta);
            btnFavorite = itemView.findViewById(R.id.btnFavorite);
        }
    }
}
