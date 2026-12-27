package com.test.cnouleg;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class LatexPreprocessor {

    private static final Pattern CODE =
            Pattern.compile("(?s)(```.*?```|`[^`\\n]*`)");

    private static final Pattern INLINE_MATH =
            Pattern.compile("(?<![\\$\\\\])\\$(?!\\$)([^\\$\\n]+?)(?<!\\\\)\\$(?!\\$)");

    // Gruppo 1: $$...$$ (anche su più righe); Gruppo 2: $...$ (stessa riga)
    private static final Pattern MATH = Pattern.compile(
            "\\$\\$([^$]+?)\\$\\$"
                    + "|(?<![$\\\\])\\$(?!\\$)(?!\\s)([^$\\n]+?)(?<![\\s\\\\])\\$(?!\\$)"
    );

    private static final Pattern UNESCAPED_DOUBLE_DOLLAR = Pattern.compile("(?<!\\\\)\\$\\$");
    private static final Pattern UNESCAPED_SINGLE_DOLLAR = Pattern.compile("(?<!\\\\)\\$(?!\\$)");
    private static final Pattern UNESCAPED_PIPE = Pattern.compile("(?<!\\\\)\\|");
    private static final Pattern PANDOC_MULTILINE_GROUPS = Pattern.compile("\\}\\s*\\R\\s*\\{");

    // Uno o più marcatori di citazione/callout a inizio riga
    private static final Pattern QUOTE_PREFIX = Pattern.compile("(?:[ \\t]{0,3}>[ \\t]?)+");

    static String fixOmega(String formula) {
        return formula
                .replace("\\Omega", "\\text{\u2126}")
                .replace("\u2126", "\\text{\u2126}");
    }

    static String normalizeInlineMath(String md) {
        if (md == null || md.isEmpty()) return "";

        Matcher code = CODE.matcher(md);
        StringBuilder out = new StringBuilder();
        int last = 0;

        while (code.find()) {
            String textChunk = normalizeTables(md.substring(last, code.start()));
            out.append(INLINE_MATH.matcher(textChunk).replaceAll("\\$\\$$1\\$\\$"));
            out.append(code.group());
            last = code.end();
        }

        String tailChunk = normalizeTables(md.substring(last));
        out.append(INLINE_MATH.matcher(tailChunk).replaceAll("\\$\\$$1\\$\\$"));
        return out.toString();
    }

    static String preprocess(String md) {
        if (md == null || md.isEmpty()) return "";

        Matcher code = CODE.matcher(md);
        StringBuilder out = new StringBuilder();
        int last = 0;

        while (code.find()) {
            out.append(processText(md.substring(last, code.start())));
            out.append(code.group());
            last = code.end();
        }

        out.append(processText(md.substring(last)));
        return out.toString();
    }

    private static String processText(String text) {
        String normalizedText = normalizeTables(text);
        Matcher m = MATH.matcher(normalizedText);
        StringBuffer sb = new StringBuffer();

        while (m.find()) {
            boolean isDoubleDollar = m.group(1) != null;
            String rawFormula = isDoubleDollar ? m.group(1) : m.group(2);
            String formula = fixOmega(rawFormula);

            if (isInsideTableRow(normalizedText, m.start())) {
                String singleLine = formula.replaceAll("\\R+", " ").trim();
                String escapedPipes = UNESCAPED_PIPE.matcher(singleLine).replaceAll("\\\\|");
                m.appendReplacement(sb, Matcher.quoteReplacement("$$" + escapedPipes + "$$"));
            } else if (isDoubleDollar && formula.contains("\n")) {
                String quote = quotePrefix(normalizedText, m.start());
                String block = "$$\n" + formatMultilineBlock(stripQuote(formula, quote).trim()) + "\n$$";
                if (!quote.isEmpty()) {
                    // Ogni riga deve restare dentro il callout
                    block = block.replace("\n", "\n" + quote);
                }
                int contentStart = normalizedText.lastIndexOf('\n', m.start()) + 1 + quote.length();
                String prefix = needsLeadingNewline(normalizedText.substring(contentStart, m.start()))
                        ? "\n" + quote : "";
                String suffix = needsTrailingNewline(normalizedText, m.end()) ? "\n" + quote : "";
                m.appendReplacement(sb, Matcher.quoteReplacement(prefix + block + suffix));
            } else {
                m.appendReplacement(sb, Matcher.quoteReplacement("$$" + formula + "$$"));
            }
        }

        m.appendTail(sb);
        return sb.toString();
    }

    /**
     * 1. Ricongiunge su una sola riga le righe di tabella spezzate da formule LaTeX multiriga.
     * 2. Rimuove le intestazioni vuote generate da Pandoc (|  |  | seguite da |:--:|:--:|),
     *    promuovendo la prima riga dati a vera intestazione GFM.
     */
    private static String normalizeTables(String text) {
        String[] rawLines = text.split("\\R", -1);
        List<String> mergedLines = new ArrayList<>(rawLines.length);

        int i = 0;
        while (i < rawLines.length) {
            String line = rawLines[i];
            if (isTableLine(line) && hasUnclosedMath(line)) {
                StringBuilder merged = new StringBuilder(line);
                int joinedLines = 0;
                while (i + 1 < rawLines.length && hasUnclosedMath(merged.toString()) && joinedLines < 15) {
                    i++;
                    joinedLines++;
                    merged.append(' ').append(rawLines[i].trim());
                }
                mergedLines.add(merged.toString());
            } else {
                mergedLines.add(line);
            }
            i++;
        }

        List<String> finalLines = new ArrayList<>(mergedLines.size());
        int j = 0;
        while (j < mergedLines.size()) {
            if (j + 2 < mergedLines.size()
                    && isEmptyTableHeaderRow(mergedLines.get(j))
                    && isTableDelimiterRow(mergedLines.get(j + 1))
                    && isTableLine(mergedLines.get(j + 2))
                    && !isTableDelimiterRow(mergedLines.get(j + 2))
                    && !isEmptyTableHeaderRow(mergedLines.get(j + 2))) {
                finalLines.add(mergedLines.get(j + 2));
                finalLines.add(mergedLines.get(j + 1));
                j += 3;
                continue;
            }
            finalLines.add(mergedLines.get(j));
            j++;
        }

        return String.join("\n", finalLines);
    }

    private static boolean isTableLine(String line) {
        int idx = 0;
        while (idx < line.length() && (line.charAt(idx) == ' ' || line.charAt(idx) == '\t')) {
            idx++;
        }
        return idx < line.length() && line.charAt(idx) == '|';
    }

    private static boolean isEmptyTableHeaderRow(String line) {
        if (!isTableLine(line)) {
            return false;
        }
        int pipeCount = 0;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '|') {
                pipeCount++;
            } else if (c != ' ' && c != '\t') {
                return false;
            }
        }
        return pipeCount >= 2;
    }

    private static boolean isTableDelimiterRow(String line) {
        if (!isTableLine(line)) {
            return false;
        }
        String trimmed = line.trim();
        if (trimmed.startsWith("|")) {
            trimmed = trimmed.substring(1);
        }
        if (trimmed.endsWith("|")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        if (trimmed.isEmpty()) {
            return false;
        }
        String[] cells = trimmed.split("\\|", -1);
        for (String cell : cells) {
            if (!cell.trim().matches(":?-{1,}:?")) {
                return false;
            }
        }
        return true;
    }

    private static boolean hasUnclosedMath(String s) {
        int doubleCount = countMatches(UNESCAPED_DOUBLE_DOLLAR, s);
        if (doubleCount % 2 != 0) {
            return true;
        }
        String withoutDouble = UNESCAPED_DOUBLE_DOLLAR.matcher(s).replaceAll("");
        int singleCount = countMatches(UNESCAPED_SINGLE_DOLLAR, withoutDouble);
        return singleCount % 2 != 0;
    }

    private static int countMatches(Pattern pattern, String s) {
        int count = 0;
        Matcher m = pattern.matcher(s);
        while (m.find()) {
            count++;
        }
        return count;
    }

    private static boolean isInsideTableRow(String text, int index) {
        int lineStart = text.lastIndexOf('\n', Math.max(0, index - 1)) + 1;
        while (lineStart < index && (text.charAt(lineStart) == ' ' || text.charAt(lineStart) == '\t')) {
            lineStart++;
        }
        return lineStart < index && text.charAt(lineStart) == '|';
    }

    private static String formatMultilineBlock(String formula) {
        if (PANDOC_MULTILINE_GROUPS.matcher(formula).find()) {
            String stacked = PANDOC_MULTILINE_GROUPS.matcher(formula).replaceAll("} \\\\\\\\ {");
            return "\\begin{array}{l}" + stacked + "\\end{array}";
        }
        return formula;
    }

    /** Restituisce i marcatori "> " della riga in cui si apre la formula, o "". */
    private static String quotePrefix(String text, int index) {
        int lineStart = text.lastIndexOf('\n', index) + 1;
        Matcher m = QUOTE_PREFIX.matcher(text).region(lineStart, index);
        return m.lookingAt() ? m.group() : "";
    }

    /** Toglie i marcatori dalle righe della formula, senza superare la profondità del callout. */
    private static String stripQuote(String formula, String quote) {
        if (quote.isEmpty()) return formula;
        long depth = quote.chars().filter(c -> c == '>').count();
        return formula
                .replaceAll("(?m)^(?:[ \\t]{0,3}>[ \\t]?){1," + depth + "}", "")
                .replaceAll("\\n[ \\t]*(?=\\n)", "");
    }

    private static boolean needsLeadingNewline(String before) {
        return !before.trim().isEmpty();
    }

    private static boolean needsTrailingNewline(String text, int end) {
        int i = end;
        while (i < text.length() && (text.charAt(i) == ' ' || text.charAt(i) == '\t')) {
            i++;
        }
        return i < text.length() && text.charAt(i) != '\n' && text.charAt(i) != '\r';
    }
}