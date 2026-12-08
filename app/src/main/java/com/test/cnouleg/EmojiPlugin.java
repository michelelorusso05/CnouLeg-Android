package com.test.cnouleg;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.vdurmont.emoji.Emoji;
import com.vdurmont.emoji.EmojiManager;

import org.commonmark.node.Node;
import org.commonmark.node.Text;

import java.util.regex.Pattern;

import io.noties.markwon.AbstractMarkwonPlugin;
import io.noties.markwon.inlineparser.InlineProcessor;
import io.noties.markwon.inlineparser.MarkwonInlineParserPlugin;

public class EmojiPlugin extends AbstractMarkwonPlugin {

    private static final Pattern SHORTCODE_PATTERN = Pattern.compile(":([a-zA-Z0-9_+-]+):");

    @NonNull
    public static EmojiPlugin create() {
        return new EmojiPlugin();
    }

    private EmojiPlugin() {
    }

    @Override
    public void configure(@NonNull Registry registry) {
        registry.require(MarkwonInlineParserPlugin.class, plugin ->
                plugin.factoryBuilder().addInlineProcessor(new EmojiInlineProcessor())
        );
    }

    private static class EmojiInlineProcessor extends InlineProcessor {

        @Override
        public char specialCharacter() {
            return ':';
        }

        @Nullable
        @Override
        protected Node parse() {
            String matched = match(SHORTCODE_PATTERN);
            if (matched == null) {
                return null;
            }

            String alias = matched.substring(1, matched.length() - 1);
            Emoji emoji = EmojiManager.getForAlias(alias);
            if (emoji == null) {
                return null;
            }

            return new Text(emoji.getUnicode());
        }
    }
}