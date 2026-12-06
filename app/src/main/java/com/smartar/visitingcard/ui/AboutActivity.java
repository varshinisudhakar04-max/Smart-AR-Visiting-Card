package com.smartar.visitingcard.ui;

import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

import com.smartar.visitingcard.databinding.ActivityAboutBinding;

/**
 * Displays college mini-project details, architecture workflow, tech stack, and sample card data.
 */
public class AboutActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ActivityAboutBinding binding = ActivityAboutBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        binding.btnBackAbout.setOnClickListener(v -> finish());
    }
}
