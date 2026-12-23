package com.yingjian.feiyi.ui;

import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.*;
import java.util.regex.Pattern;

final class GuideText {
    private static final Pattern INLINE = Pattern.compile("\\*\\*([^*]+)\\*\\*|`([^`]+)`");

    static SpannableStringBuilder format(String raw) {
        var out = new SpannableStringBuilder();
        for (String line : raw.split("\\r?\\n",-1)) {
            if (out.length()>0) out.append('\n');
            boolean heading = line.matches("^#{1,6}\\s+.*");
            line = line.replaceFirst("^#{1,6}\\s+","").replaceFirst("^\\s*[-*]\\s+","•  ");
            int from = out.length(), offset = 0;
            var m = INLINE.matcher(line);
            while (m.find()) {
                out.append(line,offset,m.start());
                int start = out.length();
                boolean bold = m.group(1) != null;
                out.append(m.group(bold ? 1 : 2));
                out.setSpan(bold ? new StyleSpan(Typeface.BOLD) : new TypefaceSpan("monospace"),
                        start,out.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                offset = m.end();
            }
            out.append(line,offset,line.length());
            if (heading && from<out.length()) {
                out.setSpan(new StyleSpan(Typeface.BOLD),from,out.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                out.setSpan(new RelativeSizeSpan(1.13f),from,out.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        return out;
    }
}