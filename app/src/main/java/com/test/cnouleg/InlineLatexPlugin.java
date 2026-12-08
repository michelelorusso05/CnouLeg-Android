package com.test.cnouleg;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.Spanned;
import android.text.style.ReplacementSpan;
import android.util.LruCache;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.commonmark.node.CustomNode;
import org.commonmark.node.Node;
import org.scilab.forge.jlatexmath.TeXConstants;
import org.scilab.forge.jlatexmath.TeXFormula;
import org.scilab.forge.jlatexmath.TeXIcon;

import java.util.regex.Pattern;

import io.noties.markwon.AbstractMarkwonPlugin;
import io.noties.markwon.MarkwonVisitor;
import io.noties.markwon.inlineparser.InlineProcessor;
import io.noties.markwon.inlineparser.MarkwonInlineParserPlugin;
import ru.noties.jlatexmath.awt.Color;
import ru.noties.jlatexmath.awt.AndroidGraphics2D;
import ru.noties.jlatexmath.awt.Insets;

public class InlineLatexPlugin extends AbstractMarkwonPlugin {

    private static final Pattern INLINE_DOLLAR_PATTERN = Pattern.compile("\\$\\$([^$\\n]+?)\\$\\$");
    private final LruCache<String, TeXIcon> iconCache = new LruCache<>(64);

    @NonNull
    public static InlineLatexPlugin create() {
        return new InlineLatexPlugin();
    }

    private InlineLatexPlugin() {
    }

    @Override
    public void configure(@NonNull Registry registry) {
        registry.require(MarkwonInlineParserPlugin.class, plugin ->
                plugin.factoryBuilder().addInlineProcessor(new InlineLatexProcessor())
        );
    }

    @Override
    public void configureVisitor(@NonNull MarkwonVisitor.Builder builder) {
        builder.on(InlineLatexNode.class, (visitor, node) -> {
            int start = visitor.length();
            visitor.builder().append('\uFFFC');
            int end = visitor.length();
            visitor.builder().setSpan(
                    new BaselineTeXSpan(node.latex, iconCache),
                    start,
                    end,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            );
        });
    }

    private static class InlineLatexNode extends CustomNode {
        final String latex;

        InlineLatexNode(@NonNull String latex) {
            this.latex = latex;
        }
    }

    private static class InlineLatexProcessor extends InlineProcessor {
        @Override
        public char specialCharacter() {
            return '$';
        }

        @Nullable
        @Override
        protected Node parse() {
            String matched = match(INLINE_DOLLAR_PATTERN);
            if (matched == null) {
                return null;
            }
            String rawLatex = matched.substring(2, matched.length() - 2).trim();
            if (rawLatex.isEmpty()) {
                return null;
            }
            return new InlineLatexNode(LatexPreprocessor.fixOmega(rawLatex));
        }
    }

    private static class BaselineTeXSpan extends ReplacementSpan {
        private final String latex;
        private final LruCache<String, TeXIcon> cache;
        private final AndroidGraphics2D graphics2D = new AndroidGraphics2D();

        BaselineTeXSpan(@NonNull String latex, @NonNull LruCache<String, TeXIcon> cache) {
            this.latex = latex;
            this.cache = cache;
        }

        @Nullable
        private TeXIcon getOrCreateIcon(float textSizePx) {
            String key = Math.round(textSizePx * 10f) + ":" + latex;
            TeXIcon cached = cache.get(key);
            if (cached != null) {
                return cached;
            }
            try {
                TeXFormula formula = new TeXFormula(latex);
                TeXIcon icon = formula.new TeXIconBuilder()
                        .setStyle(TeXConstants.STYLE_TEXT)
                        .setSize(textSizePx)
                        .build();
                icon.setInsets(new Insets(0, 0, 0, 0));
                cache.put(key, icon);
                return icon;
            } catch (Exception ignored) {
                return null;
            }
        }

        @Override
        public int getSize(@NonNull Paint paint, CharSequence text, int start, int end,
                           @Nullable Paint.FontMetricsInt fm) {
            TeXIcon icon = getOrCreateIcon(paint.getTextSize());
            if (icon == null) {
                return Math.round(paint.measureText(latex));
            }

            int height = icon.getIconHeight();
            int depth = icon.getIconDepth();
            int ascent = height - depth;

            if (fm != null) {
                if (-ascent < fm.ascent) {
                    fm.ascent = -ascent;
                }
                if (-ascent < fm.top) {
                    fm.top = -ascent;
                }
                if (depth > fm.descent) {
                    fm.descent = depth;
                }
                if (depth > fm.bottom) {
                    fm.bottom = depth;
                }
            }

            return icon.getIconWidth();
        }

        @Override
        public void draw(@NonNull Canvas canvas, CharSequence text, int start, int end,
                         float x, int top, int y, int bottom, @NonNull Paint paint) {
            TeXIcon icon = getOrCreateIcon(paint.getTextSize());
            if (icon == null) {
                canvas.drawText(latex, x, y, paint);
                return;
            }

            int ascent = icon.getIconHeight() - icon.getIconDepth();
            float drawY = y - ascent;

            icon.setForeground(new Color(paint.getColor()));

            graphics2D.setCanvas(canvas);
            canvas.save();
            canvas.translate(x, drawY);
            icon.paintIcon(null, graphics2D, 0, 0);
            canvas.restore();
        }
    }
}