package com.firstapp.app.helperclasses.lookup;

import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.widget.Toast;

import com.firstapp.app.BuildConfig;
import com.firstapp.app.objects.Author;
import com.firstapp.app.objects.Book;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.parser.Parser;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Last-resort lookup: searches the web for the ISBN (Tavily, then DuckDuckGo as backup) and reads
 * the first shop page that really contains the ISBN, using the schema.org JSON-LD and Open Graph
 * tags most shops publish. Works on any site without site-specific code.
 */
public class WebSearchSource implements BookLookupSource {

    public interface CoverCallback {
        /** Called on the main thread with a cover image URL, or "" when none was found. */
        void onCover(String imageUrl);
    }

    private static final String USER_AGENT =
            "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36";
    private static final int TIMEOUT_MS = 10000;
    private static final int MAX_PAGES_PER_SEARCH = 4;
    /** Good pages to compare before choosing; more means better answers but a longer wait. */
    private static final int GOOD_PAGES_WANTED = 3;
    /** Titles at least this similar are taken to describe the same book. */
    private static final double SAME_BOOK_SIMILARITY = 0.5;
    /** Sites that block automated requests, never describe a single book, or host document copies. */
    private static final String[] SKIPPED_HOSTS = {
            "amazon.", "isbndb.com", "wikipedia.org", "youtube.com", "facebook.com", "duckduckgo.com",
            "scribd.com", "dokumen.", "pdfcoffee.com", "epdf.", "vdoc.pub", "ebin.pub", "idoc.pub", "studocu.com"
    };
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

    private final Context context;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    public WebSearchSource(Context context) {
        this.context = context;
    }

    @Override
    public void lookup(String isbn, BookLookupCallback callback) {
        Toast.makeText(context, "Searching the web…", Toast.LENGTH_SHORT).show();
        EXECUTOR.execute(() -> {
            PageInfo page = findBookPage(isbn, false);
            mainHandler.post(() -> {
                if (page == null) {
                    callback.onNotFound();
                    return;
                }
                Toast.makeText(context, "Found on " + page.host + " – please check the details",
                        Toast.LENGTH_LONG).show();
                callback.onBookFound(new Book(0, page.title, new Author(page.author), page.description,
                        1, "", null, page.publishedDate, page.publisher, page.pages, isbn,
                        false, false, false, page.imageUrl));
            });
        });
    }

    /** Looks only for a cover image, for books another source found without one. */
    public void findCover(String isbn, CoverCallback callback) {
        Toast.makeText(context, "Searching the web for a cover…", Toast.LENGTH_SHORT).show();
        EXECUTOR.execute(() -> {
            PageInfo page = findBookPage(isbn, true);
            mainHandler.post(() -> callback.onCover(page == null ? "" : page.imageUrl));
        });
    }

    // ---- search (background thread) ----

    /**
     * Collects up to {@link #GOOD_PAGES_WANTED} good pages (book data and a cover) from Tavily, then
     * DuckDuckGo, and lets them vote: the page whose title most others agree with wins, so a translated
     * or odd listing cannot beat the majority. Without any good page, the best weaker page is used.
     */
    private PageInfo findBookPage(String isbn, boolean needImage) {
        String isbn10 = toIsbn10(isbn);
        Set<String> tried = new HashSet<>();
        List<PageInfo> good = new ArrayList<>();
        PageInfo[] weakest = new PageInfo[1];
        collectPages(tavilySearch(isbn, isbn10), isbn, isbn10, tried, good, weakest);
        if (good.size() < GOOD_PAGES_WANTED) {
            collectPages(duckDuckGoSearch(isbn), isbn, isbn10, tried, good, weakest);
        }
        PageInfo page = good.isEmpty() ? weakest[0] : mostAgreedPage(good);
        if (page != null && needImage && page.imageUrl.isEmpty()) return null;
        return page;
    }

    private void collectPages(List<String> urls, String isbn, String isbn10, Set<String> tried,
                              List<PageInfo> good, PageInfo[] bestWeak) {
        int fetched = 0;
        for (String url : urls) {
            if (good.size() >= GOOD_PAGES_WANTED || fetched >= MAX_PAGES_PER_SEARCH) break;
            if (isSkipped(url) || !tried.add(url)) continue;
            fetched++;
            PageInfo page = readPage(url, isbn, isbn10);
            if (page == null) continue;
            if (page.structured && !page.imageUrl.isEmpty()) {
                good.add(page);
            } else if (bestWeak[0] == null || page.score() > bestWeak[0].score()) {
                bestWeak[0] = page;
            }
        }
    }

    /**
     * The page whose title agrees most with the other pages (ties: earlier search result), with its
     * empty fields filled in from the pages that agree with it.
     */
    private static PageInfo mostAgreedPage(List<PageInfo> pages) {
        PageInfo winner = pages.get(0);
        double bestAgreement = -1;
        for (PageInfo page : pages) {
            double agreement = 0;
            for (PageInfo other : pages) {
                if (other != page) agreement += titleSimilarity(page.title, other.title);
            }
            if (agreement > bestAgreement) {
                bestAgreement = agreement;
                winner = page;
            }
        }
        for (PageInfo other : pages) {
            if (other == winner || titleSimilarity(winner.title, other.title) < SAME_BOOK_SIMILARITY) continue;
            if (winner.author.isEmpty()) winner.author = other.author;
            if (winner.publisher.isEmpty()) winner.publisher = other.publisher;
            if (winner.description.isEmpty()) winner.description = other.description;
            if (winner.publishedDate.isEmpty()) winner.publishedDate = other.publishedDate;
            if (winner.pages == 0) winner.pages = other.pages;
        }
        return winner;
    }

    /** Share of distinct words (3+ letters, ignoring case and diacritics) two titles have in common. */
    private static double titleSimilarity(String a, String b) {
        Set<String> wordsA = titleWords(a);
        Set<String> wordsB = titleWords(b);
        if (wordsA.isEmpty() || wordsB.isEmpty()) return 0;
        Set<String> common = new HashSet<>(wordsA);
        common.retainAll(wordsB);
        Set<String> all = new HashSet<>(wordsA);
        all.addAll(wordsB);
        return (double) common.size() / all.size();
    }

    private static Set<String> titleWords(String title) {
        String plain = Normalizer.normalize(title.toLowerCase(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        Set<String> words = new HashSet<>();
        for (String word : plain.split("[^\\p{L}\\p{N}]+")) {
            if (word.length() >= 3) words.add(word);
        }
        return words;
    }

    /** Tavily results whose URL, title or snippet mentions the ISBN; empty without a key or on error. */
    private List<String> tavilySearch(String isbn, String isbn10) {
        List<String> urls = new ArrayList<>();
        if (BuildConfig.TAVILY_API_KEY.isEmpty()) return urls;
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL("https://api.tavily.com/search").openConnection();
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(TIMEOUT_MS);
            connection.setReadTimeout(TIMEOUT_MS);
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setRequestProperty("Authorization", "Bearer " + BuildConfig.TAVILY_API_KEY);
            JSONObject body = new JSONObject().put("query", "\"" + isbn + "\"").put("max_results", 10);
            try (OutputStream out = connection.getOutputStream()) {
                out.write(body.toString().getBytes(StandardCharsets.UTF_8));
            }
            if (connection.getResponseCode() != 200) return urls;

            JSONArray results = new JSONObject(readAll(connection.getInputStream())).optJSONArray("results");
            if (results == null) return urls;
            for (int i = 0; i < results.length(); i++) {
                JSONObject result = results.optJSONObject(i);
                if (result == null) continue;
                String url = result.optString("url");
                String text = url + " " + result.optString("title") + " " + result.optString("content");
                if (!url.isEmpty() && mentionsIsbn(text, isbn, isbn10)) urls.add(url);
            }
        } catch (Exception ignored) {
            // fall through to the DuckDuckGo backup
        } finally {
            if (connection != null) connection.disconnect();
        }
        return urls;
    }

    /** Result links from DuckDuckGo's plain-HTML page; unofficial, so any failure just yields nothing. */
    private List<String> duckDuckGoSearch(String isbn) {
        List<String> urls = new ArrayList<>();
        try {
            Document doc = Jsoup.connect("https://html.duckduckgo.com/html/")
                    .data("q", isbn)
                    .userAgent(USER_AGENT)
                    .timeout(TIMEOUT_MS)
                    .get();
            for (Element link : doc.select("a.result__a")) {
                String href = link.attr("href");
                if (href.startsWith("//")) href = "https:" + href;
                String target = href.contains("uddg=") ? Uri.parse(href).getQueryParameter("uddg") : href;
                if (target != null && target.startsWith("http")) urls.add(target);
            }
        } catch (Exception ignored) {
            // no results
        }
        return urls;
    }

    // ---- page reading ----

    private PageInfo readPage(String url, String isbn, String isbn10) {
        try {
            Document doc = Jsoup.connect(url).userAgent(USER_AGENT).timeout(TIMEOUT_MS).get();
            if (!mentionsIsbn(doc.html(), isbn, isbn10)) return null;

            PageInfo page = new PageInfo();
            page.host = Uri.parse(doc.location()).getHost();
            if (page.host == null) page.host = "";
            if (page.host.startsWith("www.")) page.host = page.host.substring(4);

            JSONObject item = findJsonLdItem(doc);
            page.structured = item != null || !meta(doc, "og:title").isEmpty();
            if (item != null) {
                page.title = clean(item.optString("name"));
                page.author = clean(names(item.opt("author")));
                page.publisher = clean(names(item.opt("publisher")));
                page.description = clean(item.optString("description"));
                page.publishedDate = item.optString("datePublished");
                page.pages = parseInt(item.optString("numberOfPages"));
                page.imageUrl = imageUrl(item.opt("image"));
            }
            if (page.title.isEmpty()) page.title = stripSiteName(clean(meta(doc, "og:title")), page.host);
            if (page.title.isEmpty()) page.title = stripSiteName(clean(doc.title()), page.host);
            if (page.description.isEmpty()) page.description = clean(meta(doc, "og:description"));
            if (page.imageUrl.isEmpty()) page.imageUrl = meta(doc, "og:image");

            page.title = stripEditionNote(page.title);
            page.imageUrl = absoluteHttps(page.imageUrl, doc.location());
            return page.title.isEmpty() ? null : page;
        } catch (Exception e) {
            return null; // blocked (403), timeout, not HTML, ...
        }
    }

    /** The first schema.org Book in the page's JSON-LD, or else the first Product. */
    private JSONObject findJsonLdItem(Document doc) {
        List<JSONObject> nodes = new ArrayList<>();
        for (Element script : doc.select("script[type=application/ld+json]")) {
            try {
                collectNodes(new JSONTokener(script.data()).nextValue(), nodes);
            } catch (Exception ignored) {
                // malformed JSON-LD is common; skip it
            }
        }
        JSONObject product = null;
        for (JSONObject node : nodes) {
            if (hasType(node, "Book")) return node;
            if (product == null && hasType(node, "Product")) product = node;
        }
        return product;
    }

    private void collectNodes(Object value, List<JSONObject> nodes) {
        if (value instanceof JSONArray) {
            JSONArray array = (JSONArray) value;
            for (int i = 0; i < array.length(); i++) collectNodes(array.opt(i), nodes);
        } else if (value instanceof JSONObject) {
            JSONObject object = (JSONObject) value;
            nodes.add(object);
            if (object.has("@graph")) collectNodes(object.opt("@graph"), nodes);
        }
    }

    private boolean hasType(JSONObject node, String type) {
        Object value = node.opt("@type");
        if (value instanceof JSONArray) {
            JSONArray types = (JSONArray) value;
            for (int i = 0; i < types.length(); i++) {
                if (type.equals(types.optString(i))) return true;
            }
            return false;
        }
        return type.equals(String.valueOf(value));
    }

    /** "name", {"name": ...} or a list of either, joined with ", ". */
    private String names(Object value) {
        if (value instanceof String) return (String) value;
        if (value instanceof JSONObject) return ((JSONObject) value).optString("name");
        if (value instanceof JSONArray) {
            JSONArray array = (JSONArray) value;
            List<String> parts = new ArrayList<>();
            for (int i = 0; i < array.length(); i++) {
                String name = names(array.opt(i));
                if (!name.isEmpty()) parts.add(name);
            }
            return TextUtils.join(", ", parts);
        }
        return "";
    }

    /** "url", {"url": ...} or the first of a list. */
    private String imageUrl(Object value) {
        if (value instanceof String) return (String) value;
        if (value instanceof JSONObject) return ((JSONObject) value).optString("url");
        if (value instanceof JSONArray && ((JSONArray) value).length() > 0) {
            return imageUrl(((JSONArray) value).opt(0));
        }
        return "";
    }

    private String meta(Document doc, String property) {
        Element element = doc.selectFirst("meta[property=" + property + "]");
        return element != null ? element.attr("content").trim() : "";
    }

    // ---- small helpers ----

    /** Drops a trailing " - eMAG.ro" / " | Carturesti" style segment that names the site. */
    private static String stripSiteName(String title, String host) {
        String site = siteName(host);
        for (String separator : new String[]{" | ", " - ", " – ", " » "}) {
            int index = title.lastIndexOf(separator);
            if (index <= 0) continue;
            String tail = title.substring(index + separator.length()).toLowerCase().replace(" ", "");
            if (!site.isEmpty() && tail.contains(site.toLowerCase())) {
                return title.substring(0, index).trim();
            }
        }
        return title;
    }

    /** "thestorygraph" for app.thestorygraph.com, "abebooks" for www.abebooks.co.uk. */
    private static String siteName(String host) {
        String[] labels = host.split("\\.");
        if (labels.length < 2) return host;
        String name = labels[labels.length - 2];
        // Second-level country domains such as co.uk or com.au
        if (labels.length >= 3 && name.length() <= 3) name = labels[labels.length - 3];
        return name;
    }

    /** Drops a trailing "(Romanian Edition)" style note that shops add to titles. */
    private static String stripEditionNote(String title) {
        return title.replaceAll("(?i)\\s*\\((\\p{L}+\\s+)?edition\\)\\s*$", "").trim();
    }

    private static boolean isSkipped(String url) {
        String host = Uri.parse(url).getHost();
        if (host == null || url.toLowerCase().endsWith(".pdf")) return true;
        for (String skipped : SKIPPED_HOSTS) {
            if (host.contains(skipped)) return true;
        }
        return false;
    }

    private static boolean mentionsIsbn(String text, String isbn, String isbn10) {
        String compact = text.replaceAll("[\\s-]", "");
        return compact.contains(isbn) || (isbn10 != null && compact.contains(isbn10));
    }

    /** ISBN-10 form of a 978 ISBN-13 (as on Amazon links), or null. */
    private static String toIsbn10(String isbn) {
        if (isbn.length() == 10) return isbn;
        if (isbn.length() != 13 || !isbn.startsWith("978") || !isbn.matches("\\d{13}")) return null;
        String core = isbn.substring(3, 12);
        int sum = 0;
        for (int i = 0; i < 9; i++) sum += (10 - i) * (core.charAt(i) - '0');
        int check = (11 - sum % 11) % 11;
        return core + (check == 10 ? "X" : String.valueOf(check));
    }

    private static String absoluteHttps(String url, String pageUrl) {
        if (url.isEmpty()) return "";
        try {
            String absolute = new URL(new URL(pageUrl), url).toString();
            // Android blocks plain-http downloads by default.
            return absolute.startsWith("http://") ? "https://" + absolute.substring(7) : absolute;
        } catch (Exception e) {
            return "";
        }
    }

    private static String clean(String text) {
        return text == null ? "" : Parser.unescapeEntities(text, false).trim();
    }

    private static int parseInt(String text) {
        String digits = text.replaceAll("[^0-9]", "");
        try {
            return digits.isEmpty() ? 0 : Integer.parseInt(digits);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static String readAll(InputStream input) throws java.io.IOException {
        try (InputStream in = input; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
            return out.toString("UTF-8");
        }
    }

    private static class PageInfo {
        String host = "";
        String title = "";
        String author = "";
        String publisher = "";
        String description = "";
        String publishedDate = "";
        String imageUrl = "";
        int pages;
        /** The page has schema.org data or Open Graph tags, not just a browser title. */
        boolean structured;

        int score() {
            int score = structured ? 3 : 0;
            if (!imageUrl.isEmpty()) score += 2;
            if (!author.isEmpty()) score++;
            if (!publisher.isEmpty()) score++;
            if (pages > 0) score++;
            return score;
        }
    }
}
