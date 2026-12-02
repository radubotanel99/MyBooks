package com.firstapp.app.views;

import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.firstapp.app.R;
import com.firstapp.app.database.Database;
import com.firstapp.app.helperclasses.FilterListener;
import com.firstapp.app.objects.Category;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;

import java.util.ArrayList;

/**
 * Library filters: author, shelf, read status, lent status. Same filter model and FilterListener
 * callback as before; the UI uses dropdowns and chips instead of checkboxes, spinners and radio
 * buttons ("Any" = that filter is off).
 */
public class FilterBottomSheet extends BottomSheetDialogFragment {

    private static final String ARG_AUTHOR_ON = "authorOn";
    private static final String ARG_CATEGORY_ON = "categoryOn";
    private static final String ARG_READ_ON = "readOn";
    private static final String ARG_LENT_ON = "lentOn";
    private static final String ARG_READ_VALUE = "readValue";
    private static final String ARG_LENT_VALUE = "lentValue";
    private static final String ARG_AUTHOR = "author";
    private static final String ARG_CATEGORY = "category";

    private FilterListener filterListener;
    private Database db;
    private MaterialAutoCompleteTextView authorDropdown, categoryDropdown;
    private ChipGroup readGroup, lentGroup;
    private final ArrayList<String> authors = new ArrayList<>();
    private final ArrayList<String> categories = new ArrayList<>();

    public FilterBottomSheet() {
        // Required by the fragment framework (recreation after rotation).
    }

    public static FilterBottomSheet newInstance(boolean authorIsChecked, boolean categoryIsChecked,
                                                boolean readStatusIsChecked, boolean lentStatusIsChecked,
                                                boolean readRdBtnChecked, boolean lentRdBtnChecked,
                                                String authorSelected, String categorySelected) {
        Bundle args = new Bundle();
        args.putBoolean(ARG_AUTHOR_ON, authorIsChecked);
        args.putBoolean(ARG_CATEGORY_ON, categoryIsChecked);
        args.putBoolean(ARG_READ_ON, readStatusIsChecked);
        args.putBoolean(ARG_LENT_ON, lentStatusIsChecked);
        args.putBoolean(ARG_READ_VALUE, readRdBtnChecked);
        args.putBoolean(ARG_LENT_VALUE, lentRdBtnChecked);
        args.putString(ARG_AUTHOR, authorSelected);
        args.putString(ARG_CATEGORY, categorySelected);
        FilterBottomSheet sheet = new FilterBottomSheet();
        sheet.setArguments(args);
        return sheet;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.bottom_sheet_filter, container, false);
        db = Database.getInstance(requireContext());
        authorDropdown = view.findViewById(R.id.idSpnAuthor);
        categoryDropdown = view.findViewById(R.id.idSpnCategory);
        readGroup = view.findViewById(R.id.radioReadStatus);
        lentGroup = view.findViewById(R.id.radioLentStatus);

        addDataToDropdowns();
        restoreState();
        view.findViewById(R.id.clearButton).setOnClickListener(v -> clearSelections());
        view.findViewById(R.id.applyButton).setOnClickListener(v -> apply());
        SheetInsets.padForNavigationBar(view.findViewById(R.id.filter_content));
        return view;
    }

    private void addDataToDropdowns() {
        authors.clear();
        authors.add(getString(R.string.filter_all_authors));
        for (String author : db.getAuthors()) {
            if (!author.equals("")) {
                authors.add(author);
            }
        }
        authorDropdown.setAdapter(new ArrayAdapter<>(requireContext(), R.layout.item_dropdown, authors));

        categories.clear();
        categories.add(getString(R.string.filter_all_shelves));
        for (Category cat : db.allCategories()) {
            categories.add(cat.getName());
        }
        categoryDropdown.setAdapter(new ArrayAdapter<>(requireContext(), R.layout.item_dropdown, categories));
    }

    private void restoreState() {
        Bundle args = getArguments() != null ? getArguments() : new Bundle();
        String author = args.getString(ARG_AUTHOR);
        String category = args.getString(ARG_CATEGORY);
        boolean authorOn = args.getBoolean(ARG_AUTHOR_ON) && authors.contains(author);
        boolean categoryOn = args.getBoolean(ARG_CATEGORY_ON) && categories.contains(category);
        authorDropdown.setText(authorOn ? author : authors.get(0), false);
        categoryDropdown.setText(categoryOn ? category : categories.get(0), false);

        if (args.getBoolean(ARG_READ_ON)) {
            readGroup.check(args.getBoolean(ARG_READ_VALUE) ? R.id.rdBtnRead : R.id.rdBtnUnread);
        } else {
            readGroup.check(R.id.rdBtnReadAny);
        }
        if (args.getBoolean(ARG_LENT_ON)) {
            lentGroup.check(args.getBoolean(ARG_LENT_VALUE) ? R.id.rdBtnLent : R.id.rdBtnUnlent);
        } else {
            lentGroup.check(R.id.rdBtnLentAny);
        }
    }

    private void clearSelections() {
        authorDropdown.setText(authors.get(0), false);
        categoryDropdown.setText(categories.get(0), false);
        readGroup.check(R.id.rdBtnReadAny);
        lentGroup.check(R.id.rdBtnLentAny);
    }

    private void apply() {
        String author = authorDropdown.getText().toString();
        String category = categoryDropdown.getText().toString();
        boolean authorOn = !author.equals(authors.get(0)) && authors.contains(author);
        boolean categoryOn = !category.equals(categories.get(0)) && categories.contains(category);
        int read = readGroup.getCheckedChipId();
        int lent = lentGroup.getCheckedChipId();
        boolean readOn = read == R.id.rdBtnRead || read == R.id.rdBtnUnread;
        boolean lentOn = lent == R.id.rdBtnLent || lent == R.id.rdBtnUnlent;

        filterListener.onFiltersApplied(authorOn, categoryOn, readOn, lentOn,
                readOn && read == R.id.rdBtnRead, lentOn && lent == R.id.rdBtnLent,
                authorOn ? author : null, categoryOn ? category : null);
        if (authorOn || categoryOn || readOn || lentOn) {
            Toast.makeText(requireContext(), R.string.filter_applied, Toast.LENGTH_SHORT).show();
        }
        dismiss();
    }

    @Override
    public void onAttach(@NonNull Context context) {
        super.onAttach(context);
        try {
            filterListener = (FilterListener) context;
        } catch (ClassCastException e) {
            throw new ClassCastException(context.toString() + " must implement FilterListener");
        }
    }
}
