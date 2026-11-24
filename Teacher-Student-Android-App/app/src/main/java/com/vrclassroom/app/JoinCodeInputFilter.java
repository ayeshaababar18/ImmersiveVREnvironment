package com.vrclassroom.app;

// =============================================================================
// JoinCodeInputFilter.java — ASCII-only uppercase filter for the join code field
// =============================================================================
// Changes only ASCII a-z to A-Z, with no locale-sensitive call (InputFilter.AllCaps
// follows the default locale, so a Turkish locale would turn "i" into "İ").
// Every other character is kept, so a pasted "K7-2ZP" still reaches
// JoinCodeValidator and gets the "chars" message.
// Install together with a length filter:
//   etRoomCode.setFilters(new InputFilter[] {
//       new JoinCodeInputFilter(), new InputFilter.LengthFilter(6) });
// =============================================================================

import android.text.InputFilter;
import android.text.SpannableStringBuilder;
import android.text.Spanned;

public class JoinCodeInputFilter implements InputFilter {

    @Override
    public CharSequence filter(CharSequence source, int start, int end,
                               Spanned dest, int dstart, int dend) {
        boolean changed = false;
        for (int i = start; i < end; i++) {
            char c = source.charAt(i);
            if (c >= 'a' && c <= 'z') {
                changed = true;
                break;
            }
        }
        if (!changed) return null;

        // Replacement must have length end - start. Keep spans when the source has them.
        if (source instanceof Spanned) {
            SpannableStringBuilder sb = new SpannableStringBuilder(source, start, end);
            for (int i = 0; i < sb.length(); i++) {
                char c = sb.charAt(i);
                if (c >= 'a' && c <= 'z') {
                    sb.replace(i, i + 1, String.valueOf((char) (c - 32)));
                }
            }
            return sb;
        }

        StringBuilder sb = new StringBuilder(end - start);
        for (int i = start; i < end; i++) {
            char c = source.charAt(i);
            sb.append(c >= 'a' && c <= 'z' ? (char) (c - 32) : c);
        }
        return sb.toString();
    }
}
