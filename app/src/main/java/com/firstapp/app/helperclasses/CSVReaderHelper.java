package com.firstapp.app.helperclasses;

import static com.firstapp.app.helperclasses.GeneralConstants.*;

import android.content.Context;
import android.provider.ContactsContract;
import android.widget.Toast;

import com.firstapp.app.database.Database;
import com.firstapp.app.objects.Author;
import com.firstapp.app.objects.Book;
import com.firstapp.app.objects.Category;
import com.opencsv.CSVReader;
import com.opencsv.exceptions.CsvValidationException;

import java.io.IOException;
import java.io.Reader;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

public class CSVReaderHelper {
    public void readAndCheckCSVContent(Reader reader, Context context) {
        try (CSVReader csvReader = new CSVReader(reader)) {
            // Read the header row
            String[] headers = csvReader.readNext();
            if (headers == null) {
                Toast.makeText(context, "The table from this file doesn't have columns!", Toast.LENGTH_SHORT).show();
                return;
            }
            normalizeHeaders(headers);

            // Check if the required columns are present
            boolean hasTitle = Arrays.asList(headers).contains("title");
            if (!hasTitle) {
                Toast.makeText(context, "The table from this file doesn't have 'title' column!", Toast.LENGTH_SHORT).show();
                return;
            }

            Database db = Database.getInstance(context);
            int added = 0;
            int updated = 0;
            // Iterate over each row
            String[] nextLine;
            while ((nextLine = csvReader.readNext()) != null) {
                Map<String, String> headerMapping = determineHeaderMapping(headers, nextLine);
                if (importBookFromRow(headerMapping, db)) {
                    updated++;
                } else {
                    added++;
                }
            }
            Toast.makeText(context, "Import finished: " + added + " added, " + updated + " updated.",
                    Toast.LENGTH_SHORT).show();
        } catch (CsvValidationException e) {
            e.printStackTrace();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private Map<String, String> determineHeaderMapping(String[] headers, String[] row) {
        Map<String, String> headerMapping = new HashMap<>();
        // Assuming headers and dataRow are provided by the user
        for (int i = 0; i < headers.length; i++) {
            String header = headers[i].toLowerCase().trim();
            String data = i < row.length ? row[i] : "";
            headerMapping.put(header, data);
        }
        return headerMapping;
    }

    /**
     * Imports one CSV row. A book counts as already existing when its title, author, category and
     * publisher all match; in that case it is updated with the file's values, otherwise it is added.
     * Columns the file does not have (e.g. copies, cover image) keep the existing book's values.
     *
     * @return true if an existing book was updated, false if a new book was added
     */
    private boolean importBookFromRow(Map<String, String> headerMapping, Database db) {
        // Resolve the identifying fields first, so the existing book (if any) can be found.
        String title = valueOrEmpty(headerMapping.get(TITLE));
        String author = valueOrEmpty(headerMapping.get(AUTHOR));
        String publisher = valueOrEmpty(headerMapping.get(PUBLISHER));
        String category = valueOrEmpty(headerMapping.get(CATEGORY));
        if (category.isEmpty()) {
            category = PERSONAL_BOOKS;
        }
        int categoryId = db.getCategoryId(category);
        if (categoryId == 0 || categoryId == -1) {
            db.addNewCategory(category);
        }

        Book existing = db.findBook(title, author, category, publisher);
        Book book = existing != null ? existing : new Book();
        book.setTitle(title);
        book.setAuthor(new Author(author));
        book.setPublisher(publisher);
        book.setCategory(new Category(category));

        for (Map.Entry<String, String> entry : headerMapping.entrySet()) {
            String header = entry.getKey();
            String data = entry.getValue();
            if (header == null) {
                continue;
            }
            switch (header) {
                case DESCRIPTION:
                    book.setDescription(data);
                    break;
                case COPIES:
                    book.setCopies(parseIntOr(data, book.getCopies()));
                    break;
                case "lentto":
                    book.setLentTo(data);
                    break;
                case "publisheddate":
                    book.setPublishedDate(data);
                    break;
                case "pagecount":
                    book.setPages(parseIntOr(data, book.getPages()));
                    break;
                case "isdigital":
                    book.setDigital("1".equals(data));
                    break;
                case "islent":
                    book.setLent("1".equals(data));
                    break;
                case "isread":
                    book.setRead("1".equals(data));
                    break;
                default:
                    break;
            }
        }

        if (existing != null) {
            db.updateBook(book.getId(), book.getTitle(), book.getAuthor().getName(), book.getCategory().getName(),
                    book.getDescription(), String.valueOf(book.getCopies()), book.getLentTo(), book.getPublisher(),
                    book.getPublishedDate(), book.getPages(), book.isDigital(), book.isLent(), book.isRead(),
                    book.getImagePath());
            return true;
        }

        db.addNewBook(book.getTitle(), book.getAuthor().getName(), book.getPublisher(), book.getCategory().getName(),
                book.getDescription(), book.getCopies(), book.getLentTo(),
                book.getPublishedDate(), book.getPages(), book.isDigital(), book.isLent(), book.isRead(), "");
        return false;
    }

    private static String valueOrEmpty(String value) {
        return value == null ? "" : value;
    }

    private static int parseIntOr(String value, int fallback) {
        if (value == null || value.trim().isEmpty()) {
            return fallback;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private void normalizeHeaders (String[]headers) {
        for (int i = 0; i < headers.length; i++) {
            headers[i] = headers[i].toLowerCase().replaceAll("\\W", "");
        }
    }
}

