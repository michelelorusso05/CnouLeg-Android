package com.test.cnouleg.utils;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Parcelable;
import android.provider.OpenableColumns;
import android.text.format.DateFormat;
import android.util.DisplayMetrics;

import androidx.annotation.ArrayRes;
import androidx.preference.PreferenceManager;

import java.text.DecimalFormat;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

public class SharedUtils {
    public static SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd hh:mm:ss", Locale.getDefault());
    public static SimpleDateFormat altDateFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
    public static String GetServer(Context context) {
        String server = PreferenceManager.getDefaultSharedPreferences(context).getString("server", "https://cochome.ddns.net");
        if (server.isEmpty())
            throw new IllegalArgumentException("Server is not set");

        if (!server.contains("://"))
            server = "http://" + server;

        if (server.endsWith("/"))
            server = server.substring(0, server.length() - 1);

        return server;
    }

    @SuppressWarnings({"unchecked", "deprecation"})
    public static <T extends Parcelable> T GetParcelable(Bundle bundle, String name, Class<T> clazz) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
            return bundle.getParcelable(name, clazz);
        else {
            Object obj = bundle.getParcelable(name);
            return (T) obj;
        }
    }
    public static <T extends Parcelable> ArrayList<T> GetParcelableArrayList(Bundle bundle, String name, Class<T> clazz) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
            return bundle.getParcelableArrayList(name, clazz);
        else {
            return bundle.getParcelableArrayList(name);
        }
    }

    final static char[] suffix = {' ', 'k', 'M', 'B', 'T', 'P', 'E'};
    public static String formatPowerOrder(int number) {
        int value = (int) Math.floor(Math.log10(number));
        int base = value / 3;
        if (value >= 3 && base < suffix.length) {
            return new DecimalFormat("#0.0").format((float) number / Math.pow(10, base * 3)) + suffix[base];
        } else {
            return new DecimalFormat("#,##0").format(number);
        }
    }

    public static String FormatDateLocale(Context context, String apiFormatDate) {
        Date date = null;
        try {
            date = SharedUtils.dateFormat.parse(apiFormatDate);
        } catch (ParseException ex) {
            try {
                date = SharedUtils.altDateFormat.parse(apiFormatDate);
            } catch (ParseException ignored) {}
        }
        assert date != null;

        java.text.DateFormat format = DateFormat.getDateFormat(context);
        return format.format(date);
    }

    public static String FormatDateLocale(Context context, Long d) {
        Date date = new Date(d);
        java.text.DateFormat format = DateFormat.getDateFormat(context);
        return format.format(date);
    }

    public static String FormatDateApi(Long d) {
        return DateFormat.format("yyyy-MM-dd", d).toString();
    }

    public static String GetFilenameFromURI(Context context, Uri uri) {
        Cursor returnCursor = context.getContentResolver().query(uri, null, null, null, null);
        assert returnCursor != null;

        int nameIndex = returnCursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
        returnCursor.moveToFirst();
        String name = returnCursor.getString(nameIndex);

        returnCursor.close();

        return name;
    }

    public static String GetMatchingString(Context context, @ArrayRes int srcArrRes, @ArrayRes int dstArrRes, String element) {
        if (element == null)
            return "";

        String[] srcArr = context.getResources().getStringArray(srcArrRes);
        String[] dstArr = context.getResources().getStringArray(dstArrRes);

        for (int i = 0; i < srcArr.length; i++) {
            if (srcArr[i].contentEquals(element))
                return dstArr[i];
        }

        return "";
    }

    /**
     * This method converts dp unit to equivalent pixels, depending on device density.
     *
     * @param dp A value in dp (density independent pixels) unit. Which we need to convert into pixels
     * @param context Context to get resources and device specific display metrics
     * @return A float value to represent px equivalent to dp depending on device density
     */
    public static int ConvertDpToPixel(float dp, Context context) {
        return Math.round(dp * ((float) context.getResources().getDisplayMetrics().densityDpi / DisplayMetrics.DENSITY_DEFAULT));
    }

    /**
     * This method converts device specific pixels to density independent pixels.
     *
     * @param px A value in px (pixels) unit. Which we need to convert into db
     * @param context Context to get resources and device specific display metrics
     * @return A float value to represent dp equivalent to px value
     */
    public static int ConvertPixelsToDp(float px, Context context) {
        return Math.round(px / ((float) context.getResources().getDisplayMetrics().densityDpi / DisplayMetrics.DENSITY_DEFAULT));
    }
}
