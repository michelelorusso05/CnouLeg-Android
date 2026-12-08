package com.test.cnouleg;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.annotation.NonNull;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MermaidRenderer {

    public interface Callback {
        void onMarkdownReady(@NonNull String processedMarkdown);
    }

    private static final Pattern MERMAID_PATTERN =
            Pattern.compile("(?m)^```mermaid\\s*\\R([\\s\\S]*?)^```\\s*$");

    private static class PendingBlock {
        final String fullMatch;
        final String code;
        final File targetFile;

        PendingBlock(String fullMatch, String code, File targetFile) {
            this.fullMatch = fullMatch;
            this.code = code;
            this.targetFile = targetFile;
        }
    }

    public static void renderDiagrams(
            @NonNull Activity activity,
            @NonNull String markdown,
            boolean isNightMode,
            @NonNull Callback callback
    ) {
        Matcher matcher = MERMAID_PATTERN.matcher(markdown);
        if (!matcher.find()) {
            // Nessun blocco mermaid: esce subito senza creare WebView
            callback.onMarkdownReady(markdown);
            return;
        }

        String theme = isNightMode ? "dark" : "default";
        File cacheDir = new File(activity.getCacheDir(), "mermaid");
        if (!cacheDir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            cacheDir.mkdirs();
        }

        matcher.reset();
        String workingMarkdown = markdown;
        List<PendingBlock> toRender = new ArrayList<>();

        while (matcher.find()) {
            String fullMatch = matcher.group(0);
            String code = matcher.group(1) != null ? matcher.group(1).trim() : "";
            String hash = sha256("v2:" + theme + ":" + code);
            File pngFile = new File(cacheDir, hash + ".png");

            if (pngFile.exists() && pngFile.length() > 0) {
                workingMarkdown = workingMarkdown.replace(
                        fullMatch,
                        "![Mermaid Diagram](" + pngFile.toURI() + ")"
                );
            } else {
                toRender.add(new PendingBlock(fullMatch, code, pngFile));
            }
        }

        if (toRender.isEmpty()) {
            // Tutti i diagrammi erano già in cache su disco
            callback.onMarkdownReady(workingMarkdown);
            return;
        }

        renderQueueOffscreen(activity, workingMarkdown, toRender, theme, callback);
    }

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    private static void renderQueueOffscreen(
            @NonNull Activity activity,
            @NonNull String initialMarkdown,
            @NonNull List<PendingBlock> queue,
            @NonNull String theme,
            @NonNull Callback callback
    ) {
        Handler mainHandler = new Handler(Looper.getMainLooper());
        ViewGroup rootView = activity.findViewById(android.R.id.content);

        WebView webView = new WebView(activity);
        webView.setVisibility(View.INVISIBLE);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setAllowFileAccess(true);

        // Aggiunge temporaneamente 1x1px al layout per garantire l'esecuzione grafica
        rootView.addView(webView, new ViewGroup.LayoutParams(900, 1));

        final String[] resultMarkdown = {initialMarkdown};
        final int[] currentIndex = {0};
        final float scale = Math.max(2.0f, activity.getResources().getDisplayMetrics().density);

        Runnable processNext = () -> {
            if (activity.isFinishing() || activity.isDestroyed()) {
                if (webView.getParent() != null) {
                    rootView.removeView(webView);
                }
                webView.destroy();
                return;
            }

            if (currentIndex[0] >= queue.size()) {
                rootView.removeView(webView);
                webView.destroy();
                callback.onMarkdownReady(resultMarkdown[0]);
                return;
            }

            PendingBlock item = queue.get(currentIndex[0]);
            String b64 = Base64.encodeToString(
                    item.code.getBytes(StandardCharsets.UTF_8),
                    Base64.NO_WRAP
            );
            String js = "renderMermaid(" + currentIndex[0] + ", '" + b64 + "', '" + theme + "', " + scale + ");";
            webView.evaluateJavascript(js, null);
        };

        webView.addJavascriptInterface(new Object() {
            @JavascriptInterface
            public void onRendered(int index, String pngBase64) {
                PendingBlock item = queue.get(index);
                try {
                    byte[] bytes = Base64.decode(pngBase64, Base64.DEFAULT);
                    try (FileOutputStream fos = new FileOutputStream(item.targetFile)) {
                        fos.write(bytes);
                    }
                    resultMarkdown[0] = resultMarkdown[0].replace(
                            item.fullMatch,
                            "![Mermaid Diagram](" + item.targetFile.toURI() + ")"
                    );
                } catch (Exception ignored) {
                }
                currentIndex[0]++;
                mainHandler.post(processNext);
            }

            @JavascriptInterface
            public void onError(int index, String error) {
                // In caso di sintassi Mermaid errata, lascia il blocco originale invariato
                currentIndex[0]++;
                mainHandler.post(processNext);
            }
        }, "AndroidBridge");

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                mainHandler.post(processNext);
            }
        });

        webView.loadUrl("file:///android_asset/mermaid_renderer.html");
    }

    private static String sha256(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte b : hash) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (Exception e) {
            return String.valueOf(input.hashCode());
        }
    }

    public static String applyCachedDiagrams(
            @NonNull Context context,
            @NonNull String markdown,
            boolean isNightMode
    ) {
        Matcher matcher = MERMAID_PATTERN.matcher(markdown);
        if (!matcher.find()) return markdown;

        String theme = isNightMode ? "dark" : "default";
        File cacheDir = new File(context.getCacheDir(), "mermaid");
        matcher.reset();

        String workingMarkdown = markdown;
        while (matcher.find()) {
            String fullMatch = matcher.group(0);
            String code = matcher.group(1) != null ? matcher.group(1).trim() : "";
            String hash = sha256("v2:" + theme + ":" + code);
            File pngFile = new File(cacheDir, hash + ".png");

            if (pngFile.exists() && pngFile.length() > 0) {
                workingMarkdown = workingMarkdown.replace(
                        fullMatch,
                        "![Mermaid Diagram](" + pngFile.toURI() + ")"
                );
            }
        }
        return workingMarkdown;
    }

    public static boolean hasUncachedDiagrams(
            @NonNull Context context,
            @NonNull String markdown,
            boolean isNightMode
    ) {
        Matcher matcher = MERMAID_PATTERN.matcher(markdown);
        if (!matcher.find()) return false;

        String theme = isNightMode ? "dark" : "default";
        File cacheDir = new File(context.getCacheDir(), "mermaid");
        matcher.reset();

        while (matcher.find()) {
            String code = matcher.group(1) != null ? matcher.group(1).trim() : "";
            String hash = sha256("v2:" + theme + ":" + code);
            File pngFile = new File(cacheDir, hash + ".png");
            if (!pngFile.exists() || pngFile.length() == 0) {
                return true;
            }
        }
        return false;
    }
}
