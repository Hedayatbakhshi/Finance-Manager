package com.financemanager.app.utils;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.media.ExifInterface;
import android.net.Uri;

import androidx.annotation.Nullable;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/** Stores the user's profile photo privately and prepares it for display. */
public final class ProfileImageHelper {

    private static final String DIRECTORY = "profile";
    private static final String FILE_NAME = "avatar.jpg";
    private static final int TARGET_SIZE = 256;

    private ProfileImageHelper() {
    }

    public static File imageFile(Context context) {
        return new File(new File(context.getFilesDir(), DIRECTORY), FILE_NAME);
    }

    /** Copies, crops and rotates a gallery image; returns the stored file name. */
    @Nullable
    public static String save(Context context, Uri uri) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream stream = context.getContentResolver().openInputStream(uri)) {
                if (stream == null) {
                    return null;
                }
                BitmapFactory.decodeStream(stream, null, bounds);
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return null;
            }

            int sample = Math.max(1, Math.min(bounds.outWidth, bounds.outHeight) / TARGET_SIZE);
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = sample;
            Bitmap decoded;
            try (InputStream stream = context.getContentResolver().openInputStream(uri)) {
                if (stream == null) {
                    return null;
                }
                decoded = BitmapFactory.decodeStream(stream, null, options);
            }
            if (decoded == null) {
                return null;
            }

            Bitmap upright = rotate(decoded, rotation(context, uri));
            int side = Math.min(upright.getWidth(), upright.getHeight());
            Bitmap square = Bitmap.createBitmap(upright,
                    (upright.getWidth() - side) / 2, (upright.getHeight() - side) / 2,
                    side, side);
            Bitmap scaled = Bitmap.createScaledBitmap(square, TARGET_SIZE, TARGET_SIZE, true);

            File directory = new File(context.getFilesDir(), DIRECTORY);
            if (!directory.exists() && !directory.mkdirs()) {
                return null;
            }
            File destination = imageFile(context);
            try (FileOutputStream output = new FileOutputStream(destination)) {
                if (!scaled.compress(Bitmap.CompressFormat.JPEG, 90, output)) {
                    return null;
                }
            }
            return destination.getName();
        } catch (Exception ignored) {
            return null;
        }
    }

    @Nullable
    public static Bitmap load(Context context) {
        File file = imageFile(context);
        if (!file.exists()) {
            return null;
        }
        try {
            return BitmapFactory.decodeFile(file.getAbsolutePath());
        } catch (Exception ignored) {
            return null;
        }
    }

    public static void remove(Context context) {
        File file = imageFile(context);
        if (file.exists()) {
            file.delete();
        }
    }

    /** Circular copy so it can be shown inside the existing round avatars. */
    public static Bitmap circular(Bitmap source) {
        int size = Math.min(source.getWidth(), source.getHeight());
        Bitmap output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(output);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.WHITE);
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint);
        paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));
        canvas.drawBitmap(source, 0, 0, paint);
        return output;
    }

    private static int rotation(Context context, Uri uri) {
        try (InputStream stream = context.getContentResolver().openInputStream(uri)) {
            if (stream == null) {
                return 0;
            }
            ExifInterface exif = new ExifInterface(stream);
            switch (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL)) {
                case ExifInterface.ORIENTATION_ROTATE_90:
                    return 90;
                case ExifInterface.ORIENTATION_ROTATE_180:
                    return 180;
                case ExifInterface.ORIENTATION_ROTATE_270:
                    return 270;
                default:
                    return 0;
            }
        } catch (Exception ignored) {
            return 0;
        }
    }

    private static Bitmap rotate(Bitmap source, int degrees) {
        if (degrees == 0) {
            return source;
        }
        android.graphics.Matrix matrix = new android.graphics.Matrix();
        matrix.postRotate(degrees);
        return Bitmap.createBitmap(source, 0, 0, source.getWidth(), source.getHeight(),
                matrix, true);
    }
}
