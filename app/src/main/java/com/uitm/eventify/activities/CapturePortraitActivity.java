package com.uitm.eventify.activities;

import com.journeyapps.barcodescanner.CaptureActivity;

/**
 * Custom subclass of ZXing's CaptureActivity used by AdminManageFragment when scanning QR tickets.
 * By declaring this subclass in AndroidManifest.xml with android:screenOrientation="portrait",
 * the camera QR scanner stays locked in portrait orientation instead of rotating sideways.
 */
public class CapturePortraitActivity extends CaptureActivity {
}
