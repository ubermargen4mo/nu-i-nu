package dev.myfiles;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Чтение и запись тегов без сторонних библиотек.
 * <ul>
 *   <li>MP3 (и любые файлы с ID3v2 в начале): ID3v2.2 / 2.3 / 2.4; пишется в той же версии, v2.2 переводится в v2.3;</li>
 *   <li>FLAC: Vorbis comment + PICTURE;</li>
 *   <li>M4A / MP4 / M4B: атомы ilst в moov/udta/meta, смещения stco/co64 пересчитываются;</li>
 *   <li>OGG (Vorbis) и Opus: Vorbis comment, обложка через METADATA_BLOCK_PICTURE, CRC страниц пересчитывается.</li>
 * </ul>
 * Меняются только те поля, которые отличаются от исходных, всё остальное в файле остаётся как было.
 * Если новый тег помещается в старое место (есть запас), файл дописывается на месте, иначе переписывается через временный файл.
 */
public final class AudioTagIO {
    private AudioTagIO() {}

    /** Ключи полей: единые для всех форматов. */
    public static final String[] KEYS = {
        "title", "artist", "album", "albumartist", "composer", "genre", "year",
        "track", "tracktotal", "disc", "disctotal", "comment", "lyrics",
    };

    public static final int COVER_KEEP = 0;
    public static final int COVER_REPLACE = 1;
    public static final int COVER_REMOVE = 2;

    public static final class Cover {
        public final byte[] data;
        public final String mime;
        public final int width;
        public final int height;

        public Cover(byte[] data, String mime, int width, int height) {
            this.data = data;
            this.mime = mime;
            this.width = width;
            this.height = height;
        }
    }

    public static final class Tags {
        public final Map<String, String> fields = new LinkedHashMap<>();
        public String format = "";
        public boolean hasCover;

        public Tags() {
            for (String k : KEYS) fields.put(k, "");
        }

        void put(String k, String v) {
            fields.put(k, v == null ? "" : v.trim());
        }

        public Map<String, String> copyFields() {
            return new LinkedHashMap<>(fields);
        }
    }

    /** Формат не умеем читать или писать: сообщение можно показать пользователю как есть. */
    public static final class UnsupportedException extends IOException {
        public UnsupportedException(String m) {
            super(m);
        }
    }

    private static final int F_ID3 = 1, F_FLAC = 2, F_MP4 = 3, F_OGG = 4;

    // ====================================================================================
    // Публичный API
    // ====================================================================================

    public static Tags read(File file) throws IOException {
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            switch (detect(raf, file.getName())) {
                case F_FLAC: return readFlac(raf);
                case F_MP4: return readMp4(raf);
                case F_OGG: return readOgg(raf);
                default: return readId3(raf);
            }
        }
    }

    /**
     * Записывает изменения. [original] — то, что вернул {@link #read}; поля, равные исходным, не трогаются.
     */
    public static void write(File file, Map<String, String> edited, Map<String, String> original,
                             int coverMode, Cover cover) throws IOException {
        if (coverMode == COVER_REPLACE && cover == null) throw new IOException("Нет данных обложки");
        boolean any = coverMode != COVER_KEEP;
        for (String k : KEYS) {
            if (!norm(edited.get(k)).equals(norm(original.get(k)))) any = true;
        }
        if (!any) return;
        if (!file.isFile()) throw new IOException("Файл не найден");
        if (!file.canWrite()) throw new IOException("Нет доступа на запись в файл");
        int kind;
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            kind = detect(raf, file.getName());
        }
        switch (kind) {
            case F_FLAC: writeFlac(file, edited, original, coverMode, cover); break;
            case F_MP4: writeMp4(file, edited, original, coverMode, cover); break;
            case F_OGG: writeOgg(file, edited, original, coverMode, cover); break;
            default: writeId3(file, edited, original, coverMode, cover);
        }
    }

    // ====================================================================================
    // Общие утилиты
    // ====================================================================================

    private static String norm(String s) {
        return s == null ? "" : s.trim();
    }

    private static boolean changed(Map<String, String> ed, Map<String, String> orig, String... keys) {
        for (String k : keys) {
            if (!norm(ed.get(k)).equals(norm(orig.get(k)))) return true;
        }
        return false;
    }

    private static int be32(byte[] b, int o) {
        return ((b[o] & 0xFF) << 24) | ((b[o + 1] & 0xFF) << 16) | ((b[o + 2] & 0xFF) << 8) | (b[o + 3] & 0xFF);
    }

    private static int be16(byte[] b, int o) {
        return ((b[o] & 0xFF) << 8) | (b[o + 1] & 0xFF);
    }

    private static long be64(byte[] b, int o) {
        return ((long) be32(b, o) << 32) | (be32(b, o + 4) & 0xFFFFFFFFL);
    }

    private static int le32(byte[] b, int o) {
        return (b[o] & 0xFF) | ((b[o + 1] & 0xFF) << 8) | ((b[o + 2] & 0xFF) << 16) | ((b[o + 3] & 0xFF) << 24);
    }

    private static void putBe32(byte[] b, int o, int v) {
        b[o] = (byte) (v >>> 24);
        b[o + 1] = (byte) (v >>> 16);
        b[o + 2] = (byte) (v >>> 8);
        b[o + 3] = (byte) v;
    }

    private static void putBe16(byte[] b, int o, int v) {
        b[o] = (byte) (v >>> 8);
        b[o + 1] = (byte) v;
    }

    private static void putLe32(byte[] b, int o, int v) {
        b[o] = (byte) v;
        b[o + 1] = (byte) (v >>> 8);
        b[o + 2] = (byte) (v >>> 16);
        b[o + 3] = (byte) (v >>> 24);
    }

    private static int syncsafe(byte[] b, int o) {
        return ((b[o] & 0x7F) << 21) | ((b[o + 1] & 0x7F) << 14) | ((b[o + 2] & 0x7F) << 7) | (b[o + 3] & 0x7F);
    }

    private static void putSyncsafe(byte[] b, int o, int v) {
        b[o] = (byte) ((v >>> 21) & 0x7F);
        b[o + 1] = (byte) ((v >>> 14) & 0x7F);
        b[o + 2] = (byte) ((v >>> 7) & 0x7F);
        b[o + 3] = (byte) (v & 0x7F);
    }

    private static byte[] cat(byte[]... parts) {
        int n = 0;
        for (byte[] p : parts) n += p.length;
        byte[] r = new byte[n];
        int o = 0;
        for (byte[] p : parts) {
            System.arraycopy(p, 0, r, o, p.length);
            o += p.length;
        }
        return r;
    }

    private static byte[] readAt(RandomAccessFile raf, long off, int len) throws IOException {
        byte[] b = new byte[len];
        raf.seek(off);
        raf.readFully(b);
        return b;
    }

    private static boolean isInt(String s) {
        if (s == null || s.isEmpty() || s.length() > 9) return false;
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) < '0' || s.charAt(i) > '9') return false;
        }
        return true;
    }

    private static int toInt(String s) {
        return isInt(norm(s)) ? Integer.parseInt(norm(s)) : 0;
    }

    private static String[] splitPair(String v) {
        v = norm(v);
        int i = v.indexOf('/');
        if (i < 0) return new String[]{v, ""};
        return new String[]{v.substring(0, i).trim(), v.substring(i + 1).trim()};
    }

    private static String stripZeros(String n) {
        n = norm(n);
        if (!isInt(n)) return n;
        return String.valueOf(Integer.parseInt(n));
    }

    private static void copyN(InputStream in, OutputStream out, long n) throws IOException {
        byte[] buf = new byte[1 << 16];
        long left = n;
        while (left > 0) {
            int r = in.read(buf, 0, (int) Math.min(buf.length, left));
            if (r < 0) throw new IOException("Неожиданный конец файла");
            out.write(buf, 0, r);
            left -= r;
        }
    }

    private static void skipN(InputStream in, long n) throws IOException {
        long left = n;
        byte[] buf = new byte[1 << 14];
        while (left > 0) {
            long s = in.skip(left);
            if (s <= 0) {
                int r = in.read(buf, 0, (int) Math.min(buf.length, left));
                if (r < 0) throw new IOException("Неожиданный конец файла");
                s = r;
            }
            left -= s;
        }
    }

    private static void copyAll(InputStream in, OutputStream out) throws IOException {
        byte[] buf = new byte[1 << 16];
        int r;
        while ((r = in.read(buf)) >= 0) out.write(buf, 0, r);
    }

    private static File tmpFor(File f) {
        return new File(f.getParentFile(), "." + f.getName() + ".tagtmp");
    }

    /** Заменяет временным файлом оригинал; если переименование не вышло — копирует содержимое поверх. */
    private static void swap(File orig, File tmp) throws IOException {
        if (tmp.renameTo(orig)) return;
        try (InputStream in = new FileInputStream(tmp); OutputStream out = new FileOutputStream(orig)) {
            copyAll(in, out);
        }
        tmp.delete();
    }

    /** Заменяет байты [start, end) файла на [repl]. Та же длина — прямо на месте, иначе — через временный файл. */
    private static void replaceRegion(File f, long start, long end, byte[] repl) throws IOException {
        long oldLen = end - start;
        if (repl.length == oldLen) {
            try (RandomAccessFile w = new RandomAccessFile(f, "rw")) {
                w.seek(start);
                w.write(repl);
            }
            return;
        }
        File tmp = tmpFor(f);
        try {
            try (InputStream in = new BufferedInputStream(new FileInputStream(f), 1 << 16);
                 OutputStream out = new BufferedOutputStream(new FileOutputStream(tmp), 1 << 16)) {
                copyN(in, out, start);
                out.write(repl);
                skipN(in, oldLen);
                copyAll(in, out);
            }
            swap(f, tmp);
        } finally {
            if (tmp.exists()) tmp.delete();
        }
    }

    private static boolean latin1(String s) {
        return StandardCharsets.ISO_8859_1.newEncoder().canEncode(s);
    }

    // ====================================================================================
    // Определение формата
    // ====================================================================================

    private static long id3TotalLen(byte[] h) {
        long size = syncsafe(h, 6);
        boolean footer = (h[3] & 0xFF) == 4 && (h[5] & 0x10) != 0;
        return 10 + size + (footer ? 10 : 0);
    }

    private static int detect(RandomAccessFile raf, String name) throws IOException {
        long len = raf.length();
        if (len < 8) throw new UnsupportedException("Файл слишком короткий");
        byte[] h = new byte[12];
        raf.seek(0);
        raf.readFully(h, 0, (int) Math.min(12, len));
        if (h[0] == 'I' && h[1] == 'D' && h[2] == '3') {
            long total = id3TotalLen(h);
            if (total + 4 <= len) {
                byte[] m = readAt(raf, total, 4);
                if (m[0] == 'f' && m[1] == 'L' && m[2] == 'a' && m[3] == 'C') return F_FLAC;
            }
            return F_ID3;
        }
        if (h[0] == 'f' && h[1] == 'L' && h[2] == 'a' && h[3] == 'C') return F_FLAC;
        if (h[0] == 'O' && h[1] == 'g' && h[2] == 'g' && h[3] == 'S') return F_OGG;
        if (h[4] == 'f' && h[5] == 't' && h[6] == 'y' && h[7] == 'p') return F_MP4;
        String n = name.toLowerCase(Locale.ROOT);
        if ((h[0] & 0xFF) == 0xFF && (h[1] & 0xE0) == 0xE0 && n.endsWith(".mp3")) return F_ID3; // mp3 без тега
        int dot = n.lastIndexOf('.');
        String ext = dot >= 0 ? n.substring(dot + 1).toUpperCase(Locale.ROOT) : "";
        throw new UnsupportedException("Формат " + (ext.isEmpty() ? "файла" : ext)
            + " не поддерживается: теги можно менять у MP3, FLAC, M4A, OGG и Opus");
    }

    // ====================================================================================
    // Жанры ID3v1
    // ====================================================================================

    private static final String[] GENRES = {
        "Blues", "Classic Rock", "Country", "Dance", "Disco", "Funk", "Grunge", "Hip-Hop", "Jazz", "Metal",
        "New Age", "Oldies", "Other", "Pop", "R&B", "Rap", "Reggae", "Rock", "Techno", "Industrial",
        "Alternative", "Ska", "Death Metal", "Pranks", "Soundtrack", "Euro-Techno", "Ambient", "Trip-Hop", "Vocal", "Jazz+Funk",
        "Fusion", "Trance", "Classical", "Instrumental", "Acid", "House", "Game", "Sound Clip", "Gospel", "Noise",
        "Alternative Rock", "Bass", "Soul", "Punk", "Space", "Meditative", "Instrumental Pop", "Instrumental Rock", "Ethnic", "Gothic",
        "Darkwave", "Techno-Industrial", "Electronic", "Pop-Folk", "Eurodance", "Dream", "Southern Rock", "Comedy", "Cult", "Gangsta",
        "Top 40", "Christian Rap", "Pop/Funk", "Jungle", "Native American", "Cabaret", "New Wave", "Psychedelic", "Rave", "Showtunes",
        "Trailer", "Lo-Fi", "Tribal", "Acid Punk", "Acid Jazz", "Polka", "Retro", "Musical", "Rock & Roll", "Hard Rock",
    };

    private static String genreName(int i) {
        return i >= 0 && i < GENRES.length ? GENRES[i] : "";
    }

    /** TCON: «(17)», «(17)Rock», «17», «Rock». */
    private static String parseGenre(String v) {
        v = norm(v);
        if (v.startsWith("(")) {
            int e = v.indexOf(')');
            if (e > 1) {
                String num = v.substring(1, e);
                String rest = v.substring(e + 1).trim();
                if (!rest.isEmpty()) return rest;
                if (isInt(num)) {
                    String g = genreName(Integer.parseInt(num));
                    return g.isEmpty() ? v : g;
                }
            }
        }
        if (isInt(v)) {
            String g = genreName(Integer.parseInt(v));
            if (!g.isEmpty()) return g;
        }
        return v;
    }

    // ====================================================================================
    // Тексты ID3
    // ====================================================================================

    private static final Charset CP1251 = Charset.forName("windows-1251");

    /** Однобайтовый текст: в русских библиотеках часто лежит windows-1251, помеченная как Latin-1. */
    private static String decodeLatin(byte[] d, int off, int len) {
        boolean cyr = false, bad = false;
        int run = 0;
        for (int i = 0; i < len; i++) {
            int b = d[off + i] & 0xFF;
            if (b >= 0x80) {
                run++;
                if (run >= 2) cyr = true;
                boolean ok = b >= 0xC0 || b == 0xA8 || b == 0xB8 || b == 0xAB || b == 0xBB
                    || b == 0x96 || b == 0x97 || b == 0x85 || b == 0xB9;
                if (!ok) bad = true;
            } else {
                run = 0;
            }
        }
        return new String(d, off, len, cyr && !bad ? CP1251 : StandardCharsets.ISO_8859_1);
    }

    private static String decode(byte[] d, int off, int len, int enc) {
        if (len <= 0) return "";
        String s;
        switch (enc) {
            case 1: s = new String(d, off, len, StandardCharsets.UTF_16); break;
            case 2: s = new String(d, off, len, StandardCharsets.UTF_16BE); break;
            case 3: s = new String(d, off, len, StandardCharsets.UTF_8); break;
            default: s = decodeLatin(d, off, len);
        }
        return s.replace("﻿", "");
    }

    /** Текстовый кадр: несколько строк через \0 склеиваем в одну через «; ». */
    private static String textOf(byte[] d) {
        if (d.length < 2) return "";
        String s = decode(d, 1, d.length - 1, d[0] & 0xFF);
        StringBuilder sb = new StringBuilder();
        for (String p : s.split("\u0000")) {
            if (p.isEmpty()) continue;
            if (sb.length() > 0) sb.append("; ");
            sb.append(p);
        }
        return sb.toString().trim();
    }

    /** Индекс сразу за завершающим нулём строки. */
    private static int afterTerm(byte[] d, int from, int enc) {
        int i = from;
        if (enc == 1 || enc == 2) {
            while (i + 1 < d.length && !(d[i] == 0 && d[i + 1] == 0)) i += 2;
            return Math.min(i + 2, d.length);
        }
        while (i < d.length && d[i] != 0) i++;
        return Math.min(i + 1, d.length);
    }

    private static byte[] encodeText(String s, int ver) {
        if (ver == 4) return cat(new byte[]{3}, s.getBytes(StandardCharsets.UTF_8));
        if (latin1(s)) return cat(new byte[]{0}, s.getBytes(StandardCharsets.ISO_8859_1));
        return cat(new byte[]{1, (byte) 0xFF, (byte) 0xFE}, s.getBytes(StandardCharsets.UTF_16LE));
    }

    // ====================================================================================
    // ID3v2
    // ====================================================================================

    private static final class Frame {
        final String id;
        final int flags;
        final byte[] data;

        Frame(String id, int flags, byte[] data) {
            this.id = id;
            this.flags = flags;
            this.data = data;
        }
    }

    private static final class Id3 {
        int ver = 3;
        long audioStart = 0;
        final List<Frame> frames = new ArrayList<>();
    }

    private static byte[] deunsync(byte[] b) {
        ByteArrayOutputStream o = new ByteArrayOutputStream(b.length);
        for (int i = 0; i < b.length; i++) {
            o.write(b[i]);
            if ((b[i] & 0xFF) == 0xFF && i + 1 < b.length && b[i + 1] == 0) i++;
        }
        return o.toByteArray();
    }

    private static final String[][] MAP22 = {
        {"TT2", "TIT2"}, {"TP1", "TPE1"}, {"TAL", "TALB"}, {"TP2", "TPE2"}, {"TCM", "TCOM"}, {"TCO", "TCON"},
        {"TYE", "TYER"}, {"TRK", "TRCK"}, {"TPA", "TPOS"}, {"COM", "COMM"}, {"ULT", "USLT"}, {"TT1", "TIT1"},
        {"TT3", "TIT3"}, {"TP3", "TPE3"}, {"TP4", "TPE4"}, {"TEN", "TENC"}, {"TBP", "TBPM"}, {"TCR", "TCOP"},
        {"TPB", "TPUB"}, {"TXT", "TEXT"}, {"TXX", "TXXX"}, {"TLA", "TLAN"}, {"TKE", "TKEY"}, {"TLE", "TLEN"},
        {"TDA", "TDAT"}, {"TIM", "TIME"},
    };

    private static Frame convert22(String id, byte[] d) {
        if (id.equals("PIC") && d.length > 5) {
            // enc(1) формат(3) тип(1) описание… картинка → APIC: enc, mime\0, тип, описание, картинка
            int enc = d[0] & 0xFF;
            String fmt = new String(d, 1, 3, StandardCharsets.ISO_8859_1).toUpperCase(Locale.ROOT);
            String mime = fmt.equals("PNG") ? "image/png" : "image/jpeg";
            int type = d[4] & 0xFF;
            int p = afterTerm(d, 5, enc);
            byte[] img = Arrays.copyOfRange(d, p, d.length);
            byte[] head = cat(new byte[]{0}, mime.getBytes(StandardCharsets.ISO_8859_1), new byte[]{0, (byte) type, 0});
            return new Frame("APIC", 0, cat(head, img));
        }
        for (String[] m : MAP22) {
            if (m[0].equals(id)) return new Frame(m[1], 0, d);
        }
        return null;
    }

    private static Id3 parseId3(RandomAccessFile raf) throws IOException {
        Id3 t = new Id3();
        if (raf.length() < 10) return t;
        byte[] h = readAt(raf, 0, 10);
        if (!(h[0] == 'I' && h[1] == 'D' && h[2] == '3')) return t;
        int ver = h[3] & 0xFF;
        int flags = h[5] & 0xFF;
        if (ver < 2 || ver > 4) throw new UnsupportedException("Версия ID3v2." + ver + " не поддерживается");
        int size = syncsafe(h, 6);
        if (size < 0 || 10L + size > raf.length()) throw new IOException("Повреждён тег ID3");
        byte[] body = readAt(raf, 10, size);
        t.audioStart = id3TotalLen(h);
        t.ver = ver == 2 ? 3 : ver;
        boolean tagUnsync = (flags & 0x80) != 0;
        if (tagUnsync && ver != 4) body = deunsync(body);
        int pos = 0;
        if ((flags & 0x40) != 0 && ver >= 3 && body.length >= 4) { // расширенный заголовок
            int es = ver == 4 ? syncsafe(body, 0) : be32(body, 0) + 4;
            if (es > 0 && es <= body.length) pos = es;
        }
        int idLen = ver == 2 ? 3 : 4;
        int hdr = ver == 2 ? 6 : 10;
        while (pos + hdr <= body.length) {
            if (body[pos] == 0) break; // дальше только заполнение
            String id = new String(body, pos, idLen, StandardCharsets.ISO_8859_1);
            int fs;
            int fl = 0;
            if (ver == 2) {
                fs = ((body[pos + 3] & 0xFF) << 16) | ((body[pos + 4] & 0xFF) << 8) | (body[pos + 5] & 0xFF);
            } else {
                fs = ver == 4 ? syncsafe(body, pos + 4) : be32(body, pos + 4);
                fl = be16(body, pos + 8);
            }
            if (fs < 0 || pos + hdr + fs > body.length) break;
            byte[] d = Arrays.copyOfRange(body, pos + hdr, pos + hdr + fs);
            pos += hdr + fs;
            if (ver == 2) {
                Frame f = convert22(id, d);
                if (f != null) t.frames.add(f);
            } else {
                if (ver == 4 && (tagUnsync || (fl & 0x0002) != 0)) {
                    d = deunsync(d);
                    fl &= ~0x0002;
                }
                t.frames.add(new Frame(id, fl, d));
            }
        }
        return t;
    }

    private static Frame firstFrame(List<Frame> fs, String id) {
        for (Frame f : fs) if (f.id.equals(id)) return f;
        return null;
    }

    private static String frameText(List<Frame> fs, String id) {
        Frame f = firstFrame(fs, id);
        return f == null ? "" : textOf(f.data);
    }

    /** COMM / USLT: enc, язык(3), описание, текст. */
    private static String langText(byte[] d) {
        if (d.length < 5) return "";
        int enc = d[0] & 0xFF;
        int p = afterTerm(d, 4, enc);
        return decode(d, p, d.length - p, enc).replace("\r\n", "\n").replace('\r', '\n').trim();
    }

    private static String langDesc(byte[] d) {
        if (d.length < 5) return "";
        int enc = d[0] & 0xFF;
        int p = afterTerm(d, 4, enc);
        // описание — всё между языком и концом терминатора
        return decode(d, 4, Math.max(0, p - 4), enc).trim();
    }

    private static String langOf(byte[] d) {
        if (d.length < 4) return "eng";
        String l = new String(d, 1, 3, StandardCharsets.ISO_8859_1);
        for (int i = 0; i < 3; i++) if (l.charAt(i) < 'a' || l.charAt(i) > 'z') return "eng";
        return l;
    }

    /** Основной комментарий: без описания, иначе первый не служебный iTunes-овский. */
    private static Frame pickComm(List<Frame> fs) {
        Frame fallback = null;
        for (Frame f : fs) {
            if (!f.id.equals("COMM")) continue;
            String desc = langDesc(f.data);
            if (desc.isEmpty()) return f;
            if (fallback == null && !desc.startsWith("iTun") && !desc.equalsIgnoreCase("ID3v1 Comment")) fallback = f;
        }
        return fallback;
    }

    private static Tags readId3(RandomAccessFile raf) throws IOException {
        Id3 t = parseId3(raf);
        Tags r = new Tags();
        r.format = "MP3";
        List<Frame> fs = t.frames;
        r.put("title", frameText(fs, "TIT2"));
        r.put("artist", frameText(fs, "TPE1"));
        r.put("album", frameText(fs, "TALB"));
        r.put("albumartist", frameText(fs, "TPE2"));
        r.put("composer", frameText(fs, "TCOM"));
        r.put("genre", parseGenre(frameText(fs, "TCON")));
        String year = frameText(fs, "TDRC");
        if (year.isEmpty()) year = frameText(fs, "TYER");
        r.put("year", year);
        String[] trk = splitPair(frameText(fs, "TRCK"));
        r.put("track", stripZeros(trk[0]));
        r.put("tracktotal", stripZeros(trk[1]));
        String[] dsc = splitPair(frameText(fs, "TPOS"));
        r.put("disc", stripZeros(dsc[0]));
        r.put("disctotal", stripZeros(dsc[1]));
        Frame c = pickComm(fs);
        r.put("comment", c == null ? "" : langText(c.data));
        Frame u = firstFrame(fs, "USLT");
        r.put("lyrics", u == null ? "" : langText(u.data));
        r.hasCover = firstFrame(fs, "APIC") != null;
        return r;
    }

    private static void removeAll(List<Frame> fs, String... ids) {
        for (int i = fs.size() - 1; i >= 0; i--) {
            for (String id : ids) {
                if (fs.get(i).id.equals(id)) {
                    fs.remove(i);
                    break;
                }
            }
        }
    }

    private static void setText(List<Frame> fs, String id, String text, int ver) {
        removeAll(fs, id);
        text = norm(text);
        if (!text.isEmpty()) fs.add(new Frame(id, 0, encodeText(text, ver)));
    }

    /** COMM / USLT: enc, язык, пустое описание, текст. */
    private static Frame langFrame(String id, String lang, String text, int ver) {
        byte[] t = encodeText(text, ver);
        int enc = t[0] & 0xFF;
        byte[] desc = enc == 1 ? new byte[]{(byte) 0xFF, (byte) 0xFE, 0, 0} : new byte[]{0};
        byte[] body = Arrays.copyOfRange(t, 1, t.length);
        return new Frame(id, 0, cat(new byte[]{(byte) enc}, lang.getBytes(StandardCharsets.ISO_8859_1), desc, body));
    }

    private static void writeId3(File file, Map<String, String> ed, Map<String, String> orig,
                                 int coverMode, Cover cover) throws IOException {
        Id3 t;
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            t = parseId3(raf);
        }
        int ver = t.ver;
        List<Frame> fs = t.frames;

        if (changed(ed, orig, "title")) setText(fs, "TIT2", ed.get("title"), ver);
        if (changed(ed, orig, "artist")) setText(fs, "TPE1", ed.get("artist"), ver);
        if (changed(ed, orig, "album")) setText(fs, "TALB", ed.get("album"), ver);
        if (changed(ed, orig, "albumartist")) setText(fs, "TPE2", ed.get("albumartist"), ver);
        if (changed(ed, orig, "composer")) setText(fs, "TCOM", ed.get("composer"), ver);
        if (changed(ed, orig, "genre")) setText(fs, "TCON", ed.get("genre"), ver);
        if (changed(ed, orig, "year")) {
            String y = norm(ed.get("year"));
            if (ver == 4) {
                removeAll(fs, "TYER");
                setText(fs, "TDRC", y, ver);
            } else {
                removeAll(fs, "TDRC");
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\d{4}").matcher(y);
                setText(fs, "TYER", m.find() ? m.group() : y, ver);
            }
        }
        if (changed(ed, orig, "track", "tracktotal")) {
            String a = norm(ed.get("track")), b = norm(ed.get("tracktotal"));
            setText(fs, "TRCK", a.isEmpty() && b.isEmpty() ? "" : (a.isEmpty() ? "0" : a) + (b.isEmpty() ? "" : "/" + b), ver);
        }
        if (changed(ed, orig, "disc", "disctotal")) {
            String a = norm(ed.get("disc")), b = norm(ed.get("disctotal"));
            setText(fs, "TPOS", a.isEmpty() && b.isEmpty() ? "" : (a.isEmpty() ? "0" : a) + (b.isEmpty() ? "" : "/" + b), ver);
        }
        if (changed(ed, orig, "comment")) {
            Frame old = pickComm(fs);
            String lang = old == null ? "eng" : langOf(old.data);
            if (old != null) fs.remove(old);
            String c = norm(ed.get("comment"));
            if (!c.isEmpty()) fs.add(langFrame("COMM", lang, c, ver));
        }
        if (changed(ed, orig, "lyrics")) {
            Frame old = firstFrame(fs, "USLT");
            String lang = old == null ? "eng" : langOf(old.data);
            if (old != null) fs.remove(old);
            String l = norm(ed.get("lyrics"));
            if (!l.isEmpty()) fs.add(langFrame("USLT", lang, l, ver));
        }
        if (coverMode != COVER_KEEP) {
            removeAll(fs, "APIC");
            if (coverMode == COVER_REPLACE) {
                byte[] head = cat(new byte[]{0}, cover.mime.getBytes(StandardCharsets.ISO_8859_1), new byte[]{0, 3, 0});
                fs.add(new Frame("APIC", 0, cat(head, cover.data)));
            }
        }

        ByteArrayOutputStream fo = new ByteArrayOutputStream();
        for (Frame f : fs) {
            byte[] h = new byte[10];
            System.arraycopy(f.id.getBytes(StandardCharsets.ISO_8859_1), 0, h, 0, 4);
            if (ver == 4) putSyncsafe(h, 4, f.data.length); else putBe32(h, 4, f.data.length);
            putBe16(h, 8, f.flags);
            fo.write(h);
            fo.write(f.data);
        }
        byte[] frames = fo.toByteArray();
        int need = 10 + frames.length;
        long old = t.audioStart;
        int pad;
        if (old > 0 && need <= old && old - need <= 65536) pad = (int) (old - need);
        else pad = 1024;
        byte[] head = new byte[need + pad];
        head[0] = 'I';
        head[1] = 'D';
        head[2] = '3';
        head[3] = (byte) ver;
        head[4] = 0;
        head[5] = 0;
        putSyncsafe(head, 6, head.length - 10);
        System.arraycopy(frames, 0, head, 10, frames.length);
        replaceRegion(file, 0, old, head);
    }

    // ====================================================================================
    // Vorbis comment (FLAC и OGG)
    // ====================================================================================

    private static final class VC {
        byte[] vendor = "dev.myfiles".getBytes(StandardCharsets.UTF_8);
        final List<String> items = new ArrayList<>();
    }

    private static VC parseVc(byte[] b, int off) throws IOException {
        VC vc = new VC();
        try {
            int p = off;
            int vl = le32(b, p);
            p += 4;
            if (vl < 0 || p + vl > b.length) throw new IOException("Повреждён Vorbis comment");
            vc.vendor = Arrays.copyOfRange(b, p, p + vl);
            p += vl;
            int n = le32(b, p);
            p += 4;
            for (int i = 0; i < n; i++) {
                if (p + 4 > b.length) break;
                int l = le32(b, p);
                p += 4;
                if (l < 0 || p + l > b.length) break;
                vc.items.add(new String(b, p, l, StandardCharsets.UTF_8));
                p += l;
            }
        } catch (ArrayIndexOutOfBoundsException e) {
            throw new IOException("Повреждён Vorbis comment");
        }
        return vc;
    }

    private static byte[] buildVc(VC vc) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] t = new byte[4];
        putLe32(t, 0, vc.vendor.length);
        o.write(t, 0, 4);
        o.write(vc.vendor, 0, vc.vendor.length);
        putLe32(t, 0, vc.items.size());
        o.write(t, 0, 4);
        for (String s : vc.items) {
            byte[] sb = s.getBytes(StandardCharsets.UTF_8);
            putLe32(t, 0, sb.length);
            o.write(t, 0, 4);
            o.write(sb, 0, sb.length);
        }
        return o.toByteArray();
    }

    private static boolean keyIs(String item, String... keys) {
        int i = item.indexOf('=');
        if (i <= 0) return false;
        String k = item.substring(0, i);
        for (String x : keys) if (k.equalsIgnoreCase(x)) return true;
        return false;
    }

    private static String vcGet(VC vc, String... keys) {
        StringBuilder sb = new StringBuilder();
        for (String it : vc.items) {
            if (!keyIs(it, keys)) continue;
            String v = it.substring(it.indexOf('=') + 1).trim();
            if (v.isEmpty()) continue;
            if (sb.length() > 0) sb.append("; ");
            sb.append(v);
        }
        return sb.toString();
    }

    private static String vcFirst(VC vc, String... keys) {
        for (String it : vc.items) {
            if (keyIs(it, keys)) return it.substring(it.indexOf('=') + 1);
        }
        return "";
    }

    private static void vcRemove(VC vc, String... keys) {
        for (int i = vc.items.size() - 1; i >= 0; i--) if (keyIs(vc.items.get(i), keys)) vc.items.remove(i);
    }

    private static void vcSet(VC vc, String key, String value, String... alsoRemove) {
        vcRemove(vc, key);
        vcRemove(vc, alsoRemove);
        value = norm(value);
        if (!value.isEmpty()) vc.items.add(key + "=" + value);
    }

    private static void vcToTags(VC vc, Tags r) {
        r.put("title", vcGet(vc, "TITLE"));
        r.put("artist", vcGet(vc, "ARTIST"));
        r.put("album", vcGet(vc, "ALBUM"));
        r.put("albumartist", vcGet(vc, "ALBUMARTIST", "ALBUM ARTIST"));
        r.put("composer", vcGet(vc, "COMPOSER"));
        r.put("genre", vcGet(vc, "GENRE"));
        r.put("year", vcFirst(vc, "DATE", "YEAR"));
        String[] trk = splitPair(vcFirst(vc, "TRACKNUMBER"));
        r.put("track", stripZeros(trk[0]));
        String tt = vcFirst(vc, "TRACKTOTAL", "TOTALTRACKS");
        r.put("tracktotal", stripZeros(norm(tt).isEmpty() ? trk[1] : tt));
        String[] dsc = splitPair(vcFirst(vc, "DISCNUMBER"));
        r.put("disc", stripZeros(dsc[0]));
        String dt = vcFirst(vc, "DISCTOTAL", "TOTALDISCS");
        r.put("disctotal", stripZeros(norm(dt).isEmpty() ? dsc[1] : dt));
        r.put("comment", vcFirst(vc, "COMMENT", "DESCRIPTION"));
        r.put("lyrics", vcFirst(vc, "LYRICS", "UNSYNCEDLYRICS", "UNSYNCED LYRICS").replace("\r\n", "\n").replace('\r', '\n'));
    }

    private static void vcApply(VC vc, Map<String, String> ed, Map<String, String> orig) {
        if (changed(ed, orig, "title")) vcSet(vc, "TITLE", ed.get("title"));
        if (changed(ed, orig, "artist")) vcSet(vc, "ARTIST", ed.get("artist"));
        if (changed(ed, orig, "album")) vcSet(vc, "ALBUM", ed.get("album"));
        if (changed(ed, orig, "albumartist")) vcSet(vc, "ALBUMARTIST", ed.get("albumartist"), "ALBUM ARTIST");
        if (changed(ed, orig, "composer")) vcSet(vc, "COMPOSER", ed.get("composer"));
        if (changed(ed, orig, "genre")) vcSet(vc, "GENRE", ed.get("genre"));
        if (changed(ed, orig, "year")) vcSet(vc, "DATE", ed.get("year"), "YEAR");
        if (changed(ed, orig, "track", "tracktotal")) {
            vcSet(vc, "TRACKNUMBER", ed.get("track"));
            vcSet(vc, "TRACKTOTAL", ed.get("tracktotal"), "TOTALTRACKS");
        }
        if (changed(ed, orig, "disc", "disctotal")) {
            vcSet(vc, "DISCNUMBER", ed.get("disc"));
            vcSet(vc, "DISCTOTAL", ed.get("disctotal"), "TOTALDISCS");
        }
        if (changed(ed, orig, "comment")) vcSet(vc, "COMMENT", ed.get("comment"), "DESCRIPTION");
        if (changed(ed, orig, "lyrics")) vcSet(vc, "LYRICS", ed.get("lyrics"), "UNSYNCEDLYRICS", "UNSYNCED LYRICS");
    }

    /** Блок FLAC PICTURE (тип 3 — обложка спереди). */
    private static byte[] flacPicture(Cover c) {
        byte[] mime = c.mime.getBytes(StandardCharsets.ISO_8859_1);
        byte[] b = new byte[4 + 4 + mime.length + 4 + 4 * 4 + 4 + c.data.length];
        int p = 0;
        putBe32(b, p, 3); p += 4;
        putBe32(b, p, mime.length); p += 4;
        System.arraycopy(mime, 0, b, p, mime.length); p += mime.length;
        putBe32(b, p, 0); p += 4; // описание пустое
        putBe32(b, p, c.width); p += 4;
        putBe32(b, p, c.height); p += 4;
        putBe32(b, p, 24); p += 4;
        putBe32(b, p, 0); p += 4;
        putBe32(b, p, c.data.length); p += 4;
        System.arraycopy(c.data, 0, b, p, c.data.length);
        return b;
    }

    // ====================================================================================
    // FLAC
    // ====================================================================================

    private static final class FlacBlock {
        final int type;
        final byte[] data;

        FlacBlock(int type, byte[] data) {
            this.type = type;
            this.data = data;
        }
    }

    private static final class Flac {
        long prefix = 0; // ID3v2 перед fLaC
        long audioStart;
        final List<FlacBlock> blocks = new ArrayList<>();
    }

    private static Flac parseFlac(RandomAccessFile raf) throws IOException {
        Flac fl = new Flac();
        byte[] h = readAt(raf, 0, 10);
        if (h[0] == 'I' && h[1] == 'D' && h[2] == '3') fl.prefix = id3TotalLen(h);
        byte[] m = readAt(raf, fl.prefix, 4);
        if (!(m[0] == 'f' && m[1] == 'L' && m[2] == 'a' && m[3] == 'C')) throw new IOException("Это не FLAC");
        long pos = fl.prefix + 4;
        while (true) {
            if (pos + 4 > raf.length()) throw new IOException("Повреждён заголовок FLAC");
            byte[] bh = readAt(raf, pos, 4);
            boolean last = (bh[0] & 0x80) != 0;
            int type = bh[0] & 0x7F;
            int len = ((bh[1] & 0xFF) << 16) | ((bh[2] & 0xFF) << 8) | (bh[3] & 0xFF);
            if (pos + 4 + len > raf.length()) throw new IOException("Повреждён заголовок FLAC");
            fl.blocks.add(new FlacBlock(type, readAt(raf, pos + 4, len)));
            pos += 4 + len;
            if (last) break;
        }
        fl.audioStart = pos;
        return fl;
    }

    private static Tags readFlac(RandomAccessFile raf) throws IOException {
        Flac fl = parseFlac(raf);
        Tags r = new Tags();
        r.format = "FLAC";
        for (FlacBlock b : fl.blocks) {
            if (b.type == 4) vcToTags(parseVc(b.data, 0), r);
            if (b.type == 6) r.hasCover = true;
        }
        return r;
    }

    private static void writeFlac(File file, Map<String, String> ed, Map<String, String> orig,
                                  int coverMode, Cover cover) throws IOException {
        Flac fl;
        byte[] prefix;
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            fl = parseFlac(raf);
            prefix = readAt(raf, 0, (int) fl.prefix);
        }
        List<FlacBlock> out = new ArrayList<>();
        for (FlacBlock b : fl.blocks) if (b.type == 0) out.add(b);
        for (FlacBlock b : fl.blocks) if (b.type != 0 && b.type != 1 && b.type != 4 && b.type != 6) out.add(b);
        VC vc = new VC();
        for (FlacBlock b : fl.blocks) if (b.type == 4) { vc = parseVc(b.data, 0); break; }
        vcApply(vc, ed, orig);
        out.add(new FlacBlock(4, buildVc(vc)));
        if (coverMode == COVER_KEEP) {
            for (FlacBlock b : fl.blocks) if (b.type == 6) out.add(b);
        } else if (coverMode == COVER_REPLACE) {
            out.add(new FlacBlock(6, flacPicture(cover)));
        }
        long core = 0;
        for (FlacBlock b : out) {
            if (b.data.length > 0xFFFFFF) throw new IOException("Блок метаданных FLAC слишком большой");
            core += 4 + b.data.length;
        }
        long old = fl.audioStart - fl.prefix - 4;
        long left = old - core;
        int padData;
        if (left == 0) padData = -1; // без блока заполнения
        else if (left >= 4 && left - 4 <= 65536) padData = (int) (left - 4);
        else padData = 2048;
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(prefix);
        o.write(new byte[]{'f', 'L', 'a', 'C'});
        int total = out.size() + (padData >= 0 ? 1 : 0);
        int i = 0;
        for (FlacBlock b : out) {
            i++;
            boolean last = i == total;
            writeFlacBlock(o, (last ? 0x80 : 0) | b.type, b.data);
        }
        if (padData >= 0) writeFlacBlock(o, 0x80 | 1, new byte[padData]);
        replaceRegion(file, 0, fl.audioStart, o.toByteArray());
    }

    private static void writeFlacBlock(ByteArrayOutputStream o, int typeByte, byte[] data) throws IOException {
        o.write(typeByte);
        o.write((data.length >>> 16) & 0xFF);
        o.write((data.length >>> 8) & 0xFF);
        o.write(data.length & 0xFF);
        o.write(data);
    }

    // ====================================================================================
    // OGG (Vorbis / Opus)
    // ====================================================================================

    private static final int[] CRC_TABLE = new int[256];

    static {
        for (int i = 0; i < 256; i++) {
            int r = i << 24;
            for (int j = 0; j < 8; j++) r = (r & 0x80000000) != 0 ? (r << 1) ^ 0x04C11DB7 : r << 1;
            CRC_TABLE[i] = r;
        }
    }

    private static int oggCrc(byte[] b) {
        int c = 0;
        for (byte x : b) c = (c << 8) ^ CRC_TABLE[((c >>> 24) ^ (x & 0xFF)) & 0xFF];
        return c;
    }

    private static final class OggPage {
        int size;       // всего байт на диске
        int segments;
        int[] lacing;
        byte[] body;
        int headerType;
        long granule;
        int serial;
        int seq;
        byte[] raw;     // страница целиком
    }

    private static OggPage parseOggPage(byte[] h, byte[] seg, byte[] body) {
        OggPage p = new OggPage();
        p.segments = seg.length;
        p.lacing = new int[seg.length];
        for (int i = 0; i < seg.length; i++) p.lacing[i] = seg[i] & 0xFF;
        p.body = body;
        p.headerType = h[5] & 0xFF;
        p.granule = ((long) le32(h, 6) & 0xFFFFFFFFL) | ((long) le32(h, 10) << 32);
        p.serial = le32(h, 14);
        p.seq = le32(h, 18);
        p.size = 27 + seg.length + body.length;
        p.raw = cat(h, seg, body);
        return p;
    }

    private static OggPage readOggPage(RandomAccessFile raf, long pos) throws IOException {
        if (pos + 27 > raf.length()) return null;
        byte[] h = readAt(raf, pos, 27);
        if (!(h[0] == 'O' && h[1] == 'g' && h[2] == 'g' && h[3] == 'S')) throw new IOException("Повреждён Ogg");
        int n = h[26] & 0xFF;
        byte[] seg = readAt(raf, pos + 27, n);
        int bl = 0;
        for (byte s : seg) bl += s & 0xFF;
        byte[] body = readAt(raf, pos + 27 + n, bl);
        return parseOggPage(h, seg, body);
    }

    private static final class OggHeaders {
        boolean opus;
        long firstPageEnd;          // конец BOS-страницы
        long headersEnd;            // конец последней страницы с заголовками
        int headerPagesAfterFirst;  // сколько страниц между ними
        int serial;
        List<byte[]> packets = new ArrayList<>();
    }

    private static OggHeaders parseOggHeaders(RandomAccessFile raf) throws IOException {
        OggHeaders o = new OggHeaders();
        OggPage first = readOggPage(raf, 0);
        if (first == null || first.body.length < 8) throw new IOException("Повреждён Ogg");
        byte[] b = first.body;
        if (b[0] == 1 && b[1] == 'v' && b[2] == 'o' && b[3] == 'r' && b[4] == 'b' && b[5] == 'i' && b[6] == 's') o.opus = false;
        else if (b[0] == 'O' && b[1] == 'p' && b[2] == 'u' && b[3] == 's' && b[4] == 'H' && b[5] == 'e' && b[6] == 'a' && b[7] == 'd') o.opus = true;
        else throw new UnsupportedException("Этот контейнер Ogg не поддерживается: теги можно менять у Vorbis и Opus");
        o.serial = first.serial;
        int need = o.opus ? 2 : 3;
        ByteArrayOutputStream cur = new ByteArrayOutputStream();
        long pos = 0;
        boolean firstPage = true;
        while (o.packets.size() < need) {
            OggPage pg = firstPage ? first : readOggPage(raf, pos);
            if (pg == null) throw new IOException("Повреждён Ogg: не найдены заголовки");
            int off = 0;
            for (int i = 0; i < pg.segments; i++) {
                int l = pg.lacing[i];
                cur.write(pg.body, off, l);
                off += l;
                if (l < 255) {
                    o.packets.add(cur.toByteArray());
                    cur.reset();
                    if (o.packets.size() == need && i != pg.segments - 1) {
                        throw new UnsupportedException("Нестандартная раскладка Ogg: заголовки делят страницу с аудио");
                    }
                    if (o.packets.size() == need) break;
                }
            }
            pos += pg.size;
            if (firstPage) {
                o.firstPageEnd = pos;
                firstPage = false;
            } else {
                o.headerPagesAfterFirst++;
            }
        }
        o.headersEnd = pos;
        return o;
    }

    private static VC oggVc(OggHeaders h) throws IOException {
        byte[] c = h.packets.get(1);
        return parseVc(c, h.opus ? 8 : 7);
    }

    private static Tags readOgg(RandomAccessFile raf) throws IOException {
        OggHeaders h = parseOggHeaders(raf);
        VC vc = oggVc(h);
        Tags r = new Tags();
        r.format = h.opus ? "OPUS" : "OGG";
        vcToTags(vc, r);
        r.hasCover = !vcGet(vc, "METADATA_BLOCK_PICTURE").isEmpty() || !vcGet(vc, "COVERART").isEmpty();
        return r;
    }

    private static byte[] oggPage(int type, long granule, int serial, int seq, int[] lacing, int nseg, byte[] data) {
        byte[] p = new byte[27 + nseg + data.length];
        p[0] = 'O'; p[1] = 'g'; p[2] = 'g'; p[3] = 'S';
        p[4] = 0;
        p[5] = (byte) type;
        putLe32(p, 6, (int) granule);
        putLe32(p, 10, (int) (granule >>> 32));
        putLe32(p, 14, serial);
        putLe32(p, 18, seq);
        p[26] = (byte) nseg;
        for (int i = 0; i < nseg; i++) p[27 + i] = (byte) lacing[i];
        System.arraycopy(data, 0, p, 27 + nseg, data.length);
        putLe32(p, 22, oggCrc(p));
        return p;
    }

    /** Раскладывает пакеты заголовков по страницам; возвращает байты страниц и их число в [pageCount]. */
    private static byte[] paginate(List<byte[]> packets, int serial, int firstSeq, int[] pageCount) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int[] lacing = new int[255];
        int n = 0;
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        boolean continued = false;
        int seq = firstSeq;
        int pages = 0;
        for (byte[] p : packets) {
            int off = 0;
            boolean finished = false;
            while (!finished) {
                int chunk = Math.min(255, p.length - off);
                lacing[n++] = chunk;
                data.write(p, off, chunk);
                off += chunk;
                finished = chunk < 255;
                if (n == 255) {
                    boolean contNext = !finished;
                    byte[] pg = oggPage(continued ? 1 : 0, contNext ? -1L : 0L, serial, seq++, lacing, n, data.toByteArray());
                    out.write(pg, 0, pg.length);
                    pages++;
                    n = 0;
                    data.reset();
                    continued = contNext;
                }
            }
        }
        if (n > 0) {
            byte[] pg = oggPage(continued ? 1 : 0, 0L, serial, seq++, lacing, n, data.toByteArray());
            out.write(pg, 0, pg.length);
            pages++;
        }
        pageCount[0] = pages;
        return out.toByteArray();
    }

    private static void writeOgg(File file, Map<String, String> ed, Map<String, String> orig,
                                 int coverMode, Cover cover) throws IOException {
        OggHeaders h;
        byte[] firstRaw;
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            h = parseOggHeaders(raf);
            firstRaw = readAt(raf, 0, (int) h.firstPageEnd);
        }
        VC vc = oggVc(h);
        vcApply(vc, ed, orig);
        if (coverMode != COVER_KEEP) {
            vcRemove(vc, "METADATA_BLOCK_PICTURE", "COVERART", "COVERARTMIME");
            if (coverMode == COVER_REPLACE) {
                vc.items.add("METADATA_BLOCK_PICTURE=" + Base64.getEncoder().encodeToString(flacPicture(cover)));
            }
        }
        byte[] vcBytes = buildVc(vc);
        byte[] commentPacket = h.opus
            ? cat("OpusTags".getBytes(StandardCharsets.ISO_8859_1), vcBytes)
            : cat(new byte[]{3, 'v', 'o', 'r', 'b', 'i', 's'}, vcBytes, new byte[]{1});
        List<byte[]> pk = new ArrayList<>();
        pk.add(commentPacket);
        if (!h.opus) pk.add(h.packets.get(2));
        int[] cnt = new int[1];
        byte[] newPages = paginate(pk, h.serial, 1, cnt);
        int delta = cnt[0] - h.headerPagesAfterFirst;
        long oldRegion = h.headersEnd - h.firstPageEnd;

        if (delta == 0 && newPages.length == oldRegion) {
            try (RandomAccessFile w = new RandomAccessFile(file, "rw")) {
                w.seek(h.firstPageEnd);
                w.write(newPages);
            }
            return;
        }
        File tmp = tmpFor(file);
        try {
            try (InputStream in = new BufferedInputStream(new FileInputStream(file), 1 << 16);
                 OutputStream out = new BufferedOutputStream(new FileOutputStream(tmp), 1 << 16)) {
                out.write(firstRaw);
                out.write(newPages);
                skipN(in, h.headersEnd);
                byte[] hd = new byte[27];
                while (true) {
                    int r = readUpTo(in, hd, 27);
                    if (r == 0) break;
                    if (r < 27 || !(hd[0] == 'O' && hd[1] == 'g' && hd[2] == 'g' && hd[3] == 'S')) {
                        out.write(hd, 0, r); // хвост, не похожий на страницу, переносим как есть
                        copyAll(in, out);
                        break;
                    }
                    int ns = hd[26] & 0xFF;
                    byte[] seg = new byte[ns];
                    if (readUpTo(in, seg, ns) < ns) throw new IOException("Повреждён Ogg");
                    int bl = 0;
                    for (byte s : seg) bl += s & 0xFF;
                    byte[] body = new byte[bl];
                    if (readUpTo(in, body, bl) < bl) throw new IOException("Повреждён Ogg");
                    byte[] page = cat(hd, seg, body);
                    if (delta != 0 && le32(hd, 14) == h.serial) {
                        putLe32(page, 18, le32(hd, 18) + delta);
                        putLe32(page, 22, 0);
                        putLe32(page, 22, oggCrc(page));
                    }
                    out.write(page);
                }
            }
            swap(file, tmp);
        } finally {
            if (tmp.exists()) tmp.delete();
        }
    }

    private static int readUpTo(InputStream in, byte[] b, int len) throws IOException {
        int got = 0;
        while (got < len) {
            int r = in.read(b, got, len - got);
            if (r < 0) break;
            got += r;
        }
        return got;
    }

    // ====================================================================================
    // MP4 / M4A
    // ====================================================================================

    private static final String CMT = "©";

    private static final class Mb {
        int start, end, hdr;
        String type;
    }

    private static List<Mb> kids(byte[] b, int from, int to) {
        List<Mb> l = new ArrayList<>();
        int p = from;
        while (p + 8 <= to) {
            long sz = be32(b, p) & 0xFFFFFFFFL;
            int hdr = 8;
            if (sz == 1) {
                if (p + 16 > to) break;
                sz = be64(b, p + 8);
                hdr = 16;
            } else if (sz == 0) {
                sz = to - p;
            }
            if (sz < hdr || p + sz > to) break;
            Mb m = new Mb();
            m.start = p;
            m.end = (int) (p + sz);
            m.hdr = hdr;
            m.type = new String(b, p + 4, 4, StandardCharsets.ISO_8859_1);
            l.add(m);
            p += (int) sz;
        }
        return l;
    }

    private static byte[] box(String type, byte[]... parts) {
        int n = 8;
        for (byte[] p : parts) n += p.length;
        byte[] b = new byte[n];
        putBe32(b, 0, n);
        System.arraycopy(type.getBytes(StandardCharsets.ISO_8859_1), 0, b, 4, 4);
        int o = 8;
        for (byte[] p : parts) {
            System.arraycopy(p, 0, b, o, p.length);
            o += p.length;
        }
        return b;
    }

    private static byte[] dataBox(int dtype, byte[] payload) {
        byte[] head = new byte[8];
        putBe32(head, 0, dtype);
        return box("data", head, payload);
    }

    private static final class MoovInfo {
        long start, end;
    }

    private static MoovInfo findMoov(RandomAccessFile raf) throws IOException {
        long len = raf.length();
        long pos = 0;
        while (pos + 8 <= len) {
            byte[] h = readAt(raf, pos, 8);
            long sz = be32(h, 0) & 0xFFFFFFFFL;
            String type = new String(h, 4, 4, StandardCharsets.ISO_8859_1);
            if (sz == 1) sz = be64(readAt(raf, pos + 8, 8), 0);
            else if (sz == 0) sz = len - pos;
            if (sz < 8 || pos + sz > len) break;
            if (type.equals("moov")) {
                if (sz > 200L * 1024 * 1024) throw new IOException("Слишком большой заголовок MP4");
                MoovInfo m = new MoovInfo();
                m.start = pos;
                m.end = pos + sz;
                return m;
            }
            pos += sz;
        }
        throw new IOException("В файле MP4 нет блока moov");
    }

    private static final class Item {
        final String type;
        final byte[] raw;

        Item(String type, byte[] raw) {
            this.type = type;
            this.raw = raw;
        }
    }

    private static final class Mp4Meta {
        byte[] hdlr;
        final List<Item> items = new ArrayList<>();
        final List<byte[]> otherMeta = new ArrayList<>();
        Mb udta, meta;
    }

    private static Mp4Meta parseMp4Meta(byte[] moov) {
        Mp4Meta r = new Mp4Meta();
        for (Mb k : kids(moov, 8, moov.length)) if (k.type.equals("udta")) r.udta = k;
        if (r.udta == null) return r;
        for (Mb k : kids(moov, r.udta.start + r.udta.hdr, r.udta.end)) if (k.type.equals("meta")) r.meta = k;
        if (r.meta == null) return r;
        int ms = r.meta.start + r.meta.hdr;
        // ISO: после заголовка идут version/flags (4 байта); у старых QuickTime-файлов их нет, сразу атом hdlr
        boolean quickTime = ms + 8 <= r.meta.end && new String(moov, ms + 4, 4, StandardCharsets.ISO_8859_1).equals("hdlr");
        if (!quickTime) ms += 4;
        for (Mb k : kids(moov, ms, r.meta.end)) {
            byte[] raw = Arrays.copyOfRange(moov, k.start, k.end);
            if (k.type.equals("hdlr")) {
                r.hdlr = raw;
            } else if (k.type.equals("ilst")) {
                for (Mb it : kids(moov, k.start + k.hdr, k.end)) {
                    r.items.add(new Item(it.type, Arrays.copyOfRange(moov, it.start, it.end)));
                }
            } else if (!k.type.equals("free") && !k.type.equals("skip")) {
                r.otherMeta.add(raw);
            }
        }
        return r;
    }

    /** Содержимое первого атома data: {тип, смещение полезных данных, длина}. */
    private static int[] firstData(byte[] raw) {
        List<Mb> k = kids(raw, 8, raw.length);
        for (Mb m : k) {
            if (m.type.equals("data") && m.end - m.start >= 16) {
                return new int[]{be32(raw, m.start + 8), m.start + 16, m.end - m.start - 16};
            }
        }
        return null;
    }

    private static String itemText(List<Item> items, String type) {
        for (Item it : items) {
            if (!it.type.equals(type)) continue;
            int[] d = firstData(it.raw);
            if (d == null) continue;
            if (d[0] == 2) return new String(it.raw, d[1], d[2], StandardCharsets.UTF_16BE).trim();
            return new String(it.raw, d[1], d[2], StandardCharsets.UTF_8).replace("\u0000", "").trim();
        }
        return "";
    }

    private static Item findItem(List<Item> items, String type) {
        for (Item it : items) if (it.type.equals(type)) return it;
        return null;
    }

    private static Tags readMp4(RandomAccessFile raf) throws IOException {
        MoovInfo mi = findMoov(raf);
        byte[] moov = readAt(raf, mi.start, (int) (mi.end - mi.start));
        Mp4Meta m = parseMp4Meta(moov);
        Tags r = new Tags();
        r.format = "M4A";
        r.put("title", itemText(m.items, CMT + "nam"));
        r.put("artist", itemText(m.items, CMT + "ART"));
        r.put("album", itemText(m.items, CMT + "alb"));
        r.put("albumartist", itemText(m.items, "aART"));
        r.put("composer", itemText(m.items, CMT + "wrt"));
        String g = itemText(m.items, CMT + "gen");
        if (g.isEmpty()) {
            Item gi = findItem(m.items, "gnre");
            int[] d = gi == null ? null : firstData(gi.raw);
            if (d != null && d[2] >= 2) g = genreName(be16(gi.raw, d[1]) - 1);
        }
        r.put("genre", g);
        r.put("year", itemText(m.items, CMT + "day"));
        Item tr = findItem(m.items, "trkn");
        int[] td = tr == null ? null : firstData(tr.raw);
        if (td != null && td[2] >= 4) {
            int n = be16(tr.raw, td[1] + 2);
            r.put("track", n == 0 ? "" : String.valueOf(n));
            if (td[2] >= 6) {
                int t = be16(tr.raw, td[1] + 4);
                r.put("tracktotal", t == 0 ? "" : String.valueOf(t));
            }
        }
        Item di = findItem(m.items, "disk");
        int[] dd = di == null ? null : firstData(di.raw);
        if (dd != null && dd[2] >= 4) {
            int n = be16(di.raw, dd[1] + 2);
            r.put("disc", n == 0 ? "" : String.valueOf(n));
            if (dd[2] >= 6) {
                int t = be16(di.raw, dd[1] + 4);
                r.put("disctotal", t == 0 ? "" : String.valueOf(t));
            }
        }
        r.put("comment", itemText(m.items, CMT + "cmt"));
        r.put("lyrics", itemText(m.items, CMT + "lyr").replace("\r\n", "\n").replace('\r', '\n'));
        r.hasCover = findItem(m.items, "covr") != null;
        return r;
    }

    private static void setItems(List<Item> items, String type, byte[] rawOrNull) {
        for (int i = items.size() - 1; i >= 0; i--) if (items.get(i).type.equals(type)) items.remove(i);
        if (rawOrNull != null) items.add(new Item(type, rawOrNull));
    }

    private static void setMp4Text(List<Item> items, String type, String val) {
        val = norm(val);
        setItems(items, type, val.isEmpty() ? null : box(type, dataBox(1, val.getBytes(StandardCharsets.UTF_8))));
    }

    private static byte[] pairItem(String type, String a, String b, int len) {
        if (norm(a).isEmpty() && norm(b).isEmpty()) return null;
        byte[] p = new byte[len];
        putBe16(p, 2, Math.min(65535, toInt(a)));
        putBe16(p, 4, Math.min(65535, toInt(b)));
        return box(type, dataBox(0, p));
    }

    private static byte[] defaultHdlr() {
        byte[] p = new byte[25]; // version/flags, pre_defined, 'mdir', 'appl', 0, 0, name(1)
        p[8] = 'm'; p[9] = 'd'; p[10] = 'i'; p[11] = 'r';
        p[12] = 'a'; p[13] = 'p'; p[14] = 'p'; p[15] = 'l';
        return box("hdlr", p);
    }

    private static byte[] buildMoov(byte[] moov, Mp4Meta m, int padBytes) {
        ByteArrayOutputStream ilst = new ByteArrayOutputStream();
        for (Item it : m.items) ilst.write(it.raw, 0, it.raw.length);
        List<byte[]> metaParts = new ArrayList<>();
        metaParts.add(new byte[4]);
        metaParts.add(m.hdlr != null ? m.hdlr : defaultHdlr());
        metaParts.add(box("ilst", ilst.toByteArray()));
        metaParts.addAll(m.otherMeta);
        if (padBytes >= 8) metaParts.add(box("free", new byte[padBytes - 8]));
        byte[] newMeta = box("meta", metaParts.toArray(new byte[0][]));

        // udta: все прочие дочерние атомы остаются, meta заменяется
        List<byte[]> udtaParts = new ArrayList<>();
        if (m.udta != null) {
            for (Mb k : kids(moov, m.udta.start + m.udta.hdr, m.udta.end)) {
                if (!k.type.equals("meta")) udtaParts.add(Arrays.copyOfRange(moov, k.start, k.end));
            }
        }
        udtaParts.add(newMeta);
        byte[] newUdta = box("udta", udtaParts.toArray(new byte[0][]));

        List<byte[]> moovParts = new ArrayList<>();
        boolean placed = false;
        for (Mb k : kids(moov, 8, moov.length)) {
            if (m.udta != null && k.start == m.udta.start) {
                moovParts.add(newUdta);
                placed = true;
            } else {
                moovParts.add(Arrays.copyOfRange(moov, k.start, k.end));
            }
        }
        if (!placed) moovParts.add(newUdta);
        return box("moov", moovParts.toArray(new byte[0][]));
    }

    /** Сдвигает смещения чанков (stco / co64), которые указывают за старый конец moov. */
    private static void fixOffsets(byte[] moov, int from, int to, long threshold, long delta) {
        for (Mb k : kids(moov, from, to)) {
            switch (k.type) {
                case "trak": case "mdia": case "minf": case "stbl":
                    fixOffsets(moov, k.start + k.hdr, k.end, threshold, delta);
                    break;
                case "stco": {
                    int p = k.start + k.hdr;
                    int n = be32(moov, p + 4);
                    for (int i = 0; i < n && p + 8 + 4 * i + 4 <= k.end; i++) {
                        int o = p + 8 + 4 * i;
                        long v = be32(moov, o) & 0xFFFFFFFFL;
                        if (v >= threshold) putBe32(moov, o, (int) (v + delta));
                    }
                    break;
                }
                case "co64": {
                    int p = k.start + k.hdr;
                    int n = be32(moov, p + 4);
                    for (int i = 0; i < n && p + 8 + 8 * i + 8 <= k.end; i++) {
                        int o = p + 8 + 8 * i;
                        long v = be64(moov, o);
                        if (v >= threshold) {
                            long nv = v + delta;
                            putBe32(moov, o, (int) (nv >>> 32));
                            putBe32(moov, o + 4, (int) nv);
                        }
                    }
                    break;
                }
                default:
            }
        }
    }

    private static void writeMp4(File file, Map<String, String> ed, Map<String, String> orig,
                                 int coverMode, Cover cover) throws IOException {
        MoovInfo mi;
        byte[] moov;
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            mi = findMoov(raf);
            moov = readAt(raf, mi.start, (int) (mi.end - mi.start));
        }
        if ((be32(moov, 0) & 0xFFFFFFFFL) != moov.length) throw new UnsupportedException("Нестандартный заголовок MP4");
        Mp4Meta m = parseMp4Meta(moov);
        List<Item> it = m.items;

        if (changed(ed, orig, "title")) setMp4Text(it, CMT + "nam", ed.get("title"));
        if (changed(ed, orig, "artist")) setMp4Text(it, CMT + "ART", ed.get("artist"));
        if (changed(ed, orig, "album")) setMp4Text(it, CMT + "alb", ed.get("album"));
        if (changed(ed, orig, "albumartist")) setMp4Text(it, "aART", ed.get("albumartist"));
        if (changed(ed, orig, "composer")) setMp4Text(it, CMT + "wrt", ed.get("composer"));
        if (changed(ed, orig, "genre")) {
            setItems(it, "gnre", null);
            setMp4Text(it, CMT + "gen", ed.get("genre"));
        }
        if (changed(ed, orig, "year")) setMp4Text(it, CMT + "day", ed.get("year"));
        if (changed(ed, orig, "track", "tracktotal")) setItems(it, "trkn", pairItem("trkn", ed.get("track"), ed.get("tracktotal"), 8));
        if (changed(ed, orig, "disc", "disctotal")) setItems(it, "disk", pairItem("disk", ed.get("disc"), ed.get("disctotal"), 6));
        if (changed(ed, orig, "comment")) setMp4Text(it, CMT + "cmt", ed.get("comment"));
        if (changed(ed, orig, "lyrics")) setMp4Text(it, CMT + "lyr", ed.get("lyrics"));
        if (coverMode != COVER_KEEP) {
            setItems(it, "covr", null);
            if (coverMode == COVER_REPLACE) {
                int dt = cover.mime.contains("png") ? 14 : 13;
                it.add(new Item("covr", box("covr", dataBox(dt, cover.data))));
            }
        }

        byte[] built = buildMoov(moov, m, 0);
        long oldSize = moov.length;
        if (built.length == oldSize) {
            // размер не изменился
        } else if (built.length <= oldSize - 8 && oldSize - built.length <= 65536) {
            built = buildMoov(moov, m, (int) (oldSize - built.length)); // влезает: добиваем free до прежнего размера
        } else {
            built = buildMoov(moov, m, 1024);                           // растёт: оставляем запас на будущее
        }
        long delta = built.length - oldSize;
        if (delta != 0) fixOffsets(built, 8, built.length, mi.end, delta);
        replaceRegion(file, mi.start, mi.end, built);
    }
}
