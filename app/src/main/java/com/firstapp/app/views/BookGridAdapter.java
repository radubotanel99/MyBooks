package com.firstapp.app.views;

import android.graphics.Rect;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.firstapp.app.R;
import com.firstapp.app.helperclasses.BookIntents;
import com.firstapp.app.objects.Book;

import java.util.Objects;

/** The Library's 3-column grid of covers (replaces the old BookView list adapter). */
public class BookGridAdapter extends ListAdapter<Book, BookGridAdapter.Holder> {

    public BookGridAdapter() {
        super(DIFF);
        setHasStableIds(true);
    }

    @Override
    public long getItemId(int position) {
        return getItem(position).getId();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_book_grid, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        Book book = getItem(position);
        holder.cover.setBook(book);
        holder.title.setText(book.getTitle());
        String author = book.getAuthor() != null ? book.getAuthor().getName() : "";
        String shelf = book.getCategory() != null ? book.getCategory().getName() : "";
        holder.subtitle.setText(author == null || author.trim().isEmpty() ? shelf : author);
        holder.read.setVisibility(book.isRead() ? View.VISIBLE : View.GONE);
        holder.lent.setVisibility(book.isLent() ? View.VISIBLE : View.GONE);

        StringBuilder description = new StringBuilder(book.getTitle() == null ? "" : book.getTitle());
        if (author != null && !author.isEmpty()) description.append(", ").append(author);
        if (book.isRead()) description.append(", ").append(holder.itemView.getContext().getString(R.string.library_read_marker));
        if (book.isLent()) description.append(", ").append(holder.itemView.getContext().getString(R.string.library_lent_tag));
        holder.itemView.setContentDescription(description);
        holder.itemView.setOnClickListener(v -> BookIntents.openBook(v.getContext(), book));
    }

    static class Holder extends RecyclerView.ViewHolder {
        final BookCoverView cover;
        final TextView title, subtitle, lent;
        final View read;

        Holder(@NonNull View itemView) {
            super(itemView);
            cover = itemView.findViewById(R.id.grid_cover);
            title = itemView.findViewById(R.id.grid_title);
            subtitle = itemView.findViewById(R.id.grid_subtitle);
            read = itemView.findViewById(R.id.grid_read);
            lent = itemView.findViewById(R.id.grid_lent);
        }
    }

    private static final DiffUtil.ItemCallback<Book> DIFF = new DiffUtil.ItemCallback<Book>() {
        @Override
        public boolean areItemsTheSame(@NonNull Book a, @NonNull Book b) {
            return a.getId() == b.getId();
        }

        @Override
        public boolean areContentsTheSame(@NonNull Book a, @NonNull Book b) {
            return Objects.equals(a.getTitle(), b.getTitle())
                    && Objects.equals(a.getAuthor(), b.getAuthor())
                    && Objects.equals(a.getImagePath(), b.getImagePath())
                    && Objects.equals(a.getCategory() != null ? a.getCategory().getName() : null,
                    b.getCategory() != null ? b.getCategory().getName() : null)
                    && a.isRead() == b.isRead()
                    && a.isLent() == b.isLent();
        }
    };

    /** Even gutters between grid columns (horizontal) and rows (vertical). */
    public static class GridSpacing extends RecyclerView.ItemDecoration {
        private final int horizontal;
        private final int vertical;

        public GridSpacing(int horizontal, int vertical) {
            this.horizontal = horizontal;
            this.vertical = vertical;
        }

        @Override
        public void getItemOffsets(@NonNull Rect outRect, @NonNull View view, @NonNull RecyclerView parent,
                                   @NonNull RecyclerView.State state) {
            int position = parent.getChildAdapterPosition(view);
            if (position == RecyclerView.NO_POSITION) return;
            int spanCount = parent.getLayoutManager() instanceof GridLayoutManager
                    ? ((GridLayoutManager) parent.getLayoutManager()).getSpanCount() : 1;
            int column = position % spanCount;
            outRect.left = column * horizontal / spanCount;
            outRect.right = horizontal - (column + 1) * horizontal / spanCount;
            outRect.bottom = vertical;
        }
    }
}
