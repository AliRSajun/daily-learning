package app.dailylearning;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Chooses which copy of the page to show. There are up to three: the one built into the app, the last download that
 * started properly ("good"), and a download not tried yet ("new"). A new one that fails to start is dropped for good.
 */
class PageStore {
    private static final Pattern VERSION = Pattern.compile("<meta name=\"app-version\" content=\"(\\d{1,8})\">");
    private static final int MAX_BYTES = 5_000_000;
    private final File good, fresh, rejected;
    private final byte[] builtIn;
    private boolean showingFresh;

    PageStore(File dir, byte[] builtIn) {
        this.builtIn = builtIn;
        good = new File(dir, "page-good.html");
        fresh = new File(dir, "page-new.html");
        rejected = new File(dir, "page-rejected.txt");
    }

    /** The version of a complete page, or 0 if it is cut short or is not our page. */
    static int version(byte[] page) {
        String s = new String(page, StandardCharsets.UTF_8);
        Matcher m = VERSION.matcher(s);
        return s.startsWith("<!DOCTYPE html>") && s.trim().endsWith("</html>") && m.find() ? Integer.parseInt(m.group(1)) : 0;
    }

    /** The newest usable page. */
    synchronized byte[] choose() {
        byte[] g = read(good), f = read(fresh), best = builtIn;
        if (version(g) > version(best)) best = g;
        showingFresh = version(f) > version(best);
        return showingFresh ? f : best;
    }

    synchronized boolean hasNewer() {
        return !showingFresh && version(read(fresh)) > Math.max(version(builtIn), version(read(good)));
    }

    /** The page being shown started properly. */
    synchronized void started() {
        if (showingFresh && fresh.renameTo(good)) showingFresh = false;
    }

    /** The page being shown did not start. Returns true if there is an earlier one to go back to. */
    synchronized boolean failed() {
        if (!showingFresh) return false;
        try {
            Files.write(rejected.toPath(), String.valueOf(version(read(fresh))).getBytes(StandardCharsets.UTF_8));
        } catch (IOException ignored) { }
        fresh.delete();
        showingFresh = false;
        return true;
    }

    /** Saves a download if it is complete, newer than what we have, and has not failed before. */
    synchronized boolean offer(byte[] page) throws IOException {
        int v = version(page);
        if (showingFresh || v <= Math.max(version(builtIn), Math.max(version(read(good)), version(read(fresh))))) return false;
        if (String.valueOf(v).equals(new String(read(rejected), StandardCharsets.UTF_8))) return false;
        File part = new File(fresh.getPath() + ".part");
        Files.write(part.toPath(), page);
        Files.move(part.toPath(), fresh.toPath(), StandardCopyOption.REPLACE_EXISTING);
        return true;
    }

    /** Looks for a newer page. Any problem leaves everything as it was. */
    boolean update(String address) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(address).openConnection();
            c.setConnectTimeout(10000);
            c.setReadTimeout(15000);
            if (c.getResponseCode() != 200) return false;
            try (InputStream in = c.getInputStream()) {
                return offer(all(in));
            }
        } catch (IOException e) {
            return false;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    static byte[] all(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        for (int n; (n = in.read(buf)) > 0; ) {
            out.write(buf, 0, n);
            if (out.size() > MAX_BYTES) throw new IOException("Too large");
        }
        return out.toByteArray();
    }

    private static byte[] read(File f) {
        try (InputStream in = new FileInputStream(f)) {
            return all(in);
        } catch (IOException e) {
            return new byte[0];
        }
    }
}
