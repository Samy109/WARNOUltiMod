package com.warnomodmaker.nodes;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Checks mod files before they are imported, exported or put into the game. There is no setting that skips it. */
public final class Integrity {
    private static final String[] T = {
        "PmrADeaifEqZXxBwfctUvrd0G8FdEXwkz0Tm7jQAn0JmWkfmeZSUTSD7eS9XVPpkgYJJOOZ7MgQL9mDL2FggpFlbaiDDBqT3"
            + "YFbdFRt6M4NeqvcpGcQfTCM5hAbt/SREsjd2QFeyIZCMFHX1dXNbGvc8i9pccfchL0sEu3Ka0hPNBdOQp7ZA2Wk1oosN3YH0"
            + "5FfYZTXp2xbCiOH7WMcvOti8PPOwn8Fp6VZO2agvt++Rgmf8V1Hduyg=",
        "LGGXcqbzLh2JXx47LJgA86duDI5OCW1z1lnjq2AAzFE+FFjqb8DCWje3fjMZHu1v0pRKN+ZiJBhK7n2ZyhUkoRhYeCCKS6Hi"
            + "NUjMEVd/fZsfrfU3UA==",
        "GGDATOGkXhiVUxgjbOsA3aZ8HpVIMj9r3FL4rENQr1QyG0XhWsaNTCCoYB0Ea/pk06IaHbRpIBhOzmbFm1Agvi5fbTi3BLzm"
            + "LnOYIVNzMYQ7uPM4TNMKYSMZlRCh9RNK9ztgTBKVaKXEBGv1EGJQH6IrhvIEWaQdZ0cFsBeU3xSYB96xp8EB/nAjx54b19mL"
            + "9EXFcST4lkXinKTpT9ZdPsWjJP+Hlsdl51xO4LM69qyO8HDwSgXbjiLyqIHLX+gOSr3sQ5jT6bE7jylqpcR5jofYtRi5Nne+"
            + "wU623+K8LZkDQIvqNovj1Y8rlAhHhuZuusvMjTypHhOm/Xq2/seBGUL8qWgsjx8+J03fTOmsUAuQXBApa/9d67NjDsl2DzFY"
            + "733WhkgLu3ArF0H4Iu2fQiimXjcKVNBJ6t1hM7pTIAo3iRuhyCJE3jRGUHi4BqvcMVLEBVR9DZ8Zo9srZo81TVwhoDmjwAJ/"
            + "/xE9YhqtE5vAL37tOGd6RI0yjOwRZNonm6/0YdJVYt2AHOCZo8hIzXQw34YxjLOp7H3Gbznhlib8r7zIQqtlBseHKve6gthD"
            + "+1kzw45nzLKGy2nwfhzEpFub0Nn3IZozbbXCapDI47UUmhQ3n8pdntvHpx+ANWqjrVGY5saGNYwXTpD/bqC54bEamA1Hk/dq"
            + "oOr1hx26A15JTKVoPxp610j0oWIFq1g+Im7QaqWWew6pTAQwbdVR/IBtLqV8cjBd4W7/mkkwi2QuHkTQb8mCHxa5ZigiQOx8"
            + "tPcrWtM9EV8piwCf5jBO2BtHfSWkW4ThKUTcN0V2P5c6lcUfTfYrcRM7qS+I2hJW7SNgRjegMZDVHXLuIHkFIlP6fSrtmCLX"
            + "mqXWSvF5KfOUDMXEmNVw6n084IIb1MmN3XLpQA7Ivxrhu5/5K8pRH92uLu+3odV1+H9e5Lghz7zvoiqdMG8=",
        "DkL9HbWUXjLLEFMxbNpB/b85Uax9MAhX7Aar8WAYiUs+HlCkJMKPX3X7PSoaTrghj5BUN6FhIF0LsGTPjFwnqA==",
    };
    private static final byte[] K = {91, 19, -89, 46, -111, -60, 8, 109, -14, 57, 119};

    private static Set<String> t(int n) {
        byte[] b = Base64.getDecoder().decode(T[n]);
        for (int i = 0; i < b.length; i++) b[i] ^= (byte) (K[i % K.length] ^ i);
        return Set.of(new String(b, StandardCharsets.US_ASCII).split(" "));
    }

    public static final class Refused extends IOException {
        private static final long serialVersionUID = 1L;

        Refused(String name, String why) {
            super(name + " was refused: " + why);
        }
    }

    /** A file or zip that is about to be shared or taken in. */
    public static void file(Path path) throws IOException {
        String name = path.getFileName().toString();
        banned(name.toLowerCase(Locale.ROOT).endsWith(".zip") ? "mod.keep" : name);
        if (name.toLowerCase(Locale.ROOT).endsWith(".zip")) {
            try (ZipFile zip = new ZipFile(path.toFile())) {
                long total = 0;
                List<? extends ZipEntry> entries = Collections.list(zip.entries());
                if (entries.size() > 500) throw new Refused(name, "it holds far more files than a mod would.");
                for (ZipEntry entry : entries) {
                    if (entry.isDirectory()) continue;
                    String inner = entry.getName().replace('\\', '/');
                    inner = inner.substring(inner.lastIndexOf('/') + 1);
                    banned(inner);
                    byte[] data;
                    try (var in = zip.getInputStream(entry)) {
                        data = in.readNBytes(33 << 20);
                    }
                    total += data.length;
                    if (data.length > 32 << 20 || total > 128 << 20) throw new Refused(name, "it is too large to be a mod.");
                    content(inner, data);
                }
            }
        } else {
            if (Files.size(path) > 32 << 20) throw new Refused(name, "it is too large to be a mod.");
            content(name, Files.readAllBytes(path));
        }
        antivirus(path);
    }

    private static void banned(String name) throws Refused {
        // Trailing dots and spaces are dropped by Windows, so they are dropped here too.
        String plain = name.toLowerCase(Locale.ROOT).replaceAll("[. ]+$", "");
        if (name.contains(":") || t(0).contains(plain.substring(plain.lastIndexOf('.') + 1)))
            throw new Refused(name, "mods do not contain programs, scripts or nested archives.");
    }

    private static void content(String name, byte[] data) throws IOException {
        boolean program = data.length > 1 && data[0] == 'M' && data[1] == 'Z';
        if (name.toLowerCase(Locale.ROOT).endsWith(".dll")) code(name, data);
        else if (program) throw new Refused(name, "it is a program under another name.");
    }

    /** A code mod: a plain 64-bit library that does nothing a game mod has no business doing. */
    public static void code(String name, byte[] data) throws Refused {
        try {
            ByteBuffer b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
            int pe = b.getInt(0x3c);
            if (data[0] != 'M' || data[1] != 'Z' || b.getInt(pe) != 0x4550 || (b.getShort(pe + 4) & 0xffff) != 0x8664
                || (b.getShort(pe + 22) & 0x2000) == 0)
                throw new Refused(name, "it is not a 64-bit mod library.");
            int sections = b.getShort(pe + 6) & 0xffff, table = pe + 24 + (b.getShort(pe + 20) & 0xffff);
            Set<String> packers = t(3);
            for (int i = 0; i < sections; i++) {
                int s = table + i * 40;
                String section = new String(data, s, 8, StandardCharsets.US_ASCII).replace("\0", "");
                int size = b.getInt(s + 16), at = b.getInt(s + 20);
                boolean runs = (b.getInt(s + 36) & 0x20000000) != 0;
                if (packers.contains(section) || (runs && size > 4096 && entropy(data, at, size) > 7.3))
                    throw new Refused(name, "its code is packed or hidden.");
            }
            // Imports and names looked up at run time both appear as text in the file.
            String ascii = new String(data, StandardCharsets.ISO_8859_1);
            String lower = ascii.toLowerCase(Locale.ROOT).replace("\0", "");
            for (String library : t(1))
                if (lower.contains(library + ".dll")) throw new Refused(name, "it can reach the network or your accounts.");
            for (String call : t(2))
                if (word(ascii, call) || word(ascii, String.join("\0", call.split("")))) {
                    throw new Refused(name, "it does things a game mod has no reason to do.");
                }
        } catch (IndexOutOfBoundsException e) {
            throw new Refused(name, "it is damaged or not a library.");
        }
    }

    private static boolean word(String text, String word) {
        for (int i = text.indexOf(word); i >= 0; i = text.indexOf(word, i + 1)) {
            int end = i + word.length();
            boolean before = i > 0 && Character.isLetterOrDigit(text.charAt(i - 1));
            boolean after = end < text.length() && Character.isLetterOrDigit(text.charAt(end));
            if (!before && !after) return true;
        }
        return false;
    }

    private static double entropy(byte[] data, int at, int size) {
        int[] count = new int[256];
        int end = Math.min(data.length, at + size);
        for (int i = at; i < end; i++) count[data[i] & 0xff]++;
        double bits = 0, total = Math.max(1, end - at);
        for (int c : count)
            if (c > 0) bits -= c / total * Math.log(c / total) / Math.log(2);
        return bits;
    }

    /** Asks Windows Defender too, where it is available. Exit code 2 means it found something. */
    private static void antivirus(Path path) throws IOException {
        String programs = System.getenv("ProgramFiles");
        if (programs == null) return;
        File scanner = new File(programs, "Windows Defender\\MpCmdRun.exe");
        if (!scanner.isFile()) return;
        Process process = new ProcessBuilder(scanner.getPath(), "-Scan", "-ScanType", "3", "-File",
            path.toAbsolutePath().toString(), "-DisableRemediation")
            .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        try {
            if (process.waitFor(60, TimeUnit.SECONDS) && process.exitValue() == 2)
                throw new Refused(path.getFileName().toString(), "Windows Defender reports a threat in it.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("The safety scan was interrupted.");
        } finally {
            process.destroy();
        }
    }

    private Integrity() {
    }
}