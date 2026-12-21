package com.zulhanpedia.tvquu;

import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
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
        void onPlayVideo(VideoItem video);
    }

    private final List<Channel> channels = new ArrayList<>();
    private final List<VideoItem> videos = new ArrayList<>();
    private Set<String> favorites = new HashSet<>();
    private final OnItemActionListener listener;
    private boolean videoMode = false;
    private int textMode = 0; // 0=Normal, 1=Besar (STB), 2=TV Tabung

    public ChannelAdapter(OnItemActionListener listener) {
        this.listener = listener;
    }

    public void setTextMode(int mode) {
        this.textMode = mode;
        notifyDataSetChanged();
    }

    public void setChannelData(List<Channel> list, Set<String> favs) {
        this.videoMode = false;
        channels.clear();
        if (list != null) channels.addAll(list);
        favorites = favs != null ? new HashSet<>(favs) : new HashSet<String>();
        notifyDataSetChanged();
    }

    public void setVideoData(List<VideoItem> list) {
        this.videoMode = true;
        videos.clear();
        if (list != null) videos.addAll(list);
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
        float nameSp = textMode == 2 ? 22f : (textMode == 1 ? 18f : 15f);
        float metaSp = textMode == 2 ? 15f : (textMode == 1 ? 13f : 12f);
        float numSp = textMode == 2 ? 13f : (textMode == 1 ? 12f : 10.5f);
        float initSp = textMode == 2 ? 18f : (textMode == 1 ? 16f : 14f);
        float starSp = textMode == 2 ? 26f : (textMode == 1 ? 23f : 20f);
        int badgeDp = textMode == 2 ? 56 : (textMode == 1 ? 50 : 44);
        int padDp = textMode == 2 ? 18 : (textMode == 1 ? 15 : 12);

        h.txtName.setTextSize(TypedValue.COMPLEX_UNIT_SP, nameSp);
        h.txtMeta.setTextSize(TypedValue.COMPLEX_UNIT_SP, metaSp);
        h.txtNumber.setTextSize(TypedValue.COMPLEX_UNIT_SP, numSp);
        h.txtInitials.setTextSize(TypedValue.COMPLEX_UNIT_SP, initSp);
        h.btnFavorite.setTextSize(TypedValue.COMPLEX_UNIT_SP, starSp);

        float density = h.itemView.getResources().getDisplayMetrics().density;
        int badgePx = Math.round(badgeDp * density);
        ViewGroup.LayoutParams blp = h.txtInitials.getLayoutParams();
        blp.width = badgePx;
        blp.height = badgePx;
        h.txtInitials.setLayoutParams(blp);

        int padPx = Math.round(padDp * density);
        h.itemView.setPadding(padPx, padPx, padPx, padPx);

        if (videoMode) {
            VideoItem v = videos.get(position);
            h.txtInitials.setText(v.getBadge());
            h.txtNumber.setText(VideoItem.SOURCE_YOUTUBE.equals(v.sourceType) ? "YOUTUBE EMBED" : "BEBAS IKLAN");
            h.txtName.setText(v.title);
            h.txtMeta.setText(v.subtitle);
            h.btnFavorite.setVisibility(View.GONE);
            h.itemView.setOnClickListener(view -> listener.onPlayVideo(v));
        } else {
            Channel ch = channels.get(position);
            h.txtInitials.setText(ch.getInitials());
            h.txtNumber.setText(String.format(Locale.US, "CH %02d", ch.number));
            h.txtName.setText(ch.name);
            int count = ch.sources.size();
            h.txtMeta.setText(ch.category + " · " + count + " server");

            h.btnFavorite.setVisibility(View.VISIBLE);
            boolean isFav = favorites.contains(ch.id);
            h.btnFavorite.setText(isFav ? "★" : "☆");
            h.btnFavorite.setTextColor(isFav ? 0xFFFACC15 : 0xFFCBD5E1);

            h.itemView.setOnClickListener(view -> listener.onPlayChannel(ch));
            h.btnFavorite.setOnClickListener(view -> listener.onToggleFavorite(ch));
        }
    }

    @Override
    public int getItemCount() {
        return videoMode ? videos.size() : channels.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView txtInitials;
        final TextView txtNumber;
        final TextView txtName;
        final TextView txtMeta;
        final TextView btnFavorite;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            txtInitials = itemView.findViewById(R.id.txtInitials);
            txtNumber = itemView.findViewById(R.id.txtNumber);
            txtName = itemView.findViewById(R.id.txtName);
            txtMeta = itemView.findViewById(R.id.txtMeta);
            btnFavorite = itemView.findViewById(R.id.btnFavorite);
        }
    }
}
