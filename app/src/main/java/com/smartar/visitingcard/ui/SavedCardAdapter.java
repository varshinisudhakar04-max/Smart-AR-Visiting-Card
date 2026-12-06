package com.smartar.visitingcard.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.smartar.visitingcard.databinding.ItemSavedCardBinding;
import com.smartar.visitingcard.model.VisitingCard;

import java.util.ArrayList;
import java.util.List;

/**
 * RecyclerView adapter displaying saved visiting cards with quick Call, AR View, Edit, and Delete actions.
 */
public class SavedCardAdapter extends RecyclerView.Adapter<SavedCardAdapter.CardViewHolder> {

    public interface CardActionListener {
        void onViewAr(VisitingCard card);
        void onCall(VisitingCard card);
        void onEdit(VisitingCard card);
        void onDelete(VisitingCard card);
    }

    private final List<VisitingCard> cards = new ArrayList<>();
    private final CardActionListener listener;

    public SavedCardAdapter(CardActionListener listener) {
        this.listener = listener;
    }

    public void submitList(List<VisitingCard> newCards) {
        cards.clear();
        if (newCards != null) {
            cards.addAll(newCards);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public CardViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemSavedCardBinding binding = ItemSavedCardBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new CardViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull CardViewHolder holder, int position) {
        holder.bind(cards.get(position));
    }

    @Override
    public int getItemCount() {
        return cards.size();
    }

    class CardViewHolder extends RecyclerView.ViewHolder {

        private final ItemSavedCardBinding binding;

        CardViewHolder(ItemSavedCardBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(VisitingCard card) {
            binding.tvItemAvatar.setText(card.getInitials());

            String title = !card.getFullName().isEmpty()
                    ? card.getFullName()
                    : (!card.getCompanyName().isEmpty() ? card.getCompanyName() : "Unnamed Contact");
            binding.tvItemName.setText(title);

            if (!card.getDesignation().isEmpty()) {
                binding.tvItemDesignation.setVisibility(View.VISIBLE);
                binding.tvItemDesignation.setText(card.getDesignation());
            } else {
                binding.tvItemDesignation.setVisibility(View.GONE);
            }

            if (!card.getCompanyName().isEmpty() && !card.getCompanyName().equals(title)) {
                binding.tvItemCompany.setVisibility(View.VISIBLE);
                binding.tvItemCompany.setText(card.getCompanyName());
            } else {
                binding.tvItemCompany.setVisibility(View.GONE);
            }

            if (!card.getPhoneNumber().isEmpty()) {
                binding.tvItemPhone.setVisibility(View.VISIBLE);
                binding.tvItemPhone.setText(card.getPhoneNumber());
            } else {
                binding.tvItemPhone.setVisibility(View.GONE);
            }

            if (!card.getEmail().isEmpty()) {
                binding.tvItemEmail.setVisibility(View.VISIBLE);
                binding.tvItemEmail.setText(card.getEmail());
            } else {
                binding.tvItemEmail.setVisibility(View.GONE);
            }

            binding.btnItemCall.setAlpha(!card.getPhoneNumber().isEmpty() ? 1.0f : 0.4f);

            binding.getRoot().setOnClickListener(v -> listener.onViewAr(card));
            binding.btnItemArView.setOnClickListener(v -> listener.onViewAr(card));
            binding.btnItemCall.setOnClickListener(v -> listener.onCall(card));
            binding.btnItemEdit.setOnClickListener(v -> listener.onEdit(card));
            binding.btnItemDelete.setOnClickListener(v -> listener.onDelete(card));
        }
    }
}
