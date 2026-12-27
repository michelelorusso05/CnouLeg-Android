package com.test.cnouleg;

import android.text.Layout;
import android.text.Spannable;
import android.text.method.ArrowKeyMovementMethod;
import android.text.style.ClickableSpan;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.TextView;

/** Selezione del testo (come ArrowKeyMovementMethod) più tap su link e diagrammi. */
public class SelectableLinkMovementMethod extends ArrowKeyMovementMethod {

    private static final SelectableLinkMovementMethod INSTANCE = new SelectableLinkMovementMethod();

    public static SelectableLinkMovementMethod getInstance() {
        return INSTANCE;
    }

    @Override
    public boolean onTouchEvent(TextView widget, Spannable buffer, MotionEvent event) {
        boolean isTap = event.getActionMasked() == MotionEvent.ACTION_UP
                && event.getEventTime() - event.getDownTime() < ViewConfiguration.getLongPressTimeout()
                && !widget.hasSelection();

        if (isTap) {
            int x = (int) event.getX() - widget.getTotalPaddingLeft() + widget.getScrollX();
            int y = (int) event.getY() - widget.getTotalPaddingTop() + widget.getScrollY();
            Layout layout = widget.getLayout();
            if (layout != null) {
                int line = layout.getLineForVertical(y);
                if (x >= layout.getLineLeft(line) && x <= layout.getLineRight(line)) {
                    int offset = layout.getOffsetForHorizontal(line, x);
                    ClickableSpan[] links = buffer.getSpans(offset, offset, ClickableSpan.class);
                    if (links.length > 0) {
                        links[0].onClick(widget);
                        return true;
                    }
                }
            }
        }
        return super.onTouchEvent(widget, buffer, event);
    }
}
