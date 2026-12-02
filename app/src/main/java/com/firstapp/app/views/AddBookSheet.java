package com.firstapp.app.views;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.firstapp.app.R;
import com.firstapp.app.activities.AbstractActivity;
import com.firstapp.app.activities.AddBookActivity;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

/** The Scan button's sheet: "Scan barcode" (primary) or "Add manually". */
public class AddBookSheet extends BottomSheetDialogFragment {

    public static final String TAG = "AddBookSheet";

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.sheet_add_book, container, false);
        view.findViewById(R.id.option_scan).setOnClickListener(v -> {
            dismiss();
            if (getActivity() instanceof AbstractActivity) {
                ((AbstractActivity) getActivity()).startScanFlow();
            }
        });
        view.findViewById(R.id.option_manual).setOnClickListener(v -> {
            dismiss();
            startActivity(new Intent(requireContext(), AddBookActivity.class));
        });
        SheetInsets.padForNavigationBar(view);
        return view;
    }
}
