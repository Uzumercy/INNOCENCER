package jp.uzu.innocencer;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Innocencer v0.5.2 - native Android touch-panel instrument.
 * No WebView / HTML: multi-touch panel, synth and MIDI recording are all native.
 */
public class MainActivity extends Activity {
    private static final int REQ_SAVE_MIDI = 1001;

    private final SynthEngine synth = new SynthEngine();
    private final MidiRecorder recorder = new MidiRecorder();
    private PanelView panel;
    private Button octaveLabel;
    private Button scaleButton;
    private Button guideButton;
    private Button waveButton;
    private Button recButton;
    private Button saveButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,
                WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        hideSystemUi();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.BLACK);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(0xFF0A1114);
        int barHeight = (int) (52 * getResources().getDisplayMetrics().density);
        root.addView(bar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, barHeight));

        panel = new PanelView();
        loadSettings();
        root.addView(panel, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        Button octDown = addButton(bar, "OCT -", new View.OnClickListener() {
            @Override public void onClick(View v) { shiftOctave(-12); }
        });
        octaveLabel = addButton(bar, "C4", null);
        Button octUp = addButton(bar, "OCT +", new View.OnClickListener() {
            @Override public void onClick(View v) { shiftOctave(12); }
        });
        scaleButton = addButton(bar, "SCALE: CHROMATIC", new View.OnClickListener() {
            @Override public void onClick(View v) {
                panel.allNotesOff();
                panel.majorScale = !panel.majorScale;
                scaleButton.setText(panel.majorScale ? "SCALE: MAJOR" : "SCALE: CHROMATIC");
                panel.invalidate();
            }
        });
        guideButton = addButton(bar, "GUIDE: ON", new View.OnClickListener() {
            @Override public void onClick(View v) {
                panel.guide = !panel.guide;
                guideButton.setText(panel.guide ? "GUIDE: ON" : "GUIDE: OFF");
                panel.invalidate();
            }
        });
        waveButton = addButton(bar, "WAVE: FM", new View.OnClickListener() {
            @Override public void onClick(View v) {
                panel.wave = (panel.wave + 1) % SynthEngine.WAVE_NAMES.length;
                waveButton.setText("WAVE: " + SynthEngine.WAVE_NAMES[panel.wave]);
            }
        });
        addButton(bar, "SETTING", new View.OnClickListener() {
            @Override public void onClick(View v) { showSettings(); }
        });
        recButton = addButton(bar, "● REC", new View.OnClickListener() {
            @Override public void onClick(View v) { toggleRecord(); }
        });
        saveButton = addButton(bar, "SAVE MIDI", new View.OnClickListener() {
            @Override public void onClick(View v) { saveMidi(); }
        });
        saveButton.setEnabled(false);
        saveButton.setAlpha(0.4f);

        setContentView(root);
    }

    private Button addButton(LinearLayout bar, String text, View.OnClickListener listener) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextSize(12);
        b.setTextColor(0xFF9BE8E2);
        b.setBackgroundColor(0xFF122026);
        b.setPadding(4, 0, 4, 0);
        b.setAllCaps(false);
        if (listener != null) b.setOnClickListener(listener);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.MATCH_PARENT, 1f);
        lp.setMargins(2, 4, 2, 4);
        bar.addView(b, lp);
        return b;
    }

    private void loadSettings() {
        SharedPreferences prefs = getSharedPreferences("innocencer", MODE_PRIVATE);
        panel.shapeSize = prefs.getFloat("shapeSize", 1.0f);
        panel.shapeThickness = prefs.getFloat("shapeThickness", 2.5f);
        panel.shapeCount = prefs.getInt("shapeCount", 3);
        panel.shapeDecayMs = prefs.getInt("shapeDecayMs2", 2400);
        panel.shapeSpeedPct = prefs.getInt("shapeSpeedPct", 70);
    }

    private void saveSettings() {
        getSharedPreferences("innocencer", MODE_PRIVATE).edit()
                .putFloat("shapeSize", panel.shapeSize)
                .putFloat("shapeThickness", panel.shapeThickness)
                .putInt("shapeCount", panel.shapeCount)
                .putInt("shapeDecayMs2", panel.shapeDecayMs)
                .putInt("shapeSpeedPct", panel.shapeSpeedPct)
                .apply();
    }

    private void showSettings() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        layout.setPadding(pad, pad / 2, pad, 0);

        // SIZE 40..250 %
        addSettingSlider(layout, "SIZE (図形の大きさ)", 40, 250,
                Math.round(panel.shapeSize * 100), "%",
                new SettingChange() {
                    @Override public void onChange(int value) {
                        panel.shapeSize = value / 100f;
                        saveSettings();
                        panel.invalidate();
                    }
                });
        // THICKNESS 1..10
        addSettingSlider(layout, "THICKNESS (線の太さ)", 1, 10,
                Math.round(panel.shapeThickness / 0.9f), "",
                new SettingChange() {
                    @Override public void onChange(int value) {
                        panel.shapeThickness = value * 0.9f;
                        saveSettings();
                        panel.invalidate();
                    }
                });
        // COUNT 1..8
        addSettingSlider(layout, "COUNT (図形の数)", 1, 8,
                panel.shapeCount, "",
                new SettingChange() {
                    @Override public void onChange(int value) {
                        panel.shapeCount = value;
                        saveSettings();
                        panel.invalidate();
                    }
                });
        // DECAY 600..6000 ms in 100 ms steps (slider 6..60)
        addSettingSlider(layout, "DECAY (広がって消える長さ)", 6, 60,
                panel.shapeDecayMs / 100, "00 ms",
                new SettingChange() {
                    @Override public void onChange(int value) {
                        panel.shapeDecayMs = value * 100;
                        saveSettings();
                        panel.invalidate();
                    }
                });

        // SPEED 10..200 % in 10% steps (slider 1..20): diffusion speed,
        // independent of DECAY (fade/respawn lifetime)
        addSettingSlider(layout, "SPEED (拡散速度)", 1, 20,
                panel.shapeSpeedPct / 10, "0 %",
                new SettingChange() {
                    @Override public void onChange(int value) {
                        panel.shapeSpeedPct = value * 10;
                        saveSettings();
                        panel.invalidate();
                    }
                });

        new AlertDialog.Builder(this)
                .setTitle("SETTING")
                .setView(layout)
                .setPositiveButton("CLOSE", null)
                .setNeutralButton("RESET", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        panel.shapeSize = 1.0f;
                        panel.shapeThickness = 2.5f;
                        panel.shapeCount = 3;
                        panel.shapeDecayMs = 2400;
                        panel.shapeSpeedPct = 70;
                        saveSettings();
                        panel.invalidate();
                    }
                })
                .show();
    }

    private interface SettingChange {
        void onChange(int value);
    }

    private void addSettingSlider(LinearLayout layout, String label,
                                  final int min, int max, int initial,
                                  final String suffix, final SettingChange change) {
        final TextView text = new TextView(this);
        text.setText(label + ": " + initial + suffix);
        text.setTextSize(15);
        layout.addView(text);
        SeekBar seek = new SeekBar(this);
        seek.setMax(max - min);
        seek.setProgress(clamp(initial, min, max) - min);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress,
                                                  boolean fromUser) {
                int value = min + progress;
                text.setText(label + ": " + value + suffix);
                change.onChange(value);
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });
        layout.addView(seek);
    }

    private void shiftOctave(int delta) {
        panel.allNotesOff();
        panel.baseNote = clamp(panel.baseNote + delta, 24, 84);
        octaveLabel.setText(noteName(panel.baseNote));
        panel.invalidate();
    }

    private void toggleRecord() {
        if (recorder.isRecording()) {
            recorder.stop();
            recButton.setText("● REC");
            recButton.setTextColor(0xFF9BE8E2);
            boolean has = recorder.noteCount() > 0;
            saveButton.setEnabled(has);
            saveButton.setAlpha(has ? 1f : 0.4f);
            Toast.makeText(this, has ? "Recorded " + recorder.noteCount() + " notes"
                    : "No notes recorded", Toast.LENGTH_SHORT).show();
        } else {
            recorder.start();
            recButton.setText("■ STOP");
            recButton.setTextColor(0xFFFF6B6B);
            saveButton.setEnabled(false);
            saveButton.setAlpha(0.4f);
        }
    }

    private void saveMidi() {
        if (recorder.noteCount() == 0) return;
        String stamp = new SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(new Date());
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("audio/midi");
        intent.putExtra(Intent.EXTRA_TITLE, "Innocencer_" + stamp + ".mid");
        startActivityForResult(intent, REQ_SAVE_MIDI);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_SAVE_MIDI || resultCode != RESULT_OK || data == null) return;
        Uri uri = data.getData();
        if (uri == null) return;
        try {
            OutputStream out = getContentResolver().openOutputStream(uri);
            if (out == null) throw new IllegalStateException("no output stream");
            out.write(recorder.buildFile());
            out.close();
            Toast.makeText(this, "MIDI saved", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, "Save failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        hideSystemUi();
        synth.start();
    }

    @Override
    protected void onPause() {
        if (panel != null) panel.allNotesOff();
        synth.stop();
        super.onPause();
    }

    private void hideSystemUi() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }

    static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }
    static float clampF(float v, float lo, float hi) { return Math.max(lo, Math.min(hi, v)); }

    static String noteName(int note) {
        String[] names = {"C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B"};
        return names[((note % 12) + 12) % 12] + (note / 12 - 1);
    }

    // ---------------------------------------------------------------- panel

    private class PanelView extends View {
        int baseNote = 60; // C4
        boolean majorScale = false;
        boolean guide = true;
        int wave = SynthEngine.WAVE_FM;
        float shapeSize = 1.0f;
        float shapeThickness = 2.5f;
        int shapeCount = 3;
        int shapeDecayMs = 2400;
        int shapeSpeedPct = 70;

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Random random = new Random();
        private final Map<Integer, Pointer> pointers = new HashMap<>();
        private final List<Shape> shapes = new ArrayList<>();
        private String lastNoteName = "";
        private int nextChannel = 0;

        PanelView() {
            super(MainActivity.this);
            setBackgroundColor(0xFF04070A);
        }

        private class Pointer {
            int id, note, channel, velocity;
            float startX, startY, x, y;
            float bend, mod;
            // shapes are tracked in the panel-wide list by owner id
        }

        // Reference behavior (Innocence 3DPV and the early ano-gakki apps):
        // a geometric shape is born at the touch point, rotates while
        // expanding across the whole panel, gradually fades, and keeps
        // expanding after release until it disappears.
        private class Shape {
            static final int TRIANGLE = 0;
            static final int SQUARE = 1;
            static final int CIRCLE = 2;
            static final int LINE = 3;
            static final int TYPE_COUNT = 4;

            int ownerId;
            float cx, cy;
            int type;
            float rot0;
            float dir;
            long birth;
        }

        private int stripCount() { return majorScale ? 15 : 25; }

        private int noteForStrip(int idx) {
            if (!majorScale) return baseNote + idx;
            int[] deg = {0, 2, 4, 5, 7, 9, 11};
            return baseNote + (idx / 7) * 12 + deg[idx % 7];
        }

        void allNotesOff() {
            for (Pointer p : pointers.values()) {
                synth.noteOff(p.id);
                recorder.noteOff(p.channel, p.note);
            }
            pointers.clear();
            invalidate();
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            int action = event.getActionMasked();
            int index = event.getActionIndex();
            if (action == MotionEvent.ACTION_DOWN) {
                requestUnbufferedDispatch(event);
            }
            switch (action) {
                case MotionEvent.ACTION_DOWN:
                case MotionEvent.ACTION_POINTER_DOWN:
                    startPointer(event.getPointerId(index),
                            event.getX(index), event.getY(index));
                    break;
                case MotionEvent.ACTION_MOVE:
                    for (int i = 0; i < event.getPointerCount(); i++) {
                        movePointer(event.getPointerId(i), event.getX(i), event.getY(i));
                    }
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_POINTER_UP:
                    endPointer(event.getPointerId(index));
                    break;
                case MotionEvent.ACTION_CANCEL:
                    allNotesOff();
                    break;
                default:
                    break;
            }
            invalidate();
            return true;
        }

        private void startPointer(int id, float x, float y) {
            if (pointers.containsKey(id) || getWidth() == 0) return;
            float stripW = (float) getWidth() / stripCount();
            int strip = clamp((int) (x / stripW), 0, stripCount() - 1);
            Pointer p = new Pointer();
            p.id = id;
            p.note = clamp(noteForStrip(strip), 0, 127);
            p.channel = nextChannel;
            nextChannel = (nextChannel + 1) % 8;
            p.startX = p.x = x;
            p.startY = p.y = y;
            p.mod = clampF(1f - y / Math.max(1, getHeight()), 0f, 1f);
            p.velocity = clamp((int) (58 + p.mod * 69), 1, 127);
            p.bend = 0f;
            long now = System.currentTimeMillis();
            for (int i = 0; i < Math.max(1, shapeCount); i++) {
                Shape shape = new Shape();
                shape.ownerId = id;
                shape.cx = x;
                shape.cy = y;
                shape.type = random.nextInt(Shape.TYPE_COUNT);
                shape.rot0 = random.nextFloat() * (float) Math.PI * 2f;
                shape.dir = random.nextBoolean() ? 1f : -1f;
                // stagger phases so COUNT shapes are evenly spread
                // through their expansion cycle
                shape.birth = now - (long) (shapeDecayMs * (float) i
                        / Math.max(1, shapeCount));
                shapes.add(shape);
            }
            pointers.put(id, p);
            lastNoteName = noteName(p.note);
            synth.noteOn(id, p.note, p.velocity, wave, p.mod);
            recorder.noteOn(p.channel, p.note, p.velocity);
            recorder.modulation(p.channel, p.mod);
        }

        private void movePointer(int id, float x, float y) {
            Pointer p = pointers.get(id);
            if (p == null) return;
            p.x = x;
            p.y = y;
            float stripW = (float) getWidth() / stripCount();
            p.bend = clampF((x - p.startX) / stripW, -4f, 4f);
            p.mod = clampF(1f - y / Math.max(1, getHeight()), 0f, 1f);
            synth.bend(id, p.bend);
            synth.modulation(id, p.mod);
            recorder.bend(p.channel, p.bend);
            recorder.modulation(p.channel, p.mod);
        }

        private void endPointer(int id) {
            Pointer p = pointers.remove(id);
            if (p == null) return;
            synth.noteOff(id);
            recorder.noteOff(p.channel, p.note);
            // shapes keep expanding and fading after release
        }


        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth(), h = getHeight();
            if (w == 0 || h == 0) return;
            float stripW = (float) w / stripCount();

            // active strip highlight
            for (Pointer p : pointers.values()) {
                int strip = stripForNote(p.note);
                if (strip >= 0) {
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(0xFF0E3A3E);
                    canvas.drawRect(strip * stripW, 0, (strip + 1) * stripW, h, paint);
                }
            }

            if (guide) {
                for (int i = 0; i < stripCount(); i++) {
                    int note = noteForStrip(i);
                    int pc = ((note % 12) + 12) % 12;
                    boolean black = pc == 1 || pc == 3 || pc == 6 || pc == 8 || pc == 10;
                    if (black) {
                        paint.setStyle(Paint.Style.FILL);
                        paint.setColor(0xFF0A0F12);
                        canvas.drawRect(i * stripW, 0, (i + 1) * stripW, h * 0.62f, paint);
                    }
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(pc == 0 ? 2f : 1f);
                    paint.setColor(pc == 0 ? 0xFF2E7D84 : 0xFF17333A);
                    canvas.drawLine(i * stripW, 0, i * stripW, h, paint);
                    paint.setStyle(Paint.Style.FILL);
                    paint.setTextSize(22f);
                    paint.setTextAlign(Paint.Align.CENTER);
                    paint.setColor(pc == 0 ? 0xFF7FD8D2 : 0xFF39666E);
                    canvas.drawText(noteName(note), (i + 0.5f) * stripW, h - 14f, paint);
                }
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(1f);
                paint.setColor(0xFF17333A);
                canvas.drawLine(0, h * 0.62f, w, h * 0.62f, paint);
            }

            // small tick marks along the top edge, as on the reference panel
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.5f);
            paint.setColor(0xFF2E7D84);
            for (int i = 0; i <= stripCount(); i++) {
                float tx = i * stripW;
                canvas.drawLine(tx, 0, tx, i % 7 == 0 ? 16f : 9f, paint);
            }

            // big faint note name
            if (!lastNoteName.isEmpty()) {
                paint.setStyle(Paint.Style.FILL);
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setTextSize(h * 0.34f);
                paint.setColor(0x1438D6CC);
                canvas.drawText(lastNoteName, w / 2f, h * 0.58f, paint);
            }

            // Rotating, expanding shapes (Innocence 3DPV reference):
            // born at the touch point, grow across the whole panel while
            // rotating, fade as they grow, continue after release.
            long now = System.currentTimeMillis();
            float maxR = Math.max(w, h) * 0.72f * shapeSize;
            Iterator<Shape> it = shapes.iterator();
            while (it.hasNext()) {
                Shape shape = it.next();
                float expandMs = 240000f / Math.max(10, shapeSpeedPct);
                float lifeMs = Math.max(shapeDecayMs, expandMs);
                float progress = (now - shape.birth) / lifeMs;
                if (progress >= 1f) {
                    Pointer owner = pointers.get(shape.ownerId);
                    if (owner == null) { it.remove(); continue; }
                    // held: next shape is born at the current finger position
                    shape.birth = now;
                    shape.cx = owner.x;
                    shape.cy = owner.y;
                    shape.type = (shape.type + 1 + random.nextInt(2))
                            % Shape.TYPE_COUNT;
                    shape.rot0 = random.nextFloat() * (float) Math.PI * 2f;
                    shape.dir = random.nextBoolean() ? 1f : -1f;
                    progress = 0f;
                }
                if (progress < 0f) continue;
                float expandProgress = Math.min(1f,
                        (now - shape.birth) / expandMs);
                float eased = 1f - (float) Math.pow(1f - expandProgress, 2);
                float r = 30f + (maxR - 30f) * eased;
                int alpha = (int) (230 * Math.pow(1f - progress, 0.8));
                // rotation follows elapsed time (not capped expansion),
                // so the shape keeps rotating while it fades out
                float rot = shape.rot0 + shape.dir
                        * ((now - shape.birth) / expandMs) * 1.2f;
                drawShape(canvas, shape, r, rot, alpha);
            }

            // active pointers
            for (Pointer p : pointers.values()) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(3f);
                paint.setColor(0xFF7FF2E4);
                canvas.drawCircle(p.x, p.y, 26f, paint);
                paint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(p.x, p.y, 6f, paint);
            }

            if (!shapes.isEmpty() || !pointers.isEmpty()) {
                postInvalidateDelayed(16);
            }
        }

        private int stripForNote(int note) {
            for (int i = 0; i < stripCount(); i++) {
                if (noteForStrip(i) == note) return i;
            }
            return -1;
        }

        private void shapeStroke(Canvas canvas, Path path, int alpha) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(shapeThickness + 6f);
            paint.setColor(Color.argb(alpha / 6, 110, 242, 214));
            canvas.drawPath(path, paint);
            paint.setStrokeWidth(shapeThickness);
            paint.setColor(Color.argb(alpha, 120, 242, 214));
            canvas.drawPath(path, paint);
        }

        private void drawShape(Canvas canvas, Shape shape, float r,
                               float rot, int alpha) {
            if (alpha <= 0) return;
            Path path = new Path();
            switch (shape.type) {
                case Shape.TRIANGLE:
                case Shape.SQUARE: {
                    int sides = shape.type == Shape.TRIANGLE ? 3 : 4;
                    for (int i = 0; i < sides; i++) {
                        double a = rot + i * 2.0 * Math.PI / sides;
                        float x = shape.cx + (float) Math.cos(a) * r;
                        float y = shape.cy + (float) Math.sin(a) * r;
                        if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
                    }
                    path.close();
                    break;
                }
                case Shape.CIRCLE:
                    path.addCircle(shape.cx, shape.cy, r, Path.Direction.CW);
                    break;
                default: { // LINE through the center, rotating as it grows
                    float dx = (float) Math.cos(rot) * r;
                    float dy = (float) Math.sin(rot) * r;
                    path.moveTo(shape.cx - dx, shape.cy - dy);
                    path.lineTo(shape.cx + dx, shape.cy + dy);
                    break;
                }
            }
            shapeStroke(canvas, path, alpha);
        }
    }

    // ---------------------------------------------------------------- synth

    static final class SynthEngine {
        static final int WAVE_FM = 0;
        static final String[] WAVE_NAMES = {"FM", "SAW", "SQUARE", "SINE"};
        private static final int SAMPLE_RATE = 44100;

        private final Map<Integer, Voice> voices = new HashMap<>();
        private AudioTrack track;
        private Thread thread;
        private volatile boolean running = false;
        private final float[] delay = new float[(int) (SAMPLE_RATE * 0.28f)];
        private int delayPos = 0;

        private static class Voice {
            int note, wave;
            float gain, bend, mod, alpha, filterState;
            double phase, modPhase, phaseInc, modInc;
            float env;
            float releaseInc = 1f / (0.13f * SAMPLE_RATE);
            int stage; // 0 attack, 1 sustain, 2 release
        }

        synchronized void start() {
            if (running) return;
            int minBuf = AudioTrack.getMinBufferSize(SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
            track = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build())
                    .setAudioFormat(new AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build())
                    .setBufferSizeInBytes(Math.max(minBuf, 1024))
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                    .build();
            running = true;
            track.play();
            thread = new Thread(new Runnable() {
                @Override public void run() { renderLoop(); }
            }, "innocencer-synth");
            thread.setPriority(Thread.MAX_PRIORITY);
            thread.start();
        }

        synchronized void stop() {
            running = false;
            synchronized (voices) { voices.clear(); }
            if (track != null) {
                try { track.stop(); } catch (IllegalStateException ignored) {}
                track.release();
                track = null;
            }
            thread = null;
        }

        void noteOn(int id, int note, int velocity, int wave, float mod) {
            Voice v = new Voice();
            v.note = note;
            v.wave = wave;
            v.gain = (0.30f + 0.70f * velocity / 127f) * 0.36f;
            v.mod = mod;
            v.alpha = alphaFor(mod);
            v.env = 0f;
            v.stage = 0;
            updateIncrements(v);
            synchronized (voices) {
                // Choke older voices of the same pitch so rapid retriggers
                // speak cleanly instead of piling up / phase-cancelling.
                for (Map.Entry<Integer, Voice> e : voices.entrySet()) {
                    Voice old = e.getValue();
                    if (e.getKey() != id && old.note == note && old.stage != 2) {
                        old.stage = 2;
                        old.releaseInc = 1f / (0.02f * SAMPLE_RATE);
                    }
                }
                voices.put(id, v);
            }
        }

        private void updateIncrements(Voice v) {
            double freq = 440.0 * Math.pow(2.0, (v.note - 69 + v.bend) / 12.0);
            v.phaseInc = 2.0 * Math.PI * freq / SAMPLE_RATE;
            v.modInc = v.phaseInc * 2.0;
        }

        void noteOff(int id) {
            synchronized (voices) {
                Voice v = voices.get(id);
                if (v != null) v.stage = 2;
            }
        }

        void bend(int id, float bend) {
            synchronized (voices) {
                Voice v = voices.get(id);
                if (v != null) {
                    v.bend = bend;
                    updateIncrements(v);
                }
            }
        }

        void modulation(int id, float mod) {
            synchronized (voices) {
                Voice v = voices.get(id);
                if (v != null) {
                    v.mod = mod;
                    v.alpha = alphaFor(mod);
                }
            }
        }

        private float alphaFor(float mod) {
            double cutoff = 800.0 * Math.pow(9.0, mod); // 800..7200 Hz
            return (float) (1.0 - Math.exp(-2.0 * Math.PI * cutoff / SAMPLE_RATE));
        }

        private void renderLoop() {
            short[] buffer = new short[256];
            List<Voice> snapshot = new ArrayList<>();
            while (running) {
                synchronized (voices) {
                    snapshot.clear();
                    snapshot.addAll(voices.values());
                }
                for (int i = 0; i < buffer.length; i++) {
                    float mix = 0f;
                    for (int j = 0; j < snapshot.size(); j++) {
                        mix += renderVoice(snapshot.get(j));
                    }
                    float delayed = delay[delayPos];
                    float out = mix + delayed * 0.14f;
                    delay[delayPos] = mix + delayed * 0.28f;
                    delayPos = (delayPos + 1) % delay.length;
                    float clipped = out / (1f + Math.abs(out));
                    buffer[i] = (short) clamp((int) (clipped * 30000f), -32767, 32767);
                }
                AudioTrack t = track;
                if (t == null) break;
                t.write(buffer, 0, buffer.length);
                synchronized (voices) {
                    Iterator<Map.Entry<Integer, Voice>> it =
                            voices.entrySet().iterator();
                    while (it.hasNext()) {
                        Voice v = it.next().getValue();
                        if (v.stage == 2 && v.env <= 0.001f) it.remove();
                    }
                }
            }
        }

        private float renderVoice(Voice v) {
            // envelope
            if (v.stage == 0) {
                v.env += 1f / (0.002f * SAMPLE_RATE);
                if (v.env >= 1f) { v.env = 1f; v.stage = 1; }
            } else if (v.stage == 1) {
                v.env += (0.68f - v.env) * 0.0006f;
            } else {
                v.env -= v.releaseInc;
                if (v.env < 0f) v.env = 0f;
            }

            v.phase += v.phaseInc;
            if (v.phase > 2.0 * Math.PI) v.phase -= 2.0 * Math.PI;
            v.modPhase += v.modInc;
            if (v.modPhase > 2.0 * Math.PI) v.modPhase -= 2.0 * Math.PI;

            double sample;
            switch (v.wave) {
                case 1: // saw
                    sample = v.phase / Math.PI - 1.0;
                    break;
                case 2: // square
                    sample = Math.sin(v.phase) >= 0 ? 0.7 : -0.7;
                    break;
                case 3: // sine + harmonic
                    sample = Math.sin(v.phase) + 0.25 * Math.sin(v.phase * 2.0);
                    break;
                default: // FM
                    sample = Math.sin(v.phase
                            + 2.4 * v.env * Math.sin(v.modPhase));
                    break;
            }

            float x = (float) sample * v.env * v.gain;
            v.filterState += v.alpha * (x - v.filterState);
            return v.filterState;
        }
    }

    // ------------------------------------------------------------- recorder

    static final class MidiRecorder {
        private final List<MidiFileWriter.Event> events = new ArrayList<>();
        private final Set<Integer> activeNotes = new HashSet<>();
        private final Map<Integer, Integer> lastBend = new HashMap<>();
        private final Map<Integer, Integer> lastMod = new HashMap<>();
        private boolean recording = false;
        private long startNanos = 0;
        private int order = 0;
        private int noteCount = 0;

        boolean isRecording() { return recording; }
        int noteCount() { return noteCount; }

        void start() {
            events.clear();
            activeNotes.clear();
            lastBend.clear();
            lastMod.clear();
            order = 0;
            noteCount = 0;
            startNanos = System.nanoTime();
            recording = true;
            // Pitch-bend sensitivity = +/-4 semitones on channels 0..7 (RPN 0)
            for (int ch = 0; ch < 8; ch++) {
                add(0, new byte[]{(byte) (0xB0 | ch), 101, 0});
                add(0, new byte[]{(byte) (0xB0 | ch), 100, 0});
                add(0, new byte[]{(byte) (0xB0 | ch), 6, 4});
                add(0, new byte[]{(byte) (0xB0 | ch), 38, 0});
                add(0, new byte[]{(byte) (0xB0 | ch), 101, 127});
                add(0, new byte[]{(byte) (0xB0 | ch), 100, 127});
            }
        }

        void stop() {
            if (!recording) return;
            long tick = currentTick();
            for (int key : activeNotes) {
                int ch = key / 128, note = key % 128;
                add(tick, new byte[]{(byte) (0x80 | ch), (byte) note, 0});
            }
            activeNotes.clear();
            recording = false;
        }

        void noteOn(int ch, int note, int velocity) {
            if (!recording) return;
            add(currentTick(), new byte[]{(byte) (0x90 | ch), (byte) note, (byte) velocity});
            activeNotes.add(ch * 128 + note);
            noteCount++;
        }

        void noteOff(int ch, int note) {
            if (!recording) return;
            if (!activeNotes.remove(ch * 128 + note)) return;
            add(currentTick(), new byte[]{(byte) (0x80 | ch), (byte) note, 0});
        }

        void bend(int ch, float bendSemitones) {
            if (!recording) return;
            int value = clamp((int) Math.round(8192 + bendSemitones / 4.0 * 8191), 0, 16383);
            Integer last = lastBend.get(ch);
            if (last != null && Math.abs(last - value) < 24) return;
            lastBend.put(ch, value);
            add(currentTick(), new byte[]{(byte) (0xE0 | ch),
                    (byte) (value & 0x7F), (byte) ((value >> 7) & 0x7F)});
        }

        void modulation(int ch, float mod) {
            if (!recording) return;
            int value = clamp(Math.round(mod * 127f), 0, 127);
            Integer last = lastMod.get(ch);
            if (last != null && Math.abs(last - value) < 2) return;
            lastMod.put(ch, value);
            add(currentTick(), new byte[]{(byte) (0xB0 | ch), 1, (byte) value});
        }

        byte[] buildFile() {
            return MidiFileWriter.build(events);
        }

        private long currentTick() {
            double seconds = (System.nanoTime() - startNanos) / 1_000_000_000.0;
            return Math.round(seconds * MidiFileWriter.PPQ * 2.0); // 120 BPM
        }

        private void add(long tick, byte[] data) {
            events.add(new MidiFileWriter.Event(tick, data, order++));
        }
    }
}
