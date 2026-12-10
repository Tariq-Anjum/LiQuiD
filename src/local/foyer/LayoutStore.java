package local.foyer;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Properties;

final class LayoutStore {
    static final int MAX_BYTES = 256 * 1024;
    private final File file;
    private final File good;
    private String state = "Not loaded";

    LayoutStore(File directory) {
        file = new File(directory, "layout.properties");
        good = new File(directory, "layout.last-good.properties");
    }

    synchronized Layout load() {
        if (!file.isFile() && !good.isFile()) { state = "Started with a fresh layout."; return new Layout(); }
        if (file.isFile()) {
            try { Layout l = read(file); state = "Layout file is healthy."; return l; }
            catch (IOException e) { state = "Layout file was damaged."; }
        } else state = "Using a new layout.";
        if (good.isFile()) {
            try {
                Layout l = read(good);
                state += " Recovered the last good layout.";
                heal(l);
                return l;
            } catch (IOException e) { state += " Last good copy was damaged too."; }
        }
        state += " Using defaults.";
        return new Layout();
    }

    private void heal(Layout l) {
        try { atomic(file, encode(l)); }
        catch (IOException e) { state += " It could not be repaired yet."; }
    }

    synchronized String state() { return state; }

    synchronized void save(Layout l) throws IOException {
        byte[] data = encode(l);
        byte[] prior = data;
        if (file.isFile()) {
            try { prior = encode(read(file)); }
            catch (IOException e) { prior = lastGoodOr(data); }
        } else if (good.isFile()) prior = lastGoodOr(data);
        atomic(good, prior);
        atomic(file, data);
    }

    private byte[] lastGoodOr(byte[] defaults) {
        try { return encode(read(good)); }
        catch (IOException e) { return defaults; }
    }

    static Layout decode(InputStream in) throws IOException {
        byte[] bytes = bounded(in);
        Properties p = new Properties() {
            @Override public synchronized Object put(Object key, Object value) {
                if (containsKey(key)) throw new IllegalArgumentException("Duplicate field");
                return super.put(key, value);
            }
        };
        try { p.load(new ByteArrayInputStream(bytes)); return Layout.parse(p); }
        catch (IllegalArgumentException e) { throw new IOException("Invalid layout encoding", e); }
    }

    static byte[] encode(Layout l) throws IOException {
        Properties p = l.properties();
        Layout.parse(p);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        p.store(out, "Foyer layout 1; photo is not included");
        byte[] data = out.toByteArray();
        if (data.length > MAX_BYTES) throw new IOException("Layout is too large");
        return data;
    }

    private static Layout read(File f) throws IOException {
        try (InputStream in = new FileInputStream(f)) { return decode(in); }
    }

    private static byte[] bounded(InputStream in) throws IOException {
        if (in == null) throw new IOException("File could not be opened");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int count;
        while ((count = in.read(buffer)) != -1) {
            if (out.size() + count > MAX_BYTES) throw new IOException("Layout is too large");
            out.write(buffer, 0, count);
        }
        return out.toByteArray();
    }

    private static void atomic(File target, byte[] bytes) throws IOException {
        File temp = new File(target.getPath() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(temp)) {
            out.write(bytes);
            out.flush();
            out.getFD().sync();
        }
        Files.move(temp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING);
    }
}
