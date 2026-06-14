package com.techiguru.FP.aarogya;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import java.util.List;

public class ChatAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
    private List<ChatMessage> messages;
    private OnChatActionListener actionListener;

    public interface OnChatActionListener {
        void onSpeak(String text);
        void onCallAmbulance();
    }

    public ChatAdapter(List<ChatMessage> messages, OnChatActionListener actionListener) {
        this.messages = messages;
        this.actionListener = actionListener;
    }

    @Override
    public int getItemViewType(int position) {
        return messages.get(position).getType();
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        if (viewType == ChatMessage.TYPE_USER) {
            View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_chat_user, parent, false);
            return new UserViewHolder(view);
        } else {
            View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_chat_ai, parent, false);
            return new AiViewHolder(view);
        }
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        ChatMessage message = messages.get(position);
        if (holder instanceof UserViewHolder) {
            ((UserViewHolder) holder).tvMessage.setText(message.getContent());
        } else if (holder instanceof AiViewHolder) {
            AiViewHolder aiHolder = (AiViewHolder) holder;
            aiHolder.tvMessage.setText(message.getContent());
            
            aiHolder.btnSpeak.setOnClickListener(v -> {
                if (actionListener != null) {
                    actionListener.onSpeak(message.getContent());
                }
            });

            // Show ambulance button only if content contains "URGENCY: HIGH"
            if (message.getContent().toUpperCase().contains("URGENCY: HIGH")) {
                aiHolder.btnAmbulance.setVisibility(View.VISIBLE);
                aiHolder.btnAmbulance.setOnClickListener(v -> {
                    if (actionListener != null) {
                        actionListener.onCallAmbulance();
                    }
                });
            } else {
                aiHolder.btnAmbulance.setVisibility(View.GONE);
            }

            // Logic to show data card can be added here based on message content
            aiHolder.llDataCard.setVisibility(View.GONE);
        }
    }

    @Override
    public int getItemCount() {
        return messages.size();
    }

    static class UserViewHolder extends RecyclerView.ViewHolder {
        TextView tvMessage;
        UserViewHolder(View itemView) {
            super(itemView);
            tvMessage = itemView.findViewById(R.id.tv_message);
        }
    }

    static class AiViewHolder extends RecyclerView.ViewHolder {
        TextView tvMessage;
        ImageButton btnSpeak;
        com.google.android.material.button.MaterialButton btnAmbulance;
        View llDataCard;
        AiViewHolder(View itemView) {
            super(itemView);
            tvMessage = itemView.findViewById(R.id.tv_message);
            btnSpeak = itemView.findViewById(R.id.btn_speak);
            btnAmbulance = itemView.findViewById(R.id.btn_ambulance);
            llDataCard = itemView.findViewById(R.id.ll_data_card);
        }
    }
}