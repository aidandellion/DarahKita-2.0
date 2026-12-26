package com.example.darahkita.utils;

import android.text.method.PasswordTransformationMethod;
import android.widget.EditText;
import android.widget.ImageButton;

import com.example.darahkita.R;

/** Eye button that shows / hides the text of a password field. */
public final class PasswordToggle {

    private PasswordToggle() {}

    public static void setup(EditText field, ImageButton button) {
        button.setOnClickListener(v -> {
            boolean show = field.getTransformationMethod() instanceof PasswordTransformationMethod;
            int start = field.getSelectionStart();
            int end = field.getSelectionEnd();

            field.setTransformationMethod(show ? null : PasswordTransformationMethod.getInstance());
            if (start >= 0 && end >= 0) field.setSelection(start, end); // keep the cursor where it was

            button.setImageResource(show ? R.drawable.ic_visibility_off : R.drawable.ic_visibility);
            button.setContentDescription(show ? "Hide password" : "Show password");
        });
    }
}
