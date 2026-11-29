/*
 * Copyright (C) 2026 Yutila
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.stario.launcher.ui.common;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.text.TextUtils;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;
import android.view.WindowManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.res.ResourcesCompat;

import com.stario.launcher.R;
import com.stario.launcher.Stario;
import com.stario.launcher.preferences.Entry;
import com.stario.launcher.ui.Measurements;
import com.stario.launcher.ui.common.clock.ClockEvent;
import com.stario.launcher.ui.common.clock.ClockGravity;
import com.stario.launcher.ui.common.clock.SecondsFrame;
import com.stario.launcher.ui.common.clock.SecondsRenderer;
import com.stario.launcher.ui.common.clock.SecondsStyle;
import com.stario.launcher.utils.DateLabels;
import com.stario.launcher.utils.Utils;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

// Used Gemini 3 Pro for refining the layout logic
public class StylizedClockView extends View implements SensorEventListener {
    public static final String BACKGROUND_ALPHA_KEY = "com.stario.BACKGROUND_ALPHA";
    public static final String IMPERIAL_KEY = "com.stario.IMPERIAL";
    public static final String INCLUDE_DATE_KEY = "com.stario.CLOCK_INCLUDE_DATE";
    public static final String INCLUDE_EVENTS_KEY = "com.stario.CLOCK_INCLUDE_EVENTS";

    /** What a touch lands on, from {@link #targetAt}; an event is given by its place instead. */
    public static final int TARGET_TIME = -1;
    public static final int TARGET_DATE = -2;
    public static final int TARGET_WEATHER = -3;

    private static final float MIN_SCALING_RATIO_THRESHOLD = 0.2f;
    private static final float TEST_HOUR_SIZE = 100f;
    private static final float BASE_GAP = 5f;

    // The date under the time, written as in the Glance: its size and the gap above it
    // follow the size of the hours
    private static final float DATE_SIZE = 0.12f;
    private static final float DATE_GAP = 6f;
    private static final float DATE_LETTER_SPACING = -0.03f;
    private static final float CHIP_PADDING_X = 0.5f;
    private static final float CHIP_PADDING_Y = 0.1f;

    // The weather, on the right of the time: its icon follows the height of the hours
    private static final float WEATHER_ICON = 0.3f;
    private static final float WEATHER_TEXT = 0.13f;
    private static final float WEATHER_GAP = 3f;

    // The coming events, under the date
    private static final float EVENT_SIZE = 0.1f;
    private static final float EVENT_GAP = 3f;
    private static final float EVENT_TIME_ALPHA = 0.7f;

    // Room around what can be touched, so a finger does not have to be exact
    private static final int TOUCH_SLOP_DP = 8;

    // 12-hour clock: shares of the pill taken by the AM/PM label, the gap under it,
    // and of the label taken by its text
    private static final float PERIOD_SHARE = 0.32f;
    private static final float PERIOD_GAP = 0.07f;
    private static final float PERIOD_TEXT = 0.55f;

    private RectF pillBackgroundRect;
    private RectF amContainerRect;
    private RectF pmContainerRect;
    private RectF contentRect;

    private Drawable weatherIcon;
    private String weatherText;
    private Paint weatherPaint;
    private final RectF weatherRect = new RectF();
    private final Rect weatherIconBounds = new Rect();
    private float weatherTextX;
    private float weatherTextY;

    private List<ClockEvent> events = Collections.emptyList();
    private String todayWord = "";
    private String tomorrowWord = "";
    private TextPaint eventTimePaint;
    private TextPaint eventTitlePaint;
    private final List<RectF> eventRects = new ArrayList<>();
    private final List<String> eventTimes = new ArrayList<>();
    private final List<CharSequence> eventTitles = new ArrayList<>();
    private final List<Float> eventTitleX = new ArrayList<>();
    private final List<Float> eventBaselines = new ArrayList<>();
    private final RectF dateRect = new RectF();

    private Paint weekdayPaint;
    private Paint chipPaint;
    private Paint chipTextPaint;
    private final RectF chipRect = new RectF();
    private String weekday = "";
    private String day = "";
    private int dateDay = -1;
    private float weekdayX;
    private float dateBaseline;
    private float chipTextX;
    private RectF periodRect;
    private RectF secondsRect;

    private Paint backgroundPaint;
    private Paint outlinePaint;
    private Paint minutePaint;
    private Paint pillBgPaint;
    private Paint pillFgPaint;
    private Paint amPmPaint;
    private Paint hourPaint;
    int backgroundColor;
    int pillBgColor;

    private float containerRadius;
    private float minuteDrawX;
    private float minuteDrawY;
    private float hourDrawX;
    private float hourDrawY;
    private float periodTextX;
    private float periodTextY;
    private float secondsRadius;

    private SensorManager sensorManager;
    private Sensor accelerometer;
    private float gravityAngle;

    private SecondsRenderer secondsRenderer;
    private SecondsStyle secondsStyle;
    private SecondsFrame secondsFrame;

    private SharedPreferences preferences;
    private Calendar calendar;
    private Stario stario;

    public StylizedClockView(Context context) {
        super(context);

        init(context, null);
    }

    public StylizedClockView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);

        init(context, attrs);
    }

    public StylizedClockView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);

        init(context, attrs);
    }

    private void init(Context context, @Nullable AttributeSet attrs) {
        this.stario = (Stario) context.getApplicationContext();
        this.preferences = stario.getSharedPreferences(Entry.CLOCK);
        this.calendar = Calendar.getInstance();
        this.secondsFrame = new SecondsFrame();

        contentRect = new RectF();
        amContainerRect = new RectF();
        pmContainerRect = new RectF();
        pillBackgroundRect = new RectF();
        periodRect = new RectF();
        secondsRect = new RectF();

        int textColor = Color.rgb(239, 223, 219);
        int outlineColor = Color.rgb(55, 46, 44);
        int pillFgColor = Color.rgb(249, 183, 165);
        int onPillFgColor = Color.rgb(34, 26, 24);
        backgroundColor = Color.rgb(34, 26, 24);
        pillBgColor = Color.rgb(93, 64, 56);

        if (attrs != null) {
            try (TypedArray array = context.obtainStyledAttributes(attrs, R.styleable.StylizedClockView)) {
                textColor = array.getColor(R.styleable.StylizedClockView_clockTextColor, textColor);
                outlineColor = array.getColor(R.styleable.StylizedClockView_clockOutlineColor, outlineColor);
                pillFgColor = array.getColor(R.styleable.StylizedClockView_clockPillForegroundColor, pillFgColor);
                backgroundColor = array.getColor(R.styleable.StylizedClockView_clockBackgroundColor, backgroundColor);
                pillBgColor = array.getColor(R.styleable.StylizedClockView_clockPillBackgroundColor, pillBgColor);
                onPillFgColor = array.getColor(R.styleable.StylizedClockView_clockOnPillForegroundColor, onPillFgColor);
            }
        }

        Typeface clockfaceTypeface;
        Typeface dmSansTypeface;
        Typeface weekdayTypeface;
        Typeface chipTypeface;

        try {
            clockfaceTypeface = ResourcesCompat.getFont(context, R.font.stario_clockface_variable);
            dmSansTypeface = ResourcesCompat.getFont(context, R.font.dm_sans_black);
            weekdayTypeface = ResourcesCompat.getFont(context, R.font.dm_sans_medium);
            chipTypeface = ResourcesCompat.getFont(context, R.font.dm_sans_bold);
        } catch (Exception e) {
            clockfaceTypeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD);
            dmSansTypeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD);
            weekdayTypeface = Typeface.DEFAULT;
            chipTypeface = Typeface.DEFAULT_BOLD;
        }

        weatherPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        weatherPaint.setColor(textColor);
        weatherPaint.setTypeface(weekdayTypeface);
        weatherPaint.setTextAlign(Paint.Align.CENTER);
        weatherPaint.setLetterSpacing(DATE_LETTER_SPACING);

        eventTimePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        eventTimePaint.setColor(textColor);
        eventTimePaint.setAlpha(Math.round(255 * EVENT_TIME_ALPHA));
        eventTimePaint.setTypeface(chipTypeface);
        eventTimePaint.setLetterSpacing(DATE_LETTER_SPACING);

        eventTitlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        eventTitlePaint.setColor(textColor);
        eventTitlePaint.setTypeface(weekdayTypeface);
        eventTitlePaint.setLetterSpacing(DATE_LETTER_SPACING);

        todayWord = context.getString(R.string.today);
        tomorrowWord = context.getString(R.string.tomorrow);

        weekdayPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        weekdayPaint.setColor(textColor);
        weekdayPaint.setTypeface(weekdayTypeface);
        weekdayPaint.setLetterSpacing(DATE_LETTER_SPACING);

        chipPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        chipPaint.setColor(pillFgColor);
        chipPaint.setStyle(Paint.Style.FILL);

        chipTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        chipTextPaint.setColor(onPillFgColor);
        chipTextPaint.setTypeface(chipTypeface);
        chipTextPaint.setLetterSpacing(DATE_LETTER_SPACING);

        backgroundPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        backgroundPaint.setStyle(Paint.Style.FILL);
        backgroundPaint.setColor(backgroundColor);

        outlinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        outlinePaint.setStyle(Paint.Style.STROKE);
        outlinePaint.setColor(outlineColor);

        hourPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        hourPaint.setColor(textColor);
        hourPaint.setTypeface(clockfaceTypeface);

        minutePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        minutePaint.setColor(textColor);
        minutePaint.setTypeface(clockfaceTypeface);

        amPmPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        amPmPaint.setColor(textColor);
        amPmPaint.setTypeface(dmSansTypeface);
        amPmPaint.setTextAlign(Paint.Align.CENTER);

        pillBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        pillBgPaint.setColor(pillBgColor);
        pillBgPaint.setStyle(Paint.Style.FILL);

        pillFgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        pillFgPaint.setColor(pillFgColor);
        pillFgPaint.setStyle(Paint.Style.FILL);

        gravityAngle = 0f;
        sensorManager = (SensorManager) context.getSystemService(Context.SENSOR_SERVICE);
        if (sensorManager != null) {
            accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY);
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();

        if (accelerometer != null) {
            sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_UI);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();

        sensorManager.unregisterListener(this);
    }

    /**
     * @noinspection SuspiciousNameCombination
     */
    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event.sensor.getType() != Sensor.TYPE_GRAVITY) {
            return;
        }

        float x = event.values[0];
        float y = event.values[1];
        float z = event.values[2];

        int rotation = ((WindowManager) stario.getSystemService(Context.WINDOW_SERVICE))
                .getDefaultDisplay()
                .getRotation();
        float target = ClockGravity.INSTANCE.target(x, y, z, rotation, gravityAngle);

        gravityAngle += 0.08f * ((target - gravityAngle + 540f) % 360f - 180f);

        invalidate();
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
        // ¯\_(ツ)_/¯
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldw, int oldh) {
        super.onSizeChanged(width, height, oldw, oldh);

        calculateLayout(width, height);
    }

    /**
     * @noinspection SuspiciousNameCombination
     */
    private void calculateLayout(int viewWidth, int viewHeight) {
        if (viewWidth <= 0 || viewHeight <= 0) {
            return;
        }


        boolean isWideMode = viewWidth >= viewHeight * 1.8f;

        hourPaint.setTextScaleX(1f);
        minutePaint.setTextScaleX(1f);
        amPmPaint.setTextScaleX(1f);

        hourPaint.setTextSize(TEST_HOUR_SIZE);
        hourPaint.setFontVariationSettings("'VTCL' 100");

        Rect hourBounds = new Rect();
        hourPaint.getTextBounds("00", 0, 2, hourBounds);
        float hourHeight = hourBounds.height();
        float hourWidth = hourBounds.width();

        float testAmPmSize = TEST_HOUR_SIZE * 0.11f;
        amPmPaint.setTextSize(testAmPmSize);
        Rect amBounds = new Rect();
        amPmPaint.getTextBounds("AM", 0, 2, amBounds);

        Rect minBounds = new Rect();

        float containerHeight;
        float stackedContainersHeight;
        float containerWidth;

        float testMinuteSize;
        float minWidth;

        float totalMaxWidth;
        float totalMaxHeight;

        if (isWideMode) {
            minutePaint.setFontVariationSettings("'VTCL' 0");
            testMinuteSize = TEST_HOUR_SIZE;
            minutePaint.setTextSize(testMinuteSize);
            minutePaint.getTextBounds("00", 0, 2, minBounds);
            minWidth = minBounds.width();

            float wideStackHeight = hourHeight * 0.5f;
            containerHeight = wideStackHeight / 2f;
            stackedContainersHeight = wideStackHeight;

            float desiredTextHeight = containerHeight * 0.55f;
            if (amBounds.height() > 0) {
                float scaleFactor = desiredTextHeight / amBounds.height();
                testAmPmSize *= scaleFactor;
            }

            amPmPaint.setTextSize(testAmPmSize);
            amPmPaint.getTextBounds("AM", 0, 2, amBounds);

            containerWidth = containerHeight * 2.3f;

            totalMaxWidth = hourWidth + minWidth + containerWidth + (BASE_GAP * 6);
            totalMaxHeight = Math.max(hourHeight, stackedContainersHeight) + (BASE_GAP * 4);
        } else {
            float amPmPaddingY = testAmPmSize * 0.2f;
            containerHeight = amBounds.height() + amPmPaddingY * 2;
            stackedContainersHeight = containerHeight * 2;

            float targetMinHeight = hourHeight - stackedContainersHeight - BASE_GAP * 1.5f;
            testMinuteSize = TEST_HOUR_SIZE * 0.5f;

            minutePaint.setFontVariationSettings("'VTCL' 0");
            minutePaint.setTextSize(testMinuteSize);
            minutePaint.getTextBounds("00", 0, 2, minBounds);

            float desiredBaseMinHeight = targetMinHeight / 1.15f;
            if (minBounds.height() > 0) {
                testMinuteSize *= (desiredBaseMinHeight / minBounds.height());
            }

            minutePaint.setTextSize(testMinuteSize);
            minutePaint.getTextBounds("00", 0, 2, minBounds);

            float vtcl = 0;
            if (minBounds.height() > 0) {
                float multiplier = targetMinHeight / minBounds.height();
                vtcl = Math.max(0, Math.min(100, (multiplier - 1.0f) / 0.3356f * 100f));
            }

            minutePaint.setFontVariationSettings("'VTCL' " + vtcl);
            minutePaint.getTextBounds("00", 0, 2, minBounds);

            minWidth = minutePaint.measureText("00");
            containerWidth = minWidth;

            totalMaxWidth = hourWidth + BASE_GAP + minWidth + (BASE_GAP * 4);
            totalMaxHeight = hourHeight + (BASE_GAP * 4);
        }

        // The date sits under the time, aligned with the hours
        boolean includeDate = preferences.getBoolean(INCLUDE_DATE_KEY, false);
        float dateBlock = 0;

        if (includeDate) {
            updateDateTexts();
            setDateSize(TEST_HOUR_SIZE * DATE_SIZE, 1f);

            dateBlock = DATE_GAP + chipHeight();
            totalMaxWidth = Math.max(totalMaxWidth, dateWidth() + (BASE_GAP * 4));
            totalMaxHeight += dateBlock;
        }

        // The weather takes a column on the right of the time
        boolean showWeather = weatherIcon != null || weatherText != null;
        float weatherIconSize = hourHeight * WEATHER_ICON;

        if (showWeather) {
            weatherPaint.setTextSize(TEST_HOUR_SIZE * WEATHER_TEXT);
            weatherPaint.setTextScaleX(1f);

            totalMaxWidth += BASE_GAP * 2 + weatherColumnWidth(weatherIconSize);
        }

        // The events, one line each, under the date
        if (!events.isEmpty()) {
            setEventSize(TEST_HOUR_SIZE * EVENT_SIZE, 1f);

            float eventsBlock = events.size() * (EVENT_GAP + eventLineHeight());
            dateBlock += eventsBlock;
            totalMaxHeight += eventsBlock;
        }

        float scaleX = viewWidth / totalMaxWidth;
        float scaleY = viewHeight / totalMaxHeight;
        float ratioXtoY = scaleX / scaleY;
        float layoutScale;
        float contentRight;

        // There are instances where micro gaps occur (i.e. the actual clock face
        // takes just a bit less space than the fully available space on an axis).
        // When that happens, a small scale factor can be applied to align the content
        // to the bounds.
        int backgroundAlpha = preferences.getInt(BACKGROUND_ALPHA_KEY, 0);
        if (Math.abs(ratioXtoY - 1f) > MIN_SCALING_RATIO_THRESHOLD || backgroundAlpha == 0) {
            float scale = Math.min(viewWidth / totalMaxWidth, viewHeight / totalMaxHeight);
            layoutScale = scale;

            hourPaint.setTextSize(TEST_HOUR_SIZE * scale);
            minutePaint.setTextSize(testMinuteSize * scale);
            amPmPaint.setTextSize(testAmPmSize * scale);

            float finalGap = BASE_GAP * scale;
            float finalPadding = BASE_GAP * 2f * scale;
            float finalContainerWidth = containerWidth * scale;
            float finalContainerHeight = containerHeight * scale;
            containerRadius = finalContainerHeight / 2f;

            hourPaint.getTextBounds("00", 0, 2, hourBounds);
            minutePaint.getTextBounds("00", 0, 2, minBounds);
            amPmPaint.getTextBounds("AM", 0, 2, amBounds);

            float finalContentWidth = totalMaxWidth * scale - (finalPadding * 2);
            float finalContentHeight = totalMaxHeight * scale - (finalPadding * 2);

            float startX = (viewWidth - finalContentWidth) / 2f;
            float startY = (viewHeight - finalContentHeight) / 2f;

            contentRect.set(
                    startX - finalPadding,
                    startY - finalPadding,
                    startX + finalContentWidth + finalPadding,
                    startY + finalContentHeight + finalPadding
            );

            hourDrawX = startX;
            hourDrawY = startY - hourBounds.top;
            contentRight = startX + finalContentWidth;

            float rightColX = hourDrawX + hourPaint.measureText("00") + finalGap;

            minuteDrawX = rightColX;
            minuteDrawY = startY - minBounds.top;

            if (isWideMode) {
                float amPmX = minuteDrawX + minutePaint.measureText("00") + finalGap;
                float stackTop = startY + (finalContentHeight - dateBlock * scale
                        - (finalContainerHeight * 2)) / 2f;

                amContainerRect.set(amPmX, stackTop, amPmX + finalContainerWidth,
                        stackTop + finalContainerHeight);
                pmContainerRect.set(amPmX, amContainerRect.bottom, amPmX + finalContainerWidth,
                        amContainerRect.bottom + finalContainerHeight);
            } else {
                float stackBottom = startY + hourBounds.height();
                float amPmTop = stackBottom - (finalContainerHeight * 2);

                amContainerRect.set(rightColX, amPmTop, rightColX + finalContainerWidth,
                        amPmTop + finalContainerHeight);
                pmContainerRect.set(rightColX, amContainerRect.bottom, rightColX
                        + finalContainerWidth, amContainerRect.bottom + finalContainerHeight);
            }

        } else {
            layoutScale = scaleY;

            hourPaint.setTextSize(TEST_HOUR_SIZE * scaleY);
            hourPaint.setTextScaleX(ratioXtoY);

            minutePaint.setTextSize(testMinuteSize * scaleY);
            minutePaint.setTextScaleX(ratioXtoY);

            amPmPaint.setTextSize(testAmPmSize * scaleY);
            amPmPaint.setTextScaleX(ratioXtoY);

            float finalGapX = BASE_GAP * scaleX;
            float finalPaddingX = BASE_GAP * 2f * scaleX;
            float finalPaddingY = BASE_GAP * 2f * scaleY;

            float finalContainerWidth = containerWidth * scaleX;
            float finalContainerHeight = containerHeight * scaleY;
            containerRadius = Math.min(finalContainerWidth, finalContainerHeight) / 2f;

            hourPaint.getTextBounds("00", 0, 2, hourBounds);
            minutePaint.getTextBounds("00", 0, 2, minBounds);
            amPmPaint.getTextBounds("AM", 0, 2, amBounds);

            float scaledHourWidth = hourPaint.measureText("00");
            float scaledMinWidth = minutePaint.measureText("00");

            contentRect.set(0, 0, viewWidth, viewHeight);

            hourDrawX = finalPaddingX;
            hourDrawY = finalPaddingY - hourBounds.top;
            contentRight = viewWidth - finalPaddingX;

            float rightColX = hourDrawX + scaledHourWidth + finalGapX;

            minuteDrawX = rightColX;
            minuteDrawY = finalPaddingY - minBounds.top;

            if (isWideMode) {
                float amPmX = minuteDrawX + scaledMinWidth + finalGapX;
                float stackTop = finalPaddingY + (totalMaxHeight * scaleY - (finalPaddingY * 2)
                        - dateBlock * scaleY - (finalContainerHeight * 2)) / 2f;

                amContainerRect.set(amPmX, stackTop, amPmX + finalContainerWidth,
                        stackTop + finalContainerHeight);
                pmContainerRect.set(amPmX, amContainerRect.bottom, amPmX + finalContainerWidth,
                        amContainerRect.bottom + finalContainerHeight);
            } else {
                float stackBottom = finalPaddingY + hourBounds.height();
                float amPmTop = stackBottom - (finalContainerHeight * 2);

                amContainerRect.set(rightColX, amPmTop, rightColX + finalContainerWidth,
                        amPmTop + finalContainerHeight);
                pmContainerRect.set(rightColX, amContainerRect.bottom, rightColX
                        + finalContainerWidth, amContainerRect.bottom + finalContainerHeight);
            }
        }

        float digitsTop = hourDrawY + hourBounds.top;
        float digitsBottom = hourDrawY + hourBounds.bottom;
        float textScaleX = hourPaint.getTextScaleX();

        weatherRect.setEmpty();
        if (showWeather) {
            weatherPaint.setTextSize(TEST_HOUR_SIZE * WEATHER_TEXT * layoutScale);
            weatherPaint.setTextScaleX(textScaleX);
            layoutWeather(contentRight, (digitsTop + digitsBottom) / 2f,
                    weatherIconSize * layoutScale, WEATHER_GAP * layoutScale);
        }

        float linesTop = digitsBottom;

        chipRect.setEmpty();
        dateRect.setEmpty();
        if (includeDate) {
            setDateSize(TEST_HOUR_SIZE * DATE_SIZE * layoutScale, textScaleX);
            layoutDate(hourDrawX, digitsBottom + DATE_GAP * layoutScale);

            dateRect.set(hourDrawX, chipRect.top, chipRect.right, chipRect.bottom);
            linesTop = chipRect.bottom;
        }

        layoutEvents(hourDrawX, contentRight, linesTop, layoutScale, textScaleX);

        outlinePaint.setStrokeWidth(Measurements.dpToPx(1.5f));

        pillBackgroundRect.set(
                amContainerRect.left,
                amContainerRect.top,
                amContainerRect.right,
                pmContainerRect.bottom
        );

        // 12-hour clock: the pill is split into a label for AM or PM and the seconds under it
        float pillHeight = pillBackgroundRect.height();
        float periodHeight = pillHeight * PERIOD_SHARE;

        periodRect.set(pillBackgroundRect.left, pillBackgroundRect.top,
                pillBackgroundRect.right, pillBackgroundRect.top + periodHeight);
        secondsRect.set(pillBackgroundRect.left, periodRect.bottom + pillHeight * PERIOD_GAP,
                pillBackgroundRect.right, pillBackgroundRect.bottom);
        secondsRadius = containerRadius * secondsRect.height() / pillHeight;

        if (amBounds.height() > 0) {
            amPmPaint.setTextSize(amPmPaint.getTextSize()
                    * periodHeight * PERIOD_TEXT / amBounds.height());
            amPmPaint.getTextBounds("AM", 0, 2, amBounds);
        }

        periodTextX = periodRect.centerX();
        periodTextY = periodRect.centerY() - (amBounds.top + amBounds.bottom) / 2f;
    }

    @Override
    @SuppressLint("MissingSuperCall")
    public void draw(@NonNull Canvas canvas) {
        if (hourPaint == null) {
            return;
        }

        // Background
        float cornerRadius = Math.min(contentRect.width(), contentRect.height()) * 0.1f;
        float halfStroke = outlinePaint.getStrokeWidth() / 2f;
        RectF bgRect = new RectF(
                contentRect.left + halfStroke,
                contentRect.top + halfStroke,
                contentRect.right - halfStroke,
                contentRect.bottom - halfStroke
        );

        int alpha = preferences.getInt(BACKGROUND_ALPHA_KEY, 0);
        backgroundPaint.setAlpha(alpha);
        outlinePaint.setAlpha(alpha);

        canvas.drawRoundRect(
                bgRect,
                cornerRadius,
                cornerRadius,
                backgroundPaint
        );

        canvas.drawRoundRect(
                bgRect,
                cornerRadius,
                cornerRadius,
                outlinePaint
        );

        // Time compute
        calendar.setTimeInMillis(System.currentTimeMillis());
        boolean is24Hour = !preferences.getBoolean(IMPERIAL_KEY, Utils.isSystemUsingImperial(stario));

        int hour = is24Hour ? calendar.get(Calendar.HOUR_OF_DAY) : calendar.get(Calendar.HOUR);
        if (!is24Hour && hour == 0) {
            hour = 12;
        }

        int minute = calendar.get(Calendar.MINUTE);
        int second = calendar.get(Calendar.SECOND);
        int millisecond = calendar.get(Calendar.MILLISECOND);

        String hourStr = String.format(Locale.US, "%02d", hour);
        String minStr = String.format(Locale.US, "%02d", minute);

        // Time drawing
        outlinePaint.setAlpha(120);

        canvas.drawText(hourStr, hourDrawX, hourDrawY, hourPaint);
        outlinePaint.setTextSize(hourPaint.getTextSize());
        outlinePaint.setTypeface(hourPaint.getTypeface());
        outlinePaint.setTextScaleX(hourPaint.getTextScaleX());
        canvas.drawText(hourStr, hourDrawX, hourDrawY, outlinePaint);

        canvas.drawText(minStr, minuteDrawX, minuteDrawY, minutePaint);
        outlinePaint.setTextSize(minutePaint.getTextSize());
        outlinePaint.setTypeface(minutePaint.getTypeface());
        outlinePaint.setTextScaleX(minutePaint.getTextScaleX());
        canvas.drawText(minStr, minuteDrawX, minuteDrawY, outlinePaint);

        if (!chipRect.isEmpty()) {
            // A new day can make the date wider or narrower
            if (calendar.get(Calendar.DAY_OF_YEAR) != dateDay) {
                calculateLayout(getWidth(), getHeight());
            }

            float radius = chipRect.height() / 2f;

            canvas.drawText(weekday, weekdayX, dateBaseline, weekdayPaint);
            canvas.drawRoundRect(chipRect, radius, radius, chipPaint);
            canvas.drawText(day, chipTextX, dateBaseline, chipTextPaint);
        }

        if (weatherIcon != null && !weatherRect.isEmpty()) {
            weatherIcon.setBounds(weatherIconBounds);
            weatherIcon.draw(canvas);
        }

        if (weatherText != null && !weatherRect.isEmpty()) {
            canvas.drawText(weatherText, weatherTextX, weatherTextY, weatherPaint);
        }

        for (int index = 0; index < eventRects.size(); index++) {
            float baseline = eventBaselines.get(index);

            canvas.drawText(eventTimes.get(index), eventRects.get(index).left, baseline, eventTimePaint);
            canvas.drawText(eventTitles.get(index), 0, eventTitles.get(index).length(),
                    eventTitleX.get(index), baseline, eventTitlePaint);
        }

        // Seconds, under the AM/PM label on a 12-hour clock
        float progress = (second * 1000f + millisecond) / 60000f;

        pillBgPaint.setAlpha(255);

        if (is24Hour) {
            drawSeconds(canvas, pillBackgroundRect, containerRadius, progress);
        } else {
            float periodRadius = Math.min(periodRect.width(), periodRect.height()) / 2f;
            boolean isAm = calendar.get(Calendar.AM_PM) == Calendar.AM;

            canvas.drawRoundRect(periodRect, periodRadius, periodRadius, pillBgPaint);
            canvas.drawText(isAm ? "AM" : "PM", periodTextX, periodTextY, amPmPaint);

            drawSeconds(canvas, secondsRect, secondsRadius, progress);
        }

        postInvalidateOnAnimation();
    }

    /**
     * The part of the view the clock is drawn in.
     */
    public RectF getContentBounds() {
        return contentRect;
    }

    private void updateDateTexts() {
        calendar.setTimeInMillis(System.currentTimeMillis());
        dateDay = calendar.get(Calendar.DAY_OF_YEAR);

        long time = calendar.getTimeInMillis();
        Locale locale = Locale.getDefault();

        weekday = DateLabels.weekday(time, locale);
        day = DateLabels.day(time, locale);
    }

    private void setDateSize(float size, float scaleX) {
        weekdayPaint.setTextSize(size);
        weekdayPaint.setTextScaleX(scaleX);
        chipTextPaint.setTextSize(size);
        chipTextPaint.setTextScaleX(scaleX);
    }

    // As the chip of the Glance: padded by half the text size across, a tenth of it down
    private float chipPaddingX() {
        return chipTextPaint.getTextSize() * CHIP_PADDING_X * chipTextPaint.getTextScaleX();
    }

    private float chipPaddingY() {
        return chipTextPaint.getTextSize() * CHIP_PADDING_Y;
    }

    private float chipHeight() {
        Paint.FontMetrics metrics = chipTextPaint.getFontMetrics();

        return metrics.descent - metrics.ascent + chipPaddingY() * 2;
    }

    private float dateWidth() {
        return weekdayPaint.measureText(weekday) + chipTextPaint.measureText(day) + chipPaddingX() * 2;
    }

    private void layoutDate(float left, float top) {
        weekdayX = left;

        float chipLeft = left + weekdayPaint.measureText(weekday);
        chipRect.set(chipLeft, top, chipLeft + chipTextPaint.measureText(day) + chipPaddingX() * 2,
                top + chipHeight());

        chipTextX = chipLeft + chipPaddingX();
        dateBaseline = top + chipPaddingY() - chipTextPaint.getFontMetrics().ascent;
    }

    /**
     * The weather to show on the right of the time, or nothing to give its room back.
     */
    public void setWeather(@Nullable Drawable icon, @Nullable String temperature) {
        if (icon == weatherIcon && Objects.equals(temperature, weatherText)) {
            return;
        }

        weatherIcon = icon;
        weatherText = temperature;
        relayout();
    }

    /**
     * The coming events to list under the date, soonest first.
     */
    public void setEvents(@NonNull List<ClockEvent> events) {
        if (events.equals(this.events)) {
            return;
        }

        this.events = new ArrayList<>(events);
        relayout();
    }

    /**
     * What a touch at this place of the view lands on: {@link #TARGET_WEATHER},
     * {@link #TARGET_DATE}, the place of an event in the list given to {@link #setEvents},
     * or {@link #TARGET_TIME} for the rest.
     */
    public int targetAt(float x, float y) {
        float slop = Measurements.dpToPx(TOUCH_SLOP_DP);

        if (contains(weatherRect, x, y, slop)) {
            return TARGET_WEATHER;
        }

        for (int index = 0; index < eventRects.size(); index++) {
            if (contains(eventRects.get(index), x, y, slop / 2f)) {
                return index;
            }
        }

        if (contains(dateRect, x, y, slop / 2f)) {
            return TARGET_DATE;
        }

        return TARGET_TIME;
    }

    private static boolean contains(RectF rect, float x, float y, float slop) {
        return !rect.isEmpty() && x >= rect.left - slop && x <= rect.right + slop
                && y >= rect.top - slop && y <= rect.bottom + slop;
    }

    private float weatherColumnWidth(float iconSize) {
        float textWidth = weatherText != null ? weatherPaint.measureText(weatherText) : 0;

        return Math.max(weatherIcon != null ? iconSize : 0, textWidth);
    }

    // A column against the right edge, centred on the digits: the icon, the temperature under it
    private void layoutWeather(float right, float centerY, float iconSize, float gap) {
        Paint.FontMetrics metrics = weatherPaint.getFontMetrics();
        float textHeight = weatherText != null ? metrics.descent - metrics.ascent : 0;
        float iconHeight = weatherIcon != null ? iconSize : 0;
        float height = iconHeight + textHeight + (weatherIcon != null && weatherText != null ? gap : 0);
        float width = weatherColumnWidth(iconSize);
        float top = centerY - height / 2f;
        float centerX = right - width / 2f;

        weatherRect.set(right - width, top, right, top + height);
        weatherIconBounds.set(Math.round(centerX - iconHeight / 2f), Math.round(top),
                Math.round(centerX + iconHeight / 2f), Math.round(top + iconHeight));

        weatherTextX = centerX;
        weatherTextY = top + height - metrics.descent;
    }

    private void setEventSize(float size, float scaleX) {
        eventTimePaint.setTextSize(size);
        eventTimePaint.setTextScaleX(scaleX);
        eventTitlePaint.setTextSize(size);
        eventTitlePaint.setTextScaleX(scaleX);
    }

    private float eventLineHeight() {
        Paint.FontMetrics metrics = eventTitlePaint.getFontMetrics();

        return metrics.descent - metrics.ascent;
    }

    // One line per event: when it starts, then its title, cut to the width of the clock
    private void layoutEvents(float left, float right, float top, float scale, float scaleX) {
        eventRects.clear();
        eventTimes.clear();
        eventTitles.clear();
        eventTitleX.clear();
        eventBaselines.clear();

        if (events.isEmpty()) {
            return;
        }

        setEventSize(TEST_HOUR_SIZE * EVENT_SIZE * scale, scaleX);

        boolean twentyFourHours = !preferences.getBoolean(IMPERIAL_KEY, Utils.isSystemUsingImperial(stario));
        long now = System.currentTimeMillis();
        float lineHeight = eventLineHeight();
        float gap = EVENT_GAP * scale;
        float space = eventTitlePaint.measureText("  ");
        float ascent = eventTitlePaint.getFontMetrics().ascent;

        for (ClockEvent event : events) {
            top += gap;

            String time = DateLabels.eventTime(event.getBegin(), event.getAllDay(), now,
                    Locale.getDefault(), twentyFourHours, todayWord, tomorrowWord);
            float titleX = left + eventTimePaint.measureText(time) + space;
            CharSequence title = TextUtils.ellipsize(event.getTitle(), eventTitlePaint,
                    Math.max(0, right - titleX), TextUtils.TruncateAt.END);

            eventTimes.add(time);
            eventTitles.add(title);
            eventTitleX.add(titleX);
            eventBaselines.add(top - ascent);
            eventRects.add(new RectF(left, top, titleX + eventTitlePaint.measureText(title, 0, title.length()),
                    top + lineHeight));

            top += lineHeight;
        }
    }

    /**
     * Lays the clock out again, as after a change of its background.
     */
    public void relayout() {
        calculateLayout(getWidth(), getHeight());
        invalidate();
    }

    private void drawSeconds(Canvas canvas, RectF bounds, float cornerRadius, float progress) {
        SecondsStyle style = SecondsStyle.from(
                preferences.getString(SecondsStyle.PREFERENCE, null));
        if (style != secondsStyle) {
            secondsStyle = style;
            secondsRenderer = style.createRenderer();
        }

        secondsFrame.getBounds().set(bounds);
        secondsFrame.setCornerRadius(cornerRadius);
        secondsFrame.setProgress(progress);
        secondsFrame.setGravityAngle(gravityAngle);
        secondsFrame.setUptimeMillis(SystemClock.uptimeMillis());
        secondsFrame.setBackground(pillBgPaint);
        secondsFrame.setForeground(pillFgPaint);

        secondsRenderer.draw(canvas, secondsFrame);
    }
}
