package com.firstapp.app.views;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.firstapp.app.R;
import com.firstapp.app.database.Database;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

/**
 * "New shelf": one name field + Save, with the same validation and messages as the old
 * AddCategoryActivity. On success it sends the fragment result {@link #RESULT_KEY} with the new
 * name under {@link #RESULT_NAME}.
 */
public class AddCategorySheet extends BottomSheetDialogFragment {

    public static final String TAG = "AddCategorySheet";
    public static final String RESULT_KEY = "shelf_added";
    public static final String RESULT_NAME = "name";

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.sheet_add_category, container, false);
        EditText nameEdt = view.findViewById(R.id.idEdtCategoryName);
        Database db = Database.getInstance(requireContext());

        Runnable save = () -> {
            String categoryName = nameEdt.getText().toString();
            if (categoryName.isEmpty()) {
                Toast.makeText(requireContext(), R.string.shelf_add_empty, Toast.LENGTH_SHORT).show();
                return;
            }
            if (db.getCategoryId(categoryName) != -1) {
                Toast.makeText(requireContext(), R.string.shelf_add_exists, Toast.LENGTH_SHORT).show();
                return;
            }
            db.addNewCategory(categoryName);
            Toast.makeText(requireContext(), R.string.shelf_added, Toast.LENGTH_SHORT).show();
            Bundle result = new Bundle();
            result.putString(RESULT_NAME, categoryName);
            getParentFragmentManager().setFragmentResult(RESULT_KEY, result);
            dismiss();
        };
        view.findViewById(R.id.idBtnAddCategory).setOnClickListener(v -> save.run());
        nameEdt.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                save.run();
                return true;
            }
            return false;
        });
        SheetInsets.padForNavigationBar(view.findViewById(R.id.add_category_content));
        nameEdt.requestFocus();
        return view;
    }

    @Override
    public void onStart() {
        super.onStart();
        // Open fully expanded, so the field and Save stay above the keyboard.
        if (getDialog() instanceof BottomSheetDialog) {
            ((BottomSheetDialog) getDialog()).getBehavior().setState(
                    com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED);
        }
    }
}
