package com.test.cnouleg.utils;

import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Build;
import android.util.Size;
import android.webkit.MimeTypeMap;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.function.BooleanSupplier;

public final class ImageCompressor {

    public static final long MAX_PIXELS = 5_000_000L;
    public static final int MAX_SIDE = 8192;
    public static final long MAX_INPUT_PIXELS = 200_000_000L;
    public static final int WEBP_PHOTO_QUALITY = 82;
    public static final int WEBP_GRAPHICS_QUALITY = 90;
    public static final int JPEG_FALLBACK_QUALITY = 86;
    public static final long KEEP_ORIGINAL_UNDER_BYTES = 200L * 1024L;
    public static final double MIN_SAVINGS_FACTOR = 0.90;

    private static final String CACHE_DIR_NAME = "editor_attachments";

    public static final class Result {
        public final File file;
        public final String fileName;
        public final String mimeType;
        public final long sizeBytes;

        Result(@NonNull File file, @NonNull String fileName, @NonNull String mimeType) {
            this.file = file;
            this.fileName = fileName;
            this.mimeType = mimeType;
            this.sizeBytes = file.length();
        }
    }

    private ImageCompressor() {
    }

    @NonNull
    public static File getCacheDir(@NonNull Context context) {
        File dir = new File(context.getCacheDir(), CACHE_DIR_NAME);
        if (!dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        return dir;
    }

    @Nullable
    public static String resolveMimeType(@NonNull ContentResolver resolver,
                                         @NonNull Uri uri,
                                         @NonNull String fileName) {
        String mime = resolver.getType(uri);
        if (mime != null && !mime.isEmpty()) {
            return mime.toLowerCase(Locale.ROOT);
        }
        int dot = fileName.lastIndexOf('.');
        if (dot >= 0 && dot < fileName.length() - 1) {
            String ext = fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
            String guessed = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
            if (guessed != null) return guessed.toLowerCase(Locale.ROOT);
        }
        return null;
    }

    public static boolean isSvg(@Nullable String mime, @NonNull String fileName) {
        String lower = fileName.toLowerCase(Locale.ROOT);
        return "image/svg+xml".equals(mime) || lower.endsWith(".svg") || lower.endsWith(".svgz");
    }

    public static boolean isImage(@Nullable String mime, @NonNull String fileName) {
        if (mime != null && mime.startsWith("image/")) return true;
        String lower = fileName.toLowerCase(Locale.ROOT);
        return lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png")
                || lower.endsWith(".gif") || lower.endsWith(".webp") || lower.endsWith(".bmp")
                || lower.endsWith(".ico") || lower.endsWith(".heic") || lower.endsWith(".heif")
                || lower.endsWith(".avif") || lower.endsWith(".svg") || lower.endsWith(".svgz");
    }

    @Nullable
    @SuppressWarnings("deprecation")
    public static Result prepare(@NonNull Context context,
                                 @NonNull Uri uri,
                                 @NonNull String originalName,
                                 @Nullable String detectedMime,
                                 @NonNull BooleanSupplier isCancelled) {
        if (isCancelled.getAsBoolean()) return null;

        File cacheDir = getCacheDir(context);
        String lowerName = originalName.toLowerCase(Locale.ROOT);
        String safeExt = extractExtension(originalName);
        String mime = detectedMime != null ? detectedMime.toLowerCase(Locale.ROOT) : "";

        File originalFile;
        try {
            originalFile = copyToTempFile(context.getContentResolver(), uri, cacheDir, safeExt, isCancelled);
        } catch (IOException e) {
            return null;
        }
        if (originalFile == null || isCancelled.getAsBoolean()) {
            deleteQuietly(originalFile);
            return null;
        }

        // SVG aggiunto dall'elenco allegati: mantenuto intatto
        if (isSvg(mime, originalName)) {
            return new Result(originalFile, originalName, "image/svg+xml");
        }

        boolean isGif = "image/gif".equals(mime) || lowerName.endsWith(".gif");
        boolean isWebp = "image/webp".equals(mime) || lowerName.endsWith(".webp");
        boolean isAvif = "image/avif".equals(mime) || lowerName.endsWith(".avif");
        boolean isHeicOrHeif = "image/heic".equals(mime) || "image/heif".equals(mime)
                || "image/heic-sequence".equals(mime) || "image/heif-sequence".equals(mime)
                || lowerName.endsWith(".heic") || lowerName.endsWith(".heif");
        boolean isGraphics = "image/png".equals(mime) || "image/bmp".equals(mime)
                || "image/x-ms-bmp".equals(mime) || "image/x-icon".equals(mime)
                || "image/vnd.microsoft.icon".equals(mime)
                || lowerName.endsWith(".png") || lowerName.endsWith(".bmp") || lowerName.endsWith(".ico");

        int[] dims = readDimensions(originalFile);
        if (dims == null || dims[0] <= 0 || dims[1] <= 0
                || (long) dims[0] * (long) dims[1] > MAX_INPUT_PIXELS) {
            deleteQuietly(originalFile);
            return null;
        }

        int rawW = dims[0];
        int rawH = dims[1];
        long originalBytes = originalFile.length();
        boolean withinLimits = (long) rawW * (long) rawH <= MAX_PIXELS
                && Math.max(rawW, rawH) <= MAX_SIDE;

        String fallbackMime = !mime.isEmpty() ? mime : guessImageMime(lowerName);

        // GIF: sempre originale per non perdere l'animazione
        if (isGif) {
            return new Result(originalFile, originalName, "image/gif");
        }

        // Gia WebP/AVIF, oppure entro i limiti e sotto 200 KB (tranne HEIC/HEIF convertite a WebP)
        if (isWebp || isAvif || (!isHeicOrHeif && withinLimits && originalBytes <= KEEP_ORIGINAL_UNDER_BYTES)) {
            return new Result(originalFile, originalName, fallbackMime);
        }

        Bitmap decoded = decodeOrientedBitmap(originalFile, rawW, rawH);
        if (decoded == null || isCancelled.getAsBoolean()) {
            if (decoded != null) decoded.recycle();
            deleteQuietly(originalFile);
            return null;
        }

        int orientedW = decoded.getWidth();
        int orientedH = decoded.getHeight();
        double scale = computeTargetScale(orientedW, orientedH);
        boolean needsResize = scale < 1.0;

        Bitmap toEncode = decoded;
        if (needsResize) {
            int targetW = Math.max(1, (int) Math.round(orientedW * scale));
            int targetH = Math.max(1, (int) Math.round(orientedH * scale));
            Bitmap scaled = Bitmap.createScaledBitmap(decoded, targetW, targetH, true);
            if (scaled != decoded) {
                decoded.recycle();
            }
            toEncode = scaled;
        }

        if (isCancelled.getAsBoolean()) {
            toEncode.recycle();
            deleteQuietly(originalFile);
            return null;
        }

        Bitmap.CompressFormat webpFormat = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                ? Bitmap.CompressFormat.WEBP_LOSSY
                : Bitmap.CompressFormat.WEBP;
        int webpQuality = isGraphics ? WEBP_GRAPHICS_QUALITY : WEBP_PHOTO_QUALITY;

        File encodedFile = null;
        String finalExt = ".webp";
        String finalMime = "image/webp";
        boolean ok = false;

        try {
            encodedFile = File.createTempFile("enc_", finalExt, cacheDir);
            ok = compressToFile(toEncode, webpFormat, webpQuality, encodedFile);
            if (!ok) {
                deleteQuietly(encodedFile);
                finalExt = ".jpg";
                finalMime = "image/jpeg";
                encodedFile = File.createTempFile("enc_", finalExt, cacheDir);
                ok = compressToFile(toEncode, Bitmap.CompressFormat.JPEG, JPEG_FALLBACK_QUALITY, encodedFile);
            }
        } catch (IOException e) {
            ok = false;
        } finally {
            toEncode.recycle();
        }

        if (isCancelled.getAsBoolean() || !ok || encodedFile == null) {
            deleteQuietly(encodedFile);
            deleteQuietly(originalFile);
            return null;
        }

        // Senza ridimensionamento e risparmio inferiore al 10%: tieni originale (salvo HEIC/HEIF)
        if (!needsResize && !isHeicOrHeif && encodedFile.length() > originalBytes * MIN_SAVINGS_FACTOR) {
            deleteQuietly(encodedFile);
            return new Result(originalFile, originalName, fallbackMime);
        }

        deleteQuietly(originalFile);
        String newFileName = MarkdownAttachments.fileBaseName(originalName) + finalExt;
        return new Result(encodedFile, newFileName, finalMime);
    }

    @Nullable
    private static int[] readDimensions(@NonNull File file) {
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getPath(), opts);
        if (opts.outWidth > 0 && opts.outHeight > 0) {
            return new int[]{opts.outWidth, opts.outHeight};
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            final int[] headerDims = new int[2];
            try {
                ImageDecoder.Source source = ImageDecoder.createSource(file);
                Bitmap probe = ImageDecoder.decodeBitmap(source, (decoder, info, src) -> {
                    Size size = info.getSize();
                    headerDims[0] = size.getWidth();
                    headerDims[1] = size.getHeight();
                    int sample = Math.max(1, Math.max(size.getWidth(), size.getHeight()));
                    decoder.setTargetSampleSize(sample);
                    decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                });
                probe.recycle();
                if (headerDims[0] > 0 && headerDims[1] > 0) {
                    return headerDims;
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    @Nullable
    private static Bitmap decodeOrientedBitmap(@NonNull File file, int rawW, int rawH) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                ImageDecoder.Source source = ImageDecoder.createSource(file);
                return ImageDecoder.decodeBitmap(source, (decoder, info, src) -> {
                    Size size = info.getSize();
                    int sample = computePowerOfTwoSampleSize(size.getWidth(), size.getHeight());
                    if (sample > 1) {
                        decoder.setTargetSampleSize(sample);
                    }
                    decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                });
            } catch (Throwable ignored) {
                return null;
            }
        }

        try {
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = computePowerOfTwoSampleSize(rawW, rawH);
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            Bitmap bitmap = BitmapFactory.decodeFile(file.getPath(), opts);
            if (bitmap == null) return null;

            return applyExifOrientation(file, bitmap);
        } catch (Throwable ignored) {
            return null;
        }
    }

    @NonNull
    private static Bitmap applyExifOrientation(@NonNull File file, @NonNull Bitmap bitmap) {
        int orientation;
        try {
            ExifInterface exif = new ExifInterface(file.getPath());
            orientation = exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
            );
        } catch (IOException e) {
            return bitmap;
        }

        Matrix matrix = new Matrix();
        switch (orientation) {
            case ExifInterface.ORIENTATION_FLIP_HORIZONTAL:
                matrix.setScale(-1f, 1f);
                break;
            case ExifInterface.ORIENTATION_ROTATE_180:
                matrix.setRotate(180f);
                break;
            case ExifInterface.ORIENTATION_FLIP_VERTICAL:
                matrix.setRotate(180f);
                matrix.postScale(-1f, 1f);
                break;
            case ExifInterface.ORIENTATION_TRANSPOSE:
                matrix.setRotate(90f);
                matrix.postScale(-1f, 1f);
                break;
            case ExifInterface.ORIENTATION_ROTATE_90:
                matrix.setRotate(90f);
                break;
            case ExifInterface.ORIENTATION_TRANSVERSE:
                matrix.setRotate(-90f);
                matrix.postScale(-1f, 1f);
                break;
            case ExifInterface.ORIENTATION_ROTATE_270:
                matrix.setRotate(-90f);
                break;
            case ExifInterface.ORIENTATION_NORMAL:
            default:
                return bitmap;
        }

        try {
            Bitmap oriented = Bitmap.createBitmap(
                    bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), matrix, true
            );
            if (oriented != bitmap) {
                bitmap.recycle();
            }
            return oriented;
        } catch (OutOfMemoryError e) {
            return bitmap;
        }
    }

    private static double computeTargetScale(int width, int height) {
        double maxDim = Math.max(width, height);
        double pixels = (double) width * (double) height;
        if (maxDim <= MAX_SIDE && pixels <= MAX_PIXELS) {
            return 1.0;
        }
        double sideScale = MAX_SIDE / maxDim;
        double pixelScale = Math.sqrt(MAX_PIXELS / pixels);
        return Math.min(1.0, Math.min(sideScale, pixelScale));
    }

    private static int computePowerOfTwoSampleSize(int width, int height) {
        double scale = computeTargetScale(width, height);
        int targetW = Math.max(1, (int) Math.round(width * scale));
        int targetH = Math.max(1, (int) Math.round(height * scale));
        int sampleSize = 1;
        while ((width / (sampleSize * 2)) >= targetW && (height / (sampleSize * 2)) >= targetH) {
            sampleSize *= 2;
        }
        return sampleSize;
    }

    private static boolean compressToFile(@NonNull Bitmap bitmap,
                                          @NonNull Bitmap.CompressFormat format,
                                          int quality,
                                          @NonNull File outFile) {
        try (FileOutputStream fos = new FileOutputStream(outFile)) {
            boolean ok = bitmap.compress(format, quality, fos);
            fos.flush();
            return ok && outFile.length() > 0;
        } catch (IOException e) {
            return false;
        }
    }

    @Nullable
    private static File copyToTempFile(@NonNull ContentResolver resolver,
                                       @NonNull Uri uri,
                                       @NonNull File cacheDir,
                                       @NonNull String ext,
                                       @NonNull BooleanSupplier isCancelled) throws IOException {
        File out = File.createTempFile("orig_", ext, cacheDir);
        try (InputStream in = resolver.openInputStream(uri);
             FileOutputStream fos = new FileOutputStream(out)) {
            if (in == null) {
                deleteQuietly(out);
                return null;
            }
            byte[] buffer = new byte[16 * 1024];
            int read;
            while ((read = in.read(buffer)) != -1) {
                if (isCancelled.getAsBoolean()) {
                    deleteQuietly(out);
                    return null;
                }
                fos.write(buffer, 0, read);
            }
            fos.flush();
        } catch (IOException e) {
            deleteQuietly(out);
            throw e;
        }
        return out;
    }

    @NonNull
    private static String extractExtension(@NonNull String name) {
        int dot = name.lastIndexOf('.');
        if (dot > 0 && dot < name.length() - 1) {
            String ext = name.substring(dot);
            if (ext.matches("\\.[a-zA-Z0-9]{1,8}")) {
                return ext;
            }
        }
        return ".tmp";
    }

    @NonNull
    private static String guessImageMime(@NonNull String lowerName) {
        if (lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg")) return "image/jpeg";
        if (lowerName.endsWith(".png")) return "image/png";
        if (lowerName.endsWith(".webp")) return "image/webp";
        if (lowerName.endsWith(".avif")) return "image/avif";
        if (lowerName.endsWith(".bmp")) return "image/bmp";
        if (lowerName.endsWith(".ico")) return "image/x-icon";
        if (lowerName.endsWith(".heic")) return "image/heic";
        if (lowerName.endsWith(".heif")) return "image/heif";
        return "application/octet-stream";
    }

    public static void deleteQuietly(@Nullable File file) {
        if (file != null && file.exists()) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }
}
