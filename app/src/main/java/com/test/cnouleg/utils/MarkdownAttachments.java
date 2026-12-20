package com.test.cnouleg.utils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

public final class MarkdownAttachments {

    private static final String COMPONENT_SAFE =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_.!~*'";
    private static final String URI_SAFE = COMPONENT_SAFE + "()" + ";,/?:@&=+$#";
    private static final char[] HEX = "0123456789ABCDEF".toCharArray();

    private static final Pattern SCHEME = Pattern.compile("^[a-z][a-z0-9+.-]*:", Pattern.CASE_INSENSITIVE);
    private static final Pattern NOT_A_NAME = Pattern.compile("[/\\\\?#]");
    private static final Pattern BAD_NAME_CHARS = Pattern.compile("[/\\\\\\u0000-\\u001f]");
    private static final Pattern PLACEHOLDER_BLOCK =
            Pattern.compile("(?:\\n\\n)?!\\[[^\\]\\n]*\\]\\(#uploading-\\d+\\)");
    private static final Pattern UPLOAD_PLACEHOLDER_DEST =
            Pattern.compile("^#uploading-\\d+$");
    private static final Pattern ALT_INVALID_CHARS = Pattern.compile("[\\[\\]\\\\\\r\\n]+");
    private static final Pattern MULTI_WHITESPACE = Pattern.compile("\\s+");

    private MarkdownAttachments() {
    }

    @NonNull
    private static String percentEncode(@NonNull String value, @NonNull String safe) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        StringBuilder out = new StringBuilder(bytes.length);
        for (byte raw : bytes) {
            int b = raw & 0xFF;
            if (b < 0x80 && safe.indexOf((char) b) >= 0) {
                out.append((char) b);
            } else {
                out.append('%').append(HEX[b >>> 4]).append(HEX[b & 0x0F]);
            }
        }
        return out.toString();
    }

    @NonNull
    public static String encodeUriComponent(@NonNull String value) {
        return percentEncode(value, COMPONENT_SAFE + "()");
    }

    @NonNull
    public static String encodeUri(@NonNull String value) {
        return percentEncode(value, URI_SAFE);
    }

    @NonNull
    public static String attachmentReference(@NonNull String name) {
        return percentEncode(name, COMPONENT_SAFE);
    }

    @NonNull
    public static String contentUrl(@NonNull String apiUrl, @NonNull String noteId, @NonNull String path) {
        String base = apiUrl.endsWith("/") ? apiUrl.substring(0, apiUrl.length() - 1) : apiUrl;
        return base + "/content/" + encodeUriComponent(noteId) + "/" + encodeUriComponent(path);
    }

    private static int hexDigit(char c) {
        if (c >= '0' && c <= '9') return c - '0';
        if (c >= 'A' && c <= 'F') return 10 + (c - 'A');
        if (c >= 'a' && c <= 'f') return 10 + (c - 'a');
        return -1;
    }

    @Nullable
    public static String decodeUriComponent(@NonNull String value) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(value.length());
        int i = 0;
        int len = value.length();
        while (i < len) {
            if (value.charAt(i) == '%') {
                if (i + 2 >= len) return null;
                int hi = hexDigit(value.charAt(i + 1));
                int lo = hexDigit(value.charAt(i + 2));
                if (hi < 0 || lo < 0) return null;
                bytes.write((hi << 4) | lo);
                i += 3;
            } else {
                int next = value.indexOf('%', i);
                if (next < 0) next = len;
                byte[] chunk = value.substring(i, next).getBytes(StandardCharsets.UTF_8);
                bytes.write(chunk, 0, chunk.length);
                i = next;
            }
        }
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes.toByteArray()))
                    .toString();
        } catch (CharacterCodingException e) {
            return null;
        }
    }

    @Nullable
    public static String attachmentName(@Nullable String href) {
        if (href == null) return null;
        String raw = href.trim();
        if (raw.startsWith("./")) raw = raw.substring(2);
        if (raw.isEmpty() || NOT_A_NAME.matcher(raw).find() || SCHEME.matcher(raw).find()) {
            return null;
        }
        String name = decodeUriComponent(raw);
        if (name == null) return null;
        if (name.isEmpty() || ".".equals(name) || "..".equals(name) || BAD_NAME_CHARS.matcher(name).find()) {
            return null;
        }
        return name;
    }

    public static boolean isAttachmentReferenced(@NonNull String markdown, @NonNull String name) {
        return markdown.contains(name)
                || markdown.contains(encodeUriComponent(name))
                || markdown.contains(attachmentReference(name))
                || markdown.contains(encodeUri(name));
    }

    @NonNull
    public static String uniqueName(@NonNull String name, @NonNull Set<String> usedLowercase) {
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        String extension = dot > 0 ? name.substring(dot) : "";
        String candidate = name;
        int n = 2;
        while (usedLowercase.contains(candidate.toLowerCase(Locale.ROOT))) {
            candidate = base + "-" + (n++) + extension;
        }
        return candidate;
    }

    @NonNull
    public static String altText(@NonNull String text) {
        String cleaned = ALT_INVALID_CHARS.matcher(text).replaceAll(" ");
        return MULTI_WHITESPACE.matcher(cleaned).replaceAll(" ").trim();
    }

    @NonNull
    public static String fileBaseName(@NonNull String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    @NonNull
    public static String withoutUploadPlaceholders(@NonNull String markdown) {
        return PLACEHOLDER_BLOCK.matcher(markdown).replaceAll("");
    }

    public static boolean isUploadPlaceholderDestination(@Nullable String dest) {
        return dest != null && UPLOAD_PLACEHOLDER_DEST.matcher(dest).matches();
    }
}
