package com.smartar.visitingcard.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.smartar.visitingcard.databinding.ItemRegisteredCardBinding;
import com.smartar.visitingcard.model.VisitingCard;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * RecyclerView adapter for managing registered ARCore Augmented Image visiting cards.
 */
public class RegisteredCardAdapter extends RecyclerView.Adapter<RegisteredCardAdapter.RegisteredViewHolder> {

    public interface Listener {
        void onCardClicked(VisitingCard card);
        void onCallClicked(VisitingCard card);
        void onDeleteClicked(VisitingCard card);
    }

    private final List<VisitingCard> items = new ArrayList<>();
    private final Listener listener;

    public RegisteredCardAdapter(Listener listener) {
        this.listener = listener;
    }

    public void submitList(List<VisitingCard> cards) {
        items.clear();
        if (cards != null) {
            items.addAll(cards);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public RegisteredViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemRegisteredCardBinding binding = ItemRegisteredCardBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new RegisteredViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull RegisteredViewHolder holder, int position) {
        holder.bind(items.get(position));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    class RegisteredViewHolder extends RecyclerView.ViewHolder {

        private final ItemRegisteredCardBinding binding;

        RegisteredViewHolder(ItemRegisteredCardBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(VisitingCard card) {
            binding.tvRegItemName.setText(card.getFullName().isEmpty() ? card.getUniqueId() : card.getFullName());

            if (!card.getDesignation().isEmpty()) {
                binding.tvRegItemRole.setVisibility(View.VISIBLE);
                binding.tvRegItemRole.setText(card.getDesignation());
            } else {
                binding.tvRegItemRole.setVisibility(View.GONE);
            }

            if (!card.getCompanyName().isEmpty()) {
                binding.tvRegItemCompany.setVisibility(View.VISIBLE);
                binding.tvRegItemCompany.setText(card.getCompanyName());
            } else {
                binding.tvRegItemCompany.setVisibility(View.GONE);
            }

            StringBuilder contact = new StringBuilder();
            if (!card.getPhoneNumber().isEmpty()) {
                contact.append(card.getPhoneNumber());
            }
            if (!card.getEmail().isEmpty()) {
                if (contact.length() > 0) {
                    contact.append("  •  ");
                }
                contact.append(card.getEmail());
            }
            binding.tvRegItemContact.setText(contact.toString());
            binding.tvRegItemContact.setVisibility(contact.length() > 0 ? View.VISIBLE : View.GONE);

            binding.tvRegItemUniqueId.setText("ID: " + card.getUniqueId());

            if (card.isSampleTarget()) {
                binding.tvRegItemSampleBadge.setVisibility(View.VISIBLE);
                binding.btnRegItemDelete.setVisibility(View.GONE);
            } else {
                binding.tvRegItemSampleBadge.setVisibility(View.GONE);
                binding.btnRegItemDelete.setVisibility(View.VISIBLE);
            }

            binding.btnRegItemCall.setAlpha(card.getPhoneNumber().isEmpty() ? 0.35f : 1.0f);

            Bitmap thumb = decodeThumbnail(binding.getRoot().getContext(), card.getImagePath());
            binding.ivRegItemThumb.setImageBitmap(thumb);

            binding.getRoot().setOnClickListener(v -> listener.onCardClicked(card));
            binding.btnRegItemCall.setOnClickListener(v -> listener.onCallClicked(card));
            binding.btnRegItemDelete.setOnClickListener(v -> listener.onDeleteClicked(card));
        }

        private Bitmap decodeThumbnail(Context context, String path) {
            if (path == null || path.isEmpty()) {
                return null;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = 4;
            if (path.startsWith("asset://")) {
                String asset = path.substring("asset://".length());
                try (InputStream is = context.getAssets().open(asset)) {
                    return BitmapFactory.decodeStream(is, null, opts);
                } catch (IOException e) {
                    return null;
                }
            }
            File file = new File(path);
            if (!file.exists()) {
                return null;
            }
            return BitmapFactory.decodeFile(path, opts);
        }
    }
}
