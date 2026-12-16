package com.uitm.eventify.utils;

import android.graphics.Bitmap;
import android.text.TextUtils;

import androidx.annotation.Nullable;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.Result;
import com.google.zxing.common.HybridBinarizer;
import com.journeyapps.barcodescanner.BarcodeEncoder;

import java.util.EnumMap;
import java.util.Map;

/**
 * Utility class for ZXing QR Code generation and payload parsing.
 *
 * Standardized Eventify ticket format:
 *     EVENTIFY|<eventId>|<studentUid>|<registrationId>
 *
 * Used in:
 *   - EventDetailActivity : Builds payload when a student registers.
 *   - QrTicketActivity    : Encodes payload into a scannable QR Bitmap.
 *   - AdminManageFragment : Parses scanned QR string and verifies it against Firebase.
 */
public final class QrUtils {

    // Prefix identifying genuine Eventify QR codes
    public static final String PREFIX = "EVENTIFY";

    private QrUtils() {
    }

    /**
     * Builds the pipe-delimited QR payload string for a student's event registration.
     */
    public static String buildPayload(String eventId, String studentUid, String registrationId) {
        return PREFIX + "|" + eventId + "|" + studentUid + "|" + registrationId;
    }

    /**
     * Parses a scanned QR string into its components.
     * Returns null if the QR code is not a valid Eventify pass (e.g., random URL or barcode).
     */
    @Nullable
    public static ParsedQrPayload parsePayload(@Nullable String raw) {
        if (TextUtils.isEmpty(raw)) {
            return null;
        }
        // Escape '|' in regex since '|' is a special OR operator
        String[] parts = raw.trim().split("\\|");
        if (parts.length != 4) {
            return null;
        }
        if (!PREFIX.equals(parts[0])
                || TextUtils.isEmpty(parts[1])
                || TextUtils.isEmpty(parts[2])
                || TextUtils.isEmpty(parts[3])) {
            return null;
        }
        return new ParsedQrPayload(parts[1], parts[2], parts[3]);
    }

    /**
     * Uses ZXing's BarcodeEncoder to render a square QR_CODE Bitmap of sizePx x sizePx pixels.
     */
    @Nullable
    public static Bitmap generateQrBitmap(String payload, int sizePx) {
        if (TextUtils.isEmpty(payload)) {
            return null;
        }
        try {
            BarcodeEncoder encoder = new BarcodeEncoder();
            return encoder.encodeBitmap(payload, BarcodeFormat.QR_CODE, sizePx, sizePx);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Decodes a QR code / barcode directly from a Gallery Bitmap using BitmapLuminanceSource
     * and ZXing's MultiFormatReader (Lab 9b — Scan QR from Gallery).
     *
     * @return Decoded text string, or null if no readable QR code was found in the image.
     */
    @Nullable
    public static String decodeQrFromBitmap(@Nullable Bitmap bitmap) {
        if (bitmap == null) {
            return null;
        }
        try {
            BitmapLuminanceSource source = new BitmapLuminanceSource(bitmap);
            BinaryBitmap binaryBitmap = new BinaryBitmap(new HybridBinarizer(source));
            Map<DecodeHintType, Object> hints = new EnumMap<>(DecodeHintType.class);
            hints.put(DecodeHintType.TRY_HARDER, Boolean.TRUE);
            Result result = new MultiFormatReader().decode(binaryBitmap, hints);
            return result != null ? result.getText() : null;
        } catch (Exception e) {
            return null;
        }
    }

    /** Simple immutable holder for parsed QR ticket identifiers. */
    public static class ParsedQrPayload {
        public final String eventId;
        public final String studentUid;
        public final String registrationId;

        public ParsedQrPayload(String eventId, String studentUid, String registrationId) {
            this.eventId = eventId;
            this.studentUid = studentUid;
            this.registrationId = registrationId;
        }
    }
}
