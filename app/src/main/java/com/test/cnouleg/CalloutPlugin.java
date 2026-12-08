package com.test.cnouleg;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.text.Layout;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.style.LeadingMarginSpan;
import android.text.style.LineBackgroundSpan;
import android.text.style.LineHeightSpan;
import android.text.style.MetricAffectingSpan;

import androidx.annotation.ColorInt;
import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.core.graphics.ColorUtils;
import androidx.core.graphics.drawable.DrawableCompat;

import org.commonmark.node.AbstractVisitor;
import org.commonmark.node.BlockQuote;
import org.commonmark.node.CustomBlock;
import org.commonmark.node.HardLineBreak;
import org.commonmark.node.Node;
import org.commonmark.node.Paragraph;
import org.commonmark.node.SoftLineBreak;
import org.commonmark.node.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.noties.markwon.AbstractMarkwonPlugin;
import io.noties.markwon.MarkwonVisitor;
import io.noties.markwon.SpannableBuilder;

public class CalloutPlugin extends AbstractMarkwonPlugin {

    private static final Pattern CALLOUT_HEADER_PATTERN =
            Pattern.compile("^[\\s\\u00A0\\u200B]*\\[!([a-zA-Z0-9_-]+)\\]:?(?:[\\s\\u00A0\\u200B]+(.*))?$", Pattern.DOTALL);

    // Palette Obsidian (Light / Dark)
    private static final int COLOR_BLUE_LIGHT   = 0xFF086DDD;
    private static final int COLOR_BLUE_DARK    = 0xFF027AFF;
    private static final int COLOR_CYAN_LIGHT   = 0xFF00BFBC;
    private static final int COLOR_CYAN_DARK    = 0xFF53DFDD;
    private static final int COLOR_GREEN_LIGHT  = 0xFF08B94E;
    private static final int COLOR_GREEN_DARK   = 0xFF44CF6E;
    private static final int COLOR_ORANGE_LIGHT = 0xFFEC7500;
    private static final int COLOR_ORANGE_DARK  = 0xFFE9973F;
    private static final int COLOR_RED_LIGHT    = 0xFFE93147;
    private static final int COLOR_RED_DARK     = 0xFFFB464C;
    private static final int COLOR_PURPLE_LIGHT = 0xFF7852EE;
    private static final int COLOR_PURPLE_DARK  = 0xFFA882FF;
    private static final int COLOR_GRAY         = 0xFF9E9E9E;

    private final Context context;

    public static CalloutPlugin create(@NonNull Context context) {
        return new CalloutPlugin(context);
    }

    private CalloutPlugin(@NonNull Context context) {
        this.context = context;
    }

    @Override
    public void beforeRender(@NonNull Node node) {
        node.accept(new AbstractVisitor() {
            @Override
            public void visit(BlockQuote blockQuote) {
                visitChildren(blockQuote);

                CalloutBlock callout = tryConvertToCallout(blockQuote);
                if (callout != null) {
                    blockQuote.insertBefore(callout);
                    blockQuote.unlink();
                }
            }
        });
    }

    @Override
    public void configureVisitor(@NonNull MarkwonVisitor.Builder builder) {
        builder.on(CalloutBlock.class, (visitor, callout) -> {
            visitor.ensureNewLine();

            int start = visitor.length();
            boolean isNightMode = (context.getResources().getConfiguration().uiMode
                    & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;

            CalloutStyle style = resolveStyle(callout.type, isNightMode);
            SpannableBuilder out = visitor.builder();

            // 1. Titolo del callout (personalizzato oppure stringa localizzata di default)
            int titleStart = visitor.length();
            if (!callout.titleNodes.isEmpty()) {
                for (Node titleNode : callout.titleNodes) {
                    titleNode.accept(visitor);
                }
            } else {
                out.append(context.getString(style.defaultTitleRes));
            }
            int titleEnd = visitor.length();

            out.setSpan(new CalloutTitleSpan(style.accentColor), titleStart, titleEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            out.setSpan(new CalloutIconSpan(context, style.iconRes, style.accentColor), titleStart, titleEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);

            // 2. Corpo del callout (se presente)
            if (callout.getFirstChild() != null) {
                visitor.forceNewLine();
                out.append('\n');
                out.setSpan(new SpacerLineSpan((int) (4 * context.getResources().getDisplayMetrics().density)),
                        out.length() - 1, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);

                visitor.visitChildren(callout);
            }

            int end = visitor.length();
            if (end > start) {
                out.setSpan(new CalloutContainerSpan(context, style.accentColor),
                        start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }

            // Aggiunge la spaziatura standard di fine blocco prima del contenuto successivo
            visitor.blockEnd(callout);
        });
    }

    @Nullable
    private CalloutBlock tryConvertToCallout(@NonNull BlockQuote blockQuote) {
        Node firstChild = blockQuote.getFirstChild();
        if (!(firstChild instanceof Paragraph)) {
            return null;
        }

        Paragraph firstParagraph = (Paragraph) firstChild;
        Node firstInline = firstParagraph.getFirstChild();
        if (!(firstInline instanceof Text)) {
            return null;
        }

        // Unisce eventuali nodi Text adiacenti iniziali (es. "[", "!", "important]")
        List<Text> leadingTextNodes = new ArrayList<>();
        StringBuilder leadingTextBuilder = new StringBuilder();
        Node scan = firstInline;
        while (scan instanceof Text) {
            Text t = (Text) scan;
            leadingTextNodes.add(t);
            if (t.getLiteral() != null) {
                leadingTextBuilder.append(t.getLiteral());
            }
            scan = scan.getNext();
        }

        String headerCandidate = leadingTextBuilder.toString().replace('\u00A0', ' ');
        Matcher matcher = CALLOUT_HEADER_PATTERN.matcher(headerCandidate);
        if (!matcher.matches()) {
            return null;
        }

        String rawType = matcher.group(1);
        String remainingFirstText = matcher.group(2);
        String normalizedType = rawType != null ? rawType.toUpperCase(Locale.ROOT) : "NOTE";

        CalloutBlock callout = new CalloutBlock(normalizedType);

        // Rimuove i nodi Text consumati dall'intestazione [!TIPO]
        for (Text t : leadingTextNodes) {
            t.unlink();
        }

        if (remainingFirstText != null && !remainingFirstText.trim().isEmpty()) {
            callout.titleNodes.add(new Text(remainingFirstText));
        }

        // Sposta eventuali altri nodi inline della prima riga (es. corsivo/codice nel titolo)
        Node cursor = scan;
        while (cursor != null) {
            Node next = cursor.getNext();
            if (cursor instanceof SoftLineBreak || cursor instanceof HardLineBreak) {
                cursor.unlink();
                break;
            }
            cursor.unlink();
            callout.titleNodes.add(cursor);
            cursor = next;
        }

        if (firstParagraph.getFirstChild() == null) {
            firstParagraph.unlink();
        }

        // Sposta tutti i blocchi rimanenti dentro il CalloutBlock
        Node blockChild = blockQuote.getFirstChild();
        while (blockChild != null) {
            Node nextBlock = blockChild.getNext();
            blockChild.unlink();
            callout.appendChild(blockChild);
            blockChild = nextBlock;
        }

        return callout;
    }

    @NonNull
    private CalloutStyle resolveStyle(@NonNull String type, boolean isNightMode) {
        int blue   = isNightMode ? COLOR_BLUE_DARK   : COLOR_BLUE_LIGHT;
        int cyan   = isNightMode ? COLOR_CYAN_DARK   : COLOR_CYAN_LIGHT;
        int green  = isNightMode ? COLOR_GREEN_DARK  : COLOR_GREEN_LIGHT;
        int orange = isNightMode ? COLOR_ORANGE_DARK : COLOR_ORANGE_LIGHT;
        int red    = isNightMode ? COLOR_RED_DARK    : COLOR_RED_LIGHT;
        int purple = isNightMode ? COLOR_PURPLE_DARK : COLOR_PURPLE_LIGHT;

        switch (type) {
            case "NOTE":
                return new CalloutStyle(R.string.callout_note, blue, R.drawable.edit_24px);
            case "INFO":
                return new CalloutStyle(R.string.callout_info, blue, R.drawable.info_24px);
            case "TODO":
                return new CalloutStyle(R.string.callout_todo, blue, R.drawable.check_circle);

            case "ABSTRACT":
            case "SUMMARY":
            case "TLDR":
                return new CalloutStyle(R.string.callout_abstract, cyan, R.drawable.assignment);
            case "TIP":
            case "HINT":
                return new CalloutStyle(R.string.callout_tip, cyan, R.drawable.local_fire_department);
            case "IMPORTANT":
                return new CalloutStyle(R.string.callout_important, cyan, R.drawable.local_fire_department);

            case "SUCCESS":
            case "CHECK":
            case "DONE":
                return new CalloutStyle(R.string.callout_success, green, R.drawable.check);

            case "QUESTION":
            case "HELP":
            case "FAQ":
                return new CalloutStyle(R.string.callout_question, orange, R.drawable.help);
            case "WARNING":
            case "CAUTION":
            case "ATTENTION":
                return new CalloutStyle(R.string.callout_warning, orange, R.drawable.warning);

            case "FAILURE":
            case "FAIL":
            case "MISSING":
                return new CalloutStyle(R.string.callout_failure, red, R.drawable.close_24px);
            case "DANGER":
            case "ERROR":
                return new CalloutStyle(R.string.callout_danger, red, R.drawable.bolt);
            case "BUG":
                return new CalloutStyle(R.string.callout_bug, red, R.drawable.bug_report);

            case "EXAMPLE":
                return new CalloutStyle(R.string.callout_example, purple, R.drawable.format_list_bulleted_24px);

            case "QUOTE":
            case "CITE":
                return new CalloutStyle(R.string.callout_quote, COLOR_GRAY, R.drawable.format_quote_24px);

            default:
                return new CalloutStyle(R.string.callout_note, blue, R.drawable.info_24px);
        }
    }

    private static class CalloutBlock extends CustomBlock {
        final String type;
        final List<Node> titleNodes = new ArrayList<>();

        CalloutBlock(@NonNull String type) {
            this.type = type;
        }
    }

    private static class CalloutStyle {
        @StringRes final int defaultTitleRes;
        @ColorInt final int accentColor;
        @DrawableRes final int iconRes;

        CalloutStyle(@StringRes int defaultTitleRes, @ColorInt int accentColor, @DrawableRes int iconRes) {
            this.defaultTitleRes = defaultTitleRes;
            this.accentColor = accentColor;
            this.iconRes = iconRes;
        }
    }

    private static class CalloutTitleSpan extends MetricAffectingSpan {
        @ColorInt private final int color;

        CalloutTitleSpan(@ColorInt int color) {
            this.color = color;
        }

        @Override
        public void updateMeasureState(@NonNull TextPaint tp) {
            tp.setTypeface(Typeface.create(tp.getTypeface(), Typeface.BOLD));
        }

        @Override
        public void updateDrawState(@NonNull TextPaint tp) {
            tp.setTypeface(Typeface.create(tp.getTypeface(), Typeface.BOLD));
            tp.setColor(color);
        }
    }

    private static class CalloutIconSpan implements LeadingMarginSpan {
        @Nullable private final Drawable icon;
        private final int iconSizePx;
        private final int iconGapPx;

        CalloutIconSpan(@NonNull Context context, @DrawableRes int iconRes, @ColorInt int tintColor) {
            float density = context.getResources().getDisplayMetrics().density;
            this.iconSizePx = (int) (18 * density);
            this.iconGapPx = (int) (6 * density);

            Drawable raw = AppCompatResources.getDrawable(context, iconRes);
            if (raw != null) {
                Drawable wrapped = DrawableCompat.wrap(raw.mutate());
                DrawableCompat.setTint(wrapped, tintColor);
                wrapped.setBounds(0, 0, iconSizePx, iconSizePx);
                this.icon = wrapped;
            } else {
                this.icon = null;
            }
        }

        @Override
        public int getLeadingMargin(boolean first) {
            return (first && icon != null) ? (iconSizePx + iconGapPx) : 0;
        }

        @Override
        public void drawLeadingMargin(@NonNull Canvas c, @NonNull Paint p, int x, int dir,
                                      int top, int baseline, int bottom,
                                      @NonNull CharSequence text, int start, int end,
                                      boolean first, @NonNull Layout layout) {
            if (!first || icon == null) return;

            Paint.FontMetricsInt fm = p.getFontMetricsInt();
            int textCenterY = baseline + (fm.ascent + fm.descent) / 2;
            int iconTop = textCenterY - iconSizePx / 2;
            int iconLeft = dir > 0 ? x : (x - iconSizePx);

            c.save();
            c.translate(iconLeft, iconTop);
            icon.draw(c);
            c.restore();
        }
    }

    private static class SpacerLineSpan implements LineHeightSpan {
        private final int heightPx;

        SpacerLineSpan(int heightPx) {
            this.heightPx = heightPx;
        }

        @Override
        public void chooseHeight(@NonNull CharSequence text, int start, int end,
                                 int spanstartv, int v, @NonNull Paint.FontMetricsInt fm) {
            fm.ascent = -heightPx;
            fm.top = -heightPx;
            fm.descent = 0;
            fm.bottom = 0;
        }
    }

    private static class CalloutContainerSpan implements LeadingMarginSpan, LineBackgroundSpan, LineHeightSpan {
        private final int paddingStartPx;
        private final int paddingVerticalPx;
        private final int stripeWidthPx;
        private final float cornerRadiusPx;
        private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stripePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final Path clipPath = new Path();

        CalloutContainerSpan(@NonNull Context context, @ColorInt int accentColor) {
            float density = context.getResources().getDisplayMetrics().density;
            this.paddingStartPx = (int) (16 * density);
            this.paddingVerticalPx = (int) (10 * density);
            this.stripeWidthPx = (int) (4 * density);
            this.cornerRadiusPx = 12 * density;

            bgPaint.setStyle(Paint.Style.FILL);
            bgPaint.setColor(ColorUtils.setAlphaComponent(accentColor, 26));

            stripePaint.setStyle(Paint.Style.FILL);
            stripePaint.setColor(accentColor);
        }

        @Override
        public int getLeadingMargin(boolean first) {
            return paddingStartPx;
        }

        @Override
        public void drawLeadingMargin(@NonNull Canvas c, @NonNull Paint p, int x, int dir,
                                      int top, int baseline, int bottom,
                                      @NonNull CharSequence text, int start, int end,
                                      boolean first, @NonNull Layout layout) {
        }

        @Override
        public void chooseHeight(@NonNull CharSequence text, int start, int end,
                                 int spanstartv, int v, @NonNull Paint.FontMetricsInt fm) {
            if (!(text instanceof Spanned)) return;
            Spanned spanned = (Spanned) text;
            int spanStart = spanned.getSpanStart(this);
            int spanEnd = spanned.getSpanEnd(this);

            if (start <= spanStart) {
                fm.ascent -= paddingVerticalPx;
                fm.top -= paddingVerticalPx;
            }
            if (end >= spanEnd) {
                fm.descent += paddingVerticalPx;
                fm.bottom += paddingVerticalPx;
            }
        }

        @Override
        public void drawBackground(@NonNull Canvas canvas, @NonNull Paint paint,
                                   int left, int right, int top, int baseline, int bottom,
                                   @NonNull CharSequence text, int start, int end, int lineNumber) {
            if (!(text instanceof Spanned)) return;
            Spanned spanned = (Spanned) text;
            int spanStart = spanned.getSpanStart(this);
            int spanEnd = spanned.getSpanEnd(this);

            boolean isFirstLine = start <= spanStart;
            boolean isLastLine = end >= spanEnd;

            float topRadius = isFirstLine ? cornerRadiusPx : 0f;
            float bottomRadius = isLastLine ? cornerRadiusPx : 0f;
            float[] radii = new float[]{
                    topRadius, topRadius,
                    topRadius, topRadius,
                    bottomRadius, bottomRadius,
                    bottomRadius, bottomRadius
            };

            rect.set(left, top, right, bottom);
            clipPath.reset();
            clipPath.addRoundRect(rect, radii, Path.Direction.CW);

            canvas.save();
            canvas.clipPath(clipPath);
            canvas.drawRect(rect, bgPaint);
            canvas.drawRect(left, top, left + stripeWidthPx, bottom, stripePaint);
            canvas.restore();
        }
    }
}