package com.uitm.eventify.utils;

import android.graphics.Bitmap;

import com.google.zxing.LuminanceSource;

/**
 * Converts an Android Bitmap (chosen from the device Gallery) into a grayscale luminance byte
 * array that ZXing's MultiFormatReader can decode (Lab 9b — Scan QR from Gallery).
 */
public class BitmapLuminanceSource extends LuminanceSource {

    private final byte[] luminances;

    public BitmapLuminanceSource(Bitmap bitmap) {
        super(bitmap.getWidth(), bitmap.getHeight());
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();

        int[] pixels = new int[width * height];
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height);

        // Convert each ARGB pixel into an 8-bit grayscale brightness value (0..255)
        luminances = new byte[width * height];
        for (int i = 0; i < pixels.length; i++) {
            int pixel = pixels[i];
            int r = (pixel >> 16) & 0xFF;
            int g = (pixel >> 8) & 0xFF;
            int b = pixel & 0xFF;
            // Standard weighted luminance approximation (green contributes most to brightness)
            luminances[i] = (byte) ((r + 2 * g + b) >> 2);
        }
    }

    @Override
    public byte[] getRow(int y, byte[] row) {
        if (y < 0 || y >= getHeight()) {
            throw new IllegalArgumentException("Requested row is outside the image: " + y);
        }
        int width = getWidth();
        if (row == null || row.length < width) {
            row = new byte[width];
        }
        System.arraycopy(luminances, y * width, row, 0, width);
        return row;
    }

    @Override
    public byte[] getMatrix() {
        return luminances;
    }
}
