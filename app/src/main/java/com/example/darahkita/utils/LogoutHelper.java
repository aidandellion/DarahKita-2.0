package com.example.darahkita.utils;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.widget.Toast;

import androidx.core.content.ContextCompat;

import com.example.darahkita.R;
import com.example.darahkita.activities.auth.LoginActivity;
import com.google.firebase.auth.FirebaseAuth;

/** Logout used by both the donor and staff profile pages: confirm, sign out, back to Login. */
public final class LogoutHelper {

    private LogoutHelper() {}

    public static void confirm(Activity activity) {
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("Log Out")
                .setMessage("Are you sure you want to log out?")
                .setPositiveButton("Log Out", (d, which) -> logout(activity))
                .setNegativeButton("Cancel", null)
                .show();

        int red = ContextCompat.getColor(activity, R.color.darahkita_red);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(red);
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(red);
    }

    private static void logout(Activity activity) {
        FirebaseAuth.getInstance().signOut();
        // Application context, so the message still shows after this page closes
        Toast.makeText(activity.getApplicationContext(), "Successfully logged out", Toast.LENGTH_SHORT).show();

        Intent intent = new Intent(activity, LoginActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        activity.startActivity(intent);
        activity.finish();
    }
}
