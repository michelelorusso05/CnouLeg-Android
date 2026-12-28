package com.test.cnouleg;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import android.util.DisplayMetrics;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.annotation.NonNull;

import com.google.android.material.color.MaterialColors;
import com.test.cnouleg.api.Content;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MermaidRenderer {

    public interface Callback {
        /** Chiamato con complete=false (segnaposto) e poi con complete=true. */
        void onMarkdownReady(@NonNull String processedMarkdown, boolean complete);
    }

    private static final Pattern MERMAID_PATTERN =
            Pattern.compile("(?m)^```mermaid\\s*\\R([\\s\\S]*?)^```[ \\t]*$");

    private static final int MAX_PIXELS_PER_DIAGRAM = 2_500_000; // ~10 MB in ARGB_8888
    private static final int MIN_PIXELS_PER_DIAGRAM = 250_000;
    private static final long TIMEOUT_MS = 20_000;

    private static class Block {
        int start, end;
        String code, hash;
        File png, svg;

        boolean isCached() {
            return png.length() > 0 && svg.length() > 0;
        }
    }

    public static File cacheDir(@NonNull Context context) {
        File dir = new File(context.getCacheDir(), "mermaid");
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        return dir;
    }

    /** Budget di pixel per diagramma: in totale al massimo circa 1/8 dell'heap. */
    private static int pixelBudget(int diagramCount) {
        long total = Runtime.getRuntime().maxMemory() / 8 / 4;
        long each = total / Math.max(1, diagramCount);
        return (int) Math.max(MIN_PIXELS_PER_DIAGRAM, Math.min(MAX_PIXELS_PER_DIAGRAM, each));
    }

    /** Colore primario del tema (dynamic color incluso): serve il Context dell'Activity. */
    private static String primaryHex(Context context) {
        int color = MaterialColors.getColor(
                context, androidx.appcompat.R.attr.colorPrimary, 0xFF9370DB);
        return String.format("#%06X", color & 0xFFFFFF);
    }

    private static List<Block> parse(Context context, String markdown, boolean night) {
        List<Block> blocks = new ArrayList<>();
        Matcher m = MERMAID_PATTERN.matcher(markdown);
        while (m.find()) {
            Block b = new Block();
            b.start = m.start();
            b.end = m.end();
            b.code = m.group(1) != null ? m.group(1).trim() : "";
            blocks.add(b);
        }
        int width = context.getResources().getDisplayMetrics().widthPixels;
        int budget = pixelBudget(blocks.size());
        File dir = cacheDir(context);
        for (Block b : blocks) {
            b.hash = sha256("v6:" + primaryHex(context) + ":" + night + ":" + width + ":" + budget + ":" + b.code);
            b.png = new File(dir, b.hash + ".png");
            b.svg = new File(dir, b.hash + ".svg");
        }
        return blocks;
    }

    private static String compose(Context context, String markdown, List<Block> blocks, boolean pending) {
        StringBuilder out = new StringBuilder();
        int last = 0;
        for (Block b : blocks) {
            out.append(markdown, last, b.start);
            if (b.isCached()) {
                out.append("[![Mermaid Diagram](").append(b.png.toURI())
                        .append(")](mermaid:").append(b.hash).append(")");
            } else if (pending) {
                out.append(context.getString(R.string.loading_mermaid));
            } else {
                out.append(markdown, b.start, b.end); // errore: resta il codice originale
            }
            last = b.end;
        }
        out.append(markdown.substring(last));
        return out.toString();
    }

    /** Restituisce un Runnable che annulla il rendering (da usare sul main thread). */
    @NonNull
    public static Runnable renderDiagrams(
            @NonNull Activity activity,
            @NonNull String markdown,
            boolean isNightMode,
            @NonNull Callback callback
    ) {
        List<Block> blocks = parse(activity, markdown, isNightMode);
        List<Block> queue = new ArrayList<>();
        for (Block b : blocks) {
            if (!b.isCached()) queue.add(b);
        }
        if (queue.isEmpty()) {
            callback.onMarkdownReady(compose(activity, markdown, blocks, false), true);
            return () -> {};
        }

        // Il testo è leggibile subito, senza aspettare i diagrammi
        callback.onMarkdownReady(compose(activity, markdown, blocks, true), false);

        Job job = new Job(activity, queue, isNightMode, pixelBudget(blocks.size()),
                () -> callback.onMarkdownReady(compose(activity, markdown, blocks, false), true));
        job.start();
        return job::release;
    }

    private static class Job {
        private final Handler handler = new Handler(Looper.getMainLooper());
        private final Activity activity;
        private final List<Block> queue;
        private final boolean night;
        private final Runnable onDone;
        private final Runnable timeout = () -> advance(-1);
        private WebView webView;
        private final int budget;
        private int index = 0;
        private int requestId = 0;
        private boolean pageLoaded = false;

        Job(Activity activity, List<Block> queue, boolean night, int budget, Runnable onDone) {
            this.budget = budget;
            this.activity = activity;
            this.queue = queue;
            this.night = night;
            this.onDone = onDone;
        }

        @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
        void start() {
            webView = new WebView(activity);
            webView.setVisibility(View.INVISIBLE);
            webView.getSettings().setJavaScriptEnabled(true);
            webView.getSettings().setAllowFileAccess(true);
            webView.addJavascriptInterface(this, "AndroidBridge");
            webView.setWebViewClient(new WebViewClient() {
                @Override
                public void onPageFinished(WebView view, String url) {
                    if (!pageLoaded) {
                        pageLoaded = true;
                        renderNext();
                    }
                }

                @Override
                public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                    finish(); // evita che il crash della WebView chiuda l'app
                    return true;
                }
            });
            ViewGroup root = activity.findViewById(android.R.id.content);
            root.addView(webView, new ViewGroup.LayoutParams(900, 1));
            handler.postDelayed(timeout, TIMEOUT_MS);
            webView.loadUrl("file:///android_asset/mermaid_renderer.html");
        }

        private void renderNext() {
            handler.removeCallbacks(timeout);
            if (webView == null) return;
            if (activity.isFinishing() || activity.isDestroyed()) {
                release();
                return;
            }
            if (index >= queue.size()) {
                finish();
                return;
            }
            Block b = queue.get(index);
            if (b.isCached()) { // blocco duplicato, già generato
                index++;
                renderNext();
                return;
            }
            DisplayMetrics dm = activity.getResources().getDisplayMetrics();
            String b64 = Base64.encodeToString(
                    b.code.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
            handler.postDelayed(timeout, TIMEOUT_MS);
            webView.evaluateJavascript("renderMermaid(" + (++requestId) + ",'" + b64 + "','"
                    + (night ? "dark" : "default") + "'," + dm.widthPixels + ","
                    + dm.density + "," + budget + ",'" + primaryHex(activity) + "');", null);
        }

        private void advance(int id) {
            if (webView == null || (id != -1 && id != requestId)) return; // risposta vecchia
            if (id == -1) requestId++; // timeout: ignora eventuali risposte tardive
            index++;
            renderNext();
        }

        // I metodi del bridge girano su un thread in background
        @JavascriptInterface
        public void onRendered(int id, String pngBase64, String svg) {
            handler.post(() -> {
                if (webView == null || id != requestId) return;
                Block b = queue.get(index);
                try {
                    write(b.svg, svg.getBytes(StandardCharsets.UTF_8));
                    write(b.png, Base64.decode(pngBase64, Base64.DEFAULT));
                } catch (IOException | IllegalArgumentException e) {
                    android.util.Log.e("MERMAID", "salvataggio fallito", e);
                }
                advance(id);
            });
        }

        @JavascriptInterface
        public void onError(int id, String error) {
            handler.post(() -> {
                android.util.Log.w("MERMAID", error);
                advance(id);
            });
        }

        private void finish() {
            if (webView == null) return;
            release();
            if (!activity.isFinishing() && !activity.isDestroyed()) onDone.run();
        }

        void release() {
            handler.removeCallbacksAndMessages(null);
            if (webView == null) return;
            if (webView.getParent() != null) ((ViewGroup) webView.getParent()).removeView(webView);
            webView.destroy();
            webView = null;
        }
    }

    private static void write(File target, byte[] bytes) throws IOException {
        File tmp = new File(target.getPath() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            out.write(bytes);
        }
        if (!tmp.renameTo(target)) throw new IOException("rename fallito: " + target);
    }

    private static String sha256(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            StringBuilder hex = new StringBuilder();
            for (byte b : digest.digest(input.getBytes(StandardCharsets.UTF_8))) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (Exception e) {
            return String.valueOf(input.hashCode());
        }
    }

    public static String applyCachedDiagrams(
            @NonNull Context context, @NonNull String markdown, boolean isNightMode) {
        return compose(context, markdown, parse(context, markdown, isNightMode), false);
    }

    public static boolean hasUncachedDiagrams(
            @NonNull Context context, @NonNull String markdown, boolean isNightMode) {
        for (Block b : parse(context, markdown, isNightMode)) {
            if (!b.isCached()) return true;
        }
        return false;
    }
}
