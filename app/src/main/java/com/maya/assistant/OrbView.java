package com.maya.assistant;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

import java.util.Random;

/** Maya ka chamakta hua gola - state ke hisaab se rang aur raftaar badalta hai. */
public class OrbView extends View {

    public static final int IDLE = 0, LISTENING = 1, THINKING = 2, SPEAKING = 3;
    private static final int[] COLORS = {0xFFFF6FAE, 0xFF4DFF9A, 0xFFFFC65C, 0xFF3FE0FF};
    private static final int GOLD = 0xFFFFC65C;

    private int state = IDLE;
    private float angle = 0f, pulse = 0f;
    private float level = 0f;
    private final float[] wave = new float[40];
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Random rnd = new Random();

    public OrbView(Context c) {
        super(c);
    }

    public void setState(int s) {
        state = s;
    }

    public void setLevel(float l) {
        level = Math.max(level, Math.min(1f, l));
    }

    private static int alpha(int color, float a) {
        return Color.argb((int) (255 * a), Color.red(color), Color.green(color), Color.blue(color));
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        float w = getWidth(), h = getHeight();
        float cx = w / 2f, cy = h / 2f;
        float R = Math.min(w, h) * 0.42f;
        int col = COLORS[state];
        float[] speeds = {0.5f, 1.6f, 4f, 1.1f};
        angle = (angle + speeds[state]) % 360f;
        pulse += (state == LISTENING || state == SPEAKING) ? 0.15f : 0.04f;
        float p = (float) (Math.sin(pulse) + 1) / 2f;
        boolean active = state == LISTENING || state == SPEAKING;

        // awaaz ki lehrein
        System.arraycopy(wave, 1, wave, 0, wave.length - 1);
        float lv = level > 0.05f ? level : (active ? 0.15f + rnd.nextFloat() * 0.3f : 0.04f);
        wave[wave.length - 1] = active ? lv * (0.6f + rnd.nextFloat() * 0.4f) : 0.04f;
        level *= 0.85f;

        // glow
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new RadialGradient(cx, cy, R * 1.15f,
                new int[]{alpha(col, 0.35f), alpha(col, 0.08f), Color.TRANSPARENT},
                new float[]{0f, 0.6f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, R * 1.15f, paint);
        paint.setShader(null);

        // bahar ka daira
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2f);
        paint.setColor(alpha(col, 0.25f));
        c.drawCircle(cx, cy, R, paint);

        // ghoomte arcs
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(R * 0.035f);
        paint.setColor(col);
        float r1 = R * 0.93f;
        rect.set(cx - r1, cy - r1, cx + r1, cy + r1);
        for (int i = 0; i < 6; i++) c.drawArc(rect, angle + i * 60, 34, false, paint);

        // ticks
        paint.setStrokeWidth(R * 0.02f);
        for (int i = 0; i < 36; i++) {
            double a = Math.toRadians(-angle * 0.4 + i * 10);
            float a1 = R * 0.76f, a2 = R * (i % 3 == 0 ? 0.86f : 0.81f);
            paint.setColor(i % 3 == 0 ? GOLD : alpha(col, 0.35f));
            c.drawLine(cx + a1 * (float) Math.cos(a), cy + a1 * (float) Math.sin(a),
                    cx + a2 * (float) Math.cos(a), cy + a2 * (float) Math.sin(a), paint);
        }

        // andar ke arcs
        paint.setColor(col);
        paint.setStrokeWidth(R * 0.06f);
        float r2 = R * 0.64f;
        rect.set(cx - r2, cy - r2, cx + r2, cy + r2);
        for (int i = 0; i < 3; i++) c.drawArc(rect, -angle * 1.4f + i * 120, 70, false, paint);

        // lehrein
        paint.setStrokeWidth(R * 0.035f);
        for (int i = 0; i < wave.length; i++) {
            double a = Math.toRadians(i * 360.0 / wave.length + angle);
            float b1 = R * 0.46f, b2 = b1 + R * 0.16f * wave[i];
            c.drawLine(cx + b1 * (float) Math.cos(a), cy + b1 * (float) Math.sin(a),
                    cx + b2 * (float) Math.cos(a), cy + b2 * (float) Math.sin(a), paint);
        }

        // sochte waqt nuqte
        if (state == THINKING) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(GOLD);
            for (int i = 0; i < 3; i++) {
                double a = Math.toRadians(angle * 3 + i * 120);
                c.drawCircle(cx + R * 0.55f * (float) Math.cos(a), cy + R * 0.55f * (float) Math.sin(a),
                        R * 0.035f, paint);
            }
        }

        // core
        paint.setStyle(Paint.Style.FILL);
        float core = R * (0.30f + 0.05f * p + (state != IDLE ? 0.06f * wave[wave.length - 1] : 0f));
        paint.setShader(new RadialGradient(cx, cy, core,
                new int[]{Color.WHITE, col, alpha(col, 0.5f), 0xFF1A0820},
                new float[]{0f, 0.35f, 0.7f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, core, paint);
        paint.setShader(null);

        postInvalidateOnAnimation();
    }
}
