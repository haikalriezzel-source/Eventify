package com.uitm.eventify.utils;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.net.Uri;
import android.text.TextUtils;
import android.util.Base64;
import android.widget.ImageView;

import androidx.annotation.DrawableRes;
import androidx.annotation.Nullable;
import androidx.exifinterface.media.ExifInterface;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/**
 * Utility class for converting event poster images between Android Bitmaps/URIs and Base64 strings.
 *
 * Why Base64?
 * Firebase Storage requires upgrading to the Blaze billing plan. By downscaling camera/gallery
 * photos to ~600px wide and compressing as JPEG (60% quality), each poster becomes a small Base64
 * text string (~30-80 KB) that fits safely inside Firebase Realtime Database for free.
 */
public final class ImageUtils {

    // Maximum poster width in pixels (preserves aspect ratio)
    private static final int MAX_WIDTH_PX = 600;
    // JPEG compression quality (0-100); 60 balances sharpness with small database size
    private static final int JPEG_QUALITY = 60;

    private ImageUtils() {
    }

    /**
     * Resizes a Bitmap to MAX_WIDTH_PX, compresses it as JPEG, and encodes the bytes to Base64.
     */
    @Nullable
    public static String bitmapToBase64(@Nullable Bitmap source) {
        if (source == null) {
            return null;
        }
        try {
            Bitmap resized = resizeBitmap(source, MAX_WIDTH_PX);
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            resized.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, baos);
            byte[] bytes = baos.toByteArray();
            // NO_WRAP produces a clean single-line string without newline characters
            return Base64.encodeToString(bytes, Base64.NO_WRAP);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Safely loads an image from a Camera FileProvider Uri or Gallery Uri without causing
     * OutOfMemoryError on high-megapixel phone cameras (uses two-pass inSampleSize decoding).
     */
    @Nullable
    public static Bitmap uriToBitmap(Context context, Uri uri) {
        if (context == null || uri == null) {
            return null;
        }
        try (InputStream boundsStream = context.getContentResolver().openInputStream(uri)) {
            if (boundsStream == null) return null;

            // Pass 1: Read only image dimensions (no pixel memory allocated)
            BitmapFactory.Options boundsOpts = new BitmapFactory.Options();
            boundsOpts.inJustDecodeBounds = true;
            BitmapFactory.decodeStream(boundsStream, null, boundsOpts);

            // Compute a power-of-2 downsampling factor so decoded bitmap stays lightweight
            int sampleSize = 1;
            while (boundsOpts.outWidth / sampleSize > MAX_WIDTH_PX * 2) {
                sampleSize *= 2;
            }

            // Pass 2: Decode the downsampled bitmap and scale smoothly to MAX_WIDTH_PX
            try (InputStream decodeStream = context.getContentResolver().openInputStream(uri)) {
                if (decodeStream == null) return null;
                BitmapFactory.Options decodeOpts = new BitmapFactory.Options();
                decodeOpts.inSampleSize = sampleSize;
                Bitmap decoded = BitmapFactory.decodeStream(decodeStream, null, decodeOpts);
                if (decoded == null) return null;

                // Pass 3 (Lab 9a): Read EXIF orientation metadata and rotate upright for phone cameras
                Bitmap oriented = applyExifOrientation(context, uri, decoded);
                return resizeBitmap(oriented, MAX_WIDTH_PX);
            }
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Reads EXIF orientation tags using androidx.exifinterface.media.ExifInterface (Lab 9a)
     * so photos taken on physical Android cameras are never saved sideways or upside-down.
     */
    private static Bitmap applyExifOrientation(Context context, Uri uri, Bitmap bitmap) {
        try (InputStream exifStream = context.getContentResolver().openInputStream(uri)) {
            if (exifStream == null) return bitmap;
            ExifInterface exif = new ExifInterface(exifStream);
            int orientation = exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);

            Matrix matrix = new Matrix();
            switch (orientation) {
                case ExifInterface.ORIENTATION_ROTATE_90:
                    matrix.postRotate(90);
                    break;
                case ExifInterface.ORIENTATION_ROTATE_180:
                    matrix.postRotate(180);
                    break;
                case ExifInterface.ORIENTATION_ROTATE_270:
                    matrix.postRotate(270);
                    break;
                case ExifInterface.ORIENTATION_FLIP_HORIZONTAL:
                    matrix.preScale(-1, 1);
                    break;
                case ExifInterface.ORIENTATION_FLIP_VERTICAL:
                    matrix.preScale(1, -1);
                    break;
                default:
                    return bitmap;
            }
            return Bitmap.createBitmap(
                    bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), matrix, true);
        } catch (Exception ignored) {
            return bitmap;
        }
    }

    /**
     * Scales a Bitmap down proportionally so its width does not exceed maxWidth.
     */
    public static Bitmap resizeBitmap(Bitmap bitmap, int maxWidth) {
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        if (width <= maxWidth || width <= 0 || height <= 0) {
            return bitmap;
        }
        float ratio = (float) maxWidth / (float) width;
        int newHeight = Math.max(1, Math.round(height * ratio));
        return Bitmap.createScaledBitmap(bitmap, maxWidth, newHeight, true);
    }

    /**
     * Decodes a Base64 string from Firebase Realtime Database back into an Android Bitmap.
     * Returns null safely if the string is empty or corrupted.
     */
    @Nullable
    public static Bitmap base64ToBitmap(@Nullable String base64) {
        if (TextUtils.isEmpty(base64)) {
            return null;
        }
        try {
            String clean = base64;
            // Strip optional "data:image/jpeg;base64," prefix if ever present
            int commaIdx = clean.indexOf(',');
            if (commaIdx >= 0) {
                clean = clean.substring(commaIdx + 1);
            }
            byte[] decodedBytes = Base64.decode(clean, Base64.DEFAULT);
            return BitmapFactory.decodeByteArray(decodedBytes, 0, decodedBytes.length);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Displays a decoded Base64 poster inside an ImageView, falling back to a clean default
     * campus banner drawable when no poster was uploaded.
     */
    public static void loadBase64OrPlaceholder(ImageView imageView, @Nullable String base64,
                                               @DrawableRes int placeholderRes) {
        Bitmap bmp = base64ToBitmap(base64);
        if (bmp != null) {
            imageView.setImageBitmap(bmp);
            imageView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        } else {
            imageView.setImageResource(placeholderRes);
            imageView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        }
    }
}
