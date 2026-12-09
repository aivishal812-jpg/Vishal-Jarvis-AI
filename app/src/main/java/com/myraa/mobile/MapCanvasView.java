package com.myraa.mobile;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.view.View;

/**
 * Lightweight, dependency-free map surface for {@link MapLibreActivity}.
 * Draws a stylised graticule with perspective tilt, a centre pin and a label chip.
 */
final class MapCanvasView extends View {
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint majorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pinPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pinRingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint chipPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private double centerLat = MapLibreActivity.DEFAULT_LAT;
    private double centerLng = MapLibreActivity.DEFAULT_LNG;
    private double zoom = MapLibreActivity.DEFAULT_ZOOM;
    private double tilt = MapLibreActivity.DEFAULT_TILT;
    private String label = "Kolkata";

    MapCanvasView(Context context) {
        super(context);
        setBackgroundColor(Color.parseColor("#06080D"));
        gridPaint.setColor(Color.parseColor("#1C2A3F"));
        gridPaint.setStrokeWidth(dp(1f));
        majorPaint.setColor(Color.parseColor("#2F4A6E"));
        majorPaint.setStrokeWidth(dp(1.4f));
        pinPaint.setColor(Color.parseColor("#FF5A6E"));
        pinRingPaint.setColor(Color.parseColor("#55FF5A6E"));
        pinRingPaint.setStyle(Paint.Style.STROKE);
        pinRingPaint.setStrokeWidth(dp(2f));
        labelPaint.setColor(Color.WHITE);
        labelPaint.setTextSize(dp(15f));
        labelPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        chipPaint.setColor(Color.parseColor("#CC101622"));
    }

    void setCenter(double lat, double lng, double newZoom, double newTilt, String newLabel) {
        centerLat = lat;
        centerLng = lng;
        zoom = newZoom;
        tilt = newTilt;
        if (newLabel != null && !newLabel.isEmpty()) label = newLabel;
        invalidate();
    }

    void setZoom(double value) {
        zoom = value;
        invalidate();
    }

    void setTilt(double value) {
        tilt = value;
        invalidate();
    }

    double getZoom() { return zoom; }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w == 0 || h == 0) return;

        // Vertical graticule (longitude), compressed horizontally by tilt for a 3D feel.
        double spacing = Math.max(28.0, 120.0 - zoom * 6.0);
        double perspective = 1.0 - Math.min(0.55, tilt / 110.0);
        for (double x = -(w / 2.0); x < w * 1.5; x += spacing) {
            double px = (w / 2.0) + x * perspective;
            canvas.drawLine((float) px, 0f, (float) px, h, gridPaint);
        }
        // Horizontal graticule (latitude), spacing widens towards the bottom for depth.
        int rows = 22;
        for (int i = 0; i <= rows; i++) {
            double t = (double) i / rows;
            double eased = Math.pow(t, 1.0 + tilt / 70.0);
            float y = (float) (eased * h);
            canvas.drawLine(0f, y, w, y, i % 4 == 0 ? majorPaint : gridPaint);
        }

        // Centre pin.
        float cx = w / 2f;
        float cy = h / 2f;
        canvas.drawCircle(cx, cy, dp(22f), pinRingPaint);
        Path pin = new Path();
        pin.moveTo(cx, cy - dp(4f));
        pin.lineTo(cx - dp(11f), cy - dp(26f));
        pin.quadTo(cx, cy - dp(42f), cx + dp(11f), cy - dp(26f));
        pin.close();
        canvas.drawPath(pin, pinPaint);
        canvas.drawCircle(cx, cy - dp(25f), dp(5f), new Paint(Paint.ANTI_ALIAS_FLAG) {{ setColor(Color.WHITE); }});

        // Coordinate chip.
        String coords = String.format(java.util.Locale.US, "%.4f, %.4f · z%.1f", centerLat, centerLng, zoom);
        float pad = dp(10f);
        float textW = labelPaint.measureText(label);
        float coordsW = labelPaint.measureText(coords) * 0.72f;
        float chipW = Math.max(textW, coordsW) + pad * 2;
        float chipH = dp(48f);
        float chipX = cx - chipW / 2f;
        float chipY = cy + dp(46f);
        canvas.drawRoundRect(chipX, chipY, chipX + chipW, chipY + chipH, dp(14f), dp(14f), chipPaint);
        canvas.drawText(label, chipX + pad, chipY + dp(21f), labelPaint);
        Paint small = new Paint(labelPaint);
        small.setTextSize(dp(11f));
        small.setColor(Color.parseColor("#9AA6B8"));
        canvas.drawText(coords, chipX + pad, chipY + dp(37f), small);
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }
}
