package com.example.jogodasformas;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

public class ShapesGameView extends View {

    private static class ShapeItem {
        int type; // 0: Círculo, 1: Quadrado, 2: Triângulo, 3: Estrela, 4: Coração, 5: Losango
        int color;
        float startX, startY;
        float currentX, currentY;
        float targetX, targetY;
        boolean matched = false;
        float bounceScale = 1.0f;
    }

    private static class Particle {
        float x, y;
        float vx, vy;
        float size;
        float rotation, vRot;
        int color;
        int alpha = 255;
        boolean isStar;
        boolean isConfetti;
    }

    private static class Balloon {
        float x, y;
        float vy;
        float swayPhase;
        float radius;
        int color;
        boolean popped = false;
    }

    private final List<ShapeItem> items = new ArrayList<>();
    private final List<Particle> particles = new ArrayList<>();
    private final List<Balloon> balloons = new ArrayList<>();

    private ShapeItem draggedItem = null;
    private float touchOffsetX, touchOffsetY;

    private final Paint shapePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bgPaint = new Paint();
    private final Paint effectPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rayPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint facePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final GameSoundManager soundManager = new GameSoundManager();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random random = new Random();

    private float shapeRadius;
    private float snapToleranceFactor = 1.30f; // Tolerância de encaixe ajustada por nível
    private int levelsCompleted = 0;

    // Estado da celebração de fim de nível
    private boolean isCelebrating = false;
    private long celebrationStartTime = 0;
    private static final long CELEBRATION_DURATION_MS = 2800;
    private Bitmap customRewardBitmap = null;

    // Cores vibrantes para as formas e confetes
    private final int[] shapeColors = {
            Color.parseColor("#FF5252"), // Vermelho
            Color.parseColor("#2979FF"), // Azul
            Color.parseColor("#FFC400"), // Amarelo
            Color.parseColor("#00E676"), // Verde
            Color.parseColor("#E040FB"), // Roxo
            Color.parseColor("#FF6D00")  // Laranja
    };

    // Cores pastel suaves para alternar o fundo a cada fase
    private final int[] pastelBackgrounds = {
            Color.parseColor("#E3F2FD"), // Azul céu suave
            Color.parseColor("#F3E5F5"), // Lilás suave
            Color.parseColor("#E8F5E9"), // Verde menta suave
            Color.parseColor("#FFF8E1"), // Creme suave
            Color.parseColor("#FCE4EC")  // Rosa claro suave
    };

    public ShapesGameView(Context context) {
        this(context, null);
    }

    public ShapesGameView(Context context, AttributeSet attrs) {
        super(context, attrs);
        shadowPaint.setColor(Color.parseColor("#B0BEC5"));
        shadowPaint.setStyle(Paint.Style.FILL);
        bgPaint.setColor(pastelBackgrounds[0]);

        rayPaint.setColor(Color.parseColor("#66FFF59D"));
        rayPaint.setStyle(Paint.Style.FILL);

        facePaint.setColor(Color.parseColor("#3E2723"));
        facePaint.setStyle(Paint.Style.STROKE);
        facePaint.setStrokeCap(Paint.Cap.ROUND);

        textPaint.setColor(Color.parseColor("#FF8F00"));
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setFakeBoldText(true);

        int resId = context.getResources().getIdentifier(
                "recompensa", "drawable", context.getPackageName());
        if (resId != 0) {
            customRewardBitmap = BitmapFactory.decodeResource(context.getResources(), resId);
        }
    }

    private void setupLevel(int w, int h) {
        if (w <= 0 || h <= 0) return;

        items.clear();
        balloons.clear();
        isCelebrating = false;

        // Alterna a cor suave do fundo conforme o progresso
        bgPaint.setColor(pastelBackgrounds[levelsCompleted % pastelBackgrounds.length]);

        // Define quantidade de formas, precisão e modo monocromático conforme as estrelas
        int shapeCount;
        boolean singleColorChallenge = false;

        if (levelsCompleted < 2) {
            shapeCount = 3;              // 0-1 estrelas: Círculo, Quadrado, Triângulo
            snapToleranceFactor = 1.35f; // Encaixe bem fácil
        } else if (levelsCompleted < 4) {
            shapeCount = 4;              // 2-3 estrelas: + Estrela
            snapToleranceFactor = 1.25f;
        } else if (levelsCompleted < 6) {
            shapeCount = 5;              // 4-5 estrelas: + Coração
            snapToleranceFactor = 1.20f;
        } else if (levelsCompleted < 8) {
            shapeCount = 6;              // 6-7 estrelas: + Losango
            snapToleranceFactor = 1.15f;
        } else {
            shapeCount = 6;              // 8+ estrelas: 6 formas da mesma cor (foco na geometria)
            snapToleranceFactor = 1.10f;
            singleColorChallenge = true;
        }

        // Calcula o raio ideal para que nenhuma peça encoste na vizinha mesmo com 6 formas
        float maxRadiusByWidth = (w / (float) (shapeCount + 1)) * 0.38f;
        float maxRadiusByHeight = h * 0.115f;
        shapeRadius = Math.min(maxRadiusByWidth, maxRadiusByHeight);

        // Seleciona os tipos de formas da rodada
        List<Integer> selectedTypes = new ArrayList<>();
        for (int i = 0; i < shapeCount; i++) {
            selectedTypes.add(i);
        }

        // Embaralha as cores (ou escolhe 1 cor única no desafio avançado)
        List<Integer> roundColors = new ArrayList<>();
        if (singleColorChallenge) {
            int chosenColor = shapeColors[random.nextInt(shapeColors.length)];
            for (int i = 0; i < shapeCount; i++) {
                roundColors.add(chosenColor);
            }
        } else {
            for (int c : shapeColors) {
                roundColors.add(c);
            }
            Collections.shuffle(roundColors);
        }

        // Distribui posições horizontais uniformemente
        List<Float> topPositionsX = new ArrayList<>();
        List<Float> bottomPositionsX = new ArrayList<>();

        for (int i = 0; i < shapeCount; i++) {
            float x = (w / (float) (shapeCount + 1)) * (i + 1);
            topPositionsX.add(x);
            bottomPositionsX.add(x);
        }

        Collections.shuffle(topPositionsX);
        Collections.shuffle(bottomPositionsX);

        float targetY = h * 0.30f;
        float startY = h * 0.73f;

        for (int i = 0; i < shapeCount; i++) {
            ShapeItem item = new ShapeItem();
            item.type = selectedTypes.get(i);
            item.color = roundColors.get(i);
            item.targetX = topPositionsX.get(i);
            item.targetY = targetY;
            item.startX = bottomPositionsX.get(i);
            item.startY = startY;
            item.currentX = item.startX;
            item.currentY = item.startY;
            items.add(item);
        }
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);

        int w = getWidth();
        int h = getHeight();

        if (items.isEmpty() && w > 0 && h > 0) {
            setupLevel(w, h);
        }

        canvas.drawRect(0, 0, w, h, bgPaint);

        boolean needsNextFrame = false;

        // 0. Estrelas conquistadas no canto superior esquerdo
        drawScoreStars(canvas, h);

        // 1. Sombras no topo
        for (ShapeItem item : items) {
            drawShape(canvas, item.type, item.targetX, item.targetY, shapeRadius, shadowPaint);
        }

        // 2. Peças paradas ou já encaixadas
        for (ShapeItem item : items) {
            if (item != draggedItem) {
                if (item.bounceScale > 1.0f) {
                    item.bounceScale = Math.max(1.0f, item.bounceScale - 0.035f);
                    needsNextFrame = true;
                }
                shapePaint.setColor(item.color);
                drawShape(canvas, item.type, item.currentX, item.currentY,
                        shapeRadius * item.bounceScale, shapePaint);
            }
        }

        // 3. Peça sendo arrastada em destaque
        if (draggedItem != null) {
            shapePaint.setColor(draggedItem.color);
            drawShape(canvas, draggedItem.type, draggedItem.currentX, draggedItem.currentY,
                    shapeRadius * 1.15f, shapePaint);
        }

        // 4. Celebração de nível concluído
        if (isCelebrating) {
            drawCelebrationOverlay(canvas, w, h);
            needsNextFrame = true;
        }

        // 5. Partículas (estrelinhas de acerto e confetes)
        if (!particles.isEmpty()) {
            updateAndDrawParticles(canvas, h);
            needsNextFrame = true;
        }

        if (needsNextFrame) {
            postInvalidateOnAnimation();
        }
    }

    private void drawScoreStars(Canvas canvas, int h) {
        if (levelsCompleted <= 0) return;

        float starR = Math.max(18f, h * 0.032f);
        float margin = starR * 1.5f;
        int visibleStars = Math.min(levelsCompleted, 10);

        effectPaint.setColor(Color.parseColor("#FFC107"));
        for (int i = 0; i < visibleStars; i++) {
            float cx = margin + i * (starR * 2.2f);
            float cy = margin;
            canvas.drawPath(createStarPath(cx, cy, starR, starR * 0.45f), effectPaint);
        }

        if (levelsCompleted > 10) {
            textPaint.setTextSize(starR * 1.4f);
            float textX = margin + 10 * (starR * 2.2f);
            canvas.drawText("+" + (levelsCompleted - 10), textX, margin + starR * 0.5f, textPaint);
        }
    }

    private void drawCelebrationOverlay(Canvas canvas, int w, int h) {
        long elapsed = System.currentTimeMillis() - celebrationStartTime;
        float progress = Math.min(1f, (float) elapsed / CELEBRATION_DURATION_MS);

        float cx = w / 2f;
        float cy = h / 2f;

        // Raios dourados girando ao fundo
        canvas.save();
        canvas.translate(cx, cy);
        canvas.rotate(elapsed * 0.04f);
        float rayLen = Math.max(w, h);
        for (int i = 0; i < 12; i++) {
            canvas.rotate(30f);
            Path ray = new Path();
            ray.moveTo(0, 0);
            ray.lineTo(-rayLen * 0.12f, -rayLen);
            ray.lineTo(rayLen * 0.12f, -rayLen);
            ray.close();
            canvas.drawPath(ray, rayPaint);
        }
        canvas.restore();

        // Balões subindo (interativos ao toque)
        for (Balloon b : balloons) {
            if (b.popped) continue;
            b.y -= b.vy;
            b.swayPhase += 0.06f;
            float drawX = b.x + (float) Math.sin(b.swayPhase) * 14f;

            facePaint.setStrokeWidth(3f);
            canvas.drawLine(drawX, b.y + b.radius, drawX, b.y + b.radius * 2.1f, facePaint);

            effectPaint.setColor(b.color);
            RectF oval = new RectF(
                    drawX - b.radius * 0.85f,
                    b.y - b.radius,
                    drawX + b.radius * 0.85f,
                    b.y + b.radius);
            canvas.drawOval(oval, effectPaint);

            effectPaint.setColor(Color.parseColor("#88FFFFFF"));
            canvas.drawCircle(drawX - b.radius * 0.3f, b.y - b.radius * 0.35f, b.radius * 0.18f, effectPaint);
        }

        float scale;
        if (progress < 0.15f) {
            scale = (progress / 0.15f) * 1.15f;
        } else {
            scale = 1.0f + 0.06f * (float) Math.sin(elapsed * 0.012f);
        }

        canvas.save();
        canvas.translate(cx, cy);
        canvas.scale(scale, scale);

        if (customRewardBitmap != null) {
            float targetSize = Math.min(w, h) * 0.48f;
            float ratio = (float) customRewardBitmap.getWidth() / customRewardBitmap.getHeight();
            float drawW = ratio >= 1 ? targetSize : targetSize * ratio;
            float drawH = ratio >= 1 ? targetSize / ratio : targetSize;
            RectF dst = new RectF(-drawW / 2f, -drawH / 2f, drawW / 2f, drawH / 2f);
            canvas.drawBitmap(customRewardBitmap, null, dst, null);
        } else {
            float starRadius = Math.min(w, h) * 0.24f;

            effectPaint.setColor(Color.parseColor("#FF8F00"));
            canvas.drawPath(createStarPath(0, 0, starRadius * 1.08f, starRadius * 0.50f), effectPaint);

            effectPaint.setColor(Color.parseColor("#FFD54F"));
            canvas.drawPath(createStarPath(0, 0, starRadius, starRadius * 0.46f), effectPaint);

            effectPaint.setColor(Color.parseColor("#3E2723"));
            float eyeOffsetX = starRadius * 0.22f;
            float eyeOffsetY = -starRadius * 0.06f;
            float eyeR = starRadius * 0.07f;
            canvas.drawCircle(-eyeOffsetX, eyeOffsetY, eyeR, effectPaint);
            canvas.drawCircle(eyeOffsetX, eyeOffsetY, eyeR, effectPaint);

            effectPaint.setColor(Color.parseColor("#FF8A80"));
            canvas.drawCircle(-eyeOffsetX * 1.35f, eyeOffsetY + eyeR * 2.2f, eyeR * 1.1f, effectPaint);
            canvas.drawCircle(eyeOffsetX * 1.35f, eyeOffsetY + eyeR * 2.2f, eyeR * 1.1f, effectPaint);

            facePaint.setStrokeWidth(starRadius * 0.055f);
            RectF smileRect = new RectF(
                    -starRadius * 0.18f,
                    starRadius * 0.02f,
                    starRadius * 0.18f,
                    starRadius * 0.24f);
            canvas.drawArc(smileRect, 15, 150, false, facePaint);
        }

        canvas.restore();
    }

    private void updateAndDrawParticles(Canvas canvas, int screenHeight) {
        Iterator<Particle> it = particles.iterator();
        while (it.hasNext()) {
            Particle p = it.next();
            p.x += p.vx;
            p.y += p.vy;
            p.rotation += p.vRot;

            if (p.isConfetti) {
                p.vy += 0.12f;
                p.vx *= 0.99f;
                if (p.y > screenHeight + 40) {
                    it.remove();
                    continue;
                }
            } else {
                p.vy += 0.25f;
                p.alpha -= 8;
                if (p.alpha <= 0) {
                    it.remove();
                    continue;
                }
            }

            effectPaint.setColor(p.color);
            effectPaint.setAlpha(Math.max(0, Math.min(255, p.alpha)));

            canvas.save();
            canvas.translate(p.x, p.y);
            canvas.rotate(p.rotation);

            if (p.isStar) {
                canvas.drawPath(createStarPath(0, 0, p.size, p.size * 0.45f), effectPaint);
            } else {
                canvas.drawRect(-p.size, -p.size * 0.55f, p.size, p.size * 0.55f, effectPaint);
            }

            canvas.restore();
        }
        effectPaint.setAlpha(255);
    }

    private void spawnMatchSparkles(float cx, float cy) {
        for (int i = 0; i < 16; i++) {
            Particle p = new Particle();
            double angle = (Math.PI * 2 * i) / 16.0 + random.nextDouble() * 0.3;
            float speed = 4f + random.nextFloat() * 7f;
            p.x = cx;
            p.y = cy;
            p.vx = (float) Math.cos(angle) * speed;
            p.vy = (float) Math.sin(angle) * speed - 2f;
            p.size = Math.max(10f, shapeRadius * (0.16f + random.nextFloat() * 0.12f));
            p.rotation = random.nextFloat() * 360f;
            p.vRot = (random.nextFloat() - 0.5f) * 12f;
            p.color = shapeColors[random.nextInt(shapeColors.length)];
            p.isStar = true;
            p.isConfetti = false;
            particles.add(p);
        }
    }

    private void startLevelCelebration() {
        int w = getWidth();
        int h = getHeight();

        isCelebrating = true;
        celebrationStartTime = System.currentTimeMillis();
        levelsCompleted++;
        soundManager.playLevelComplete();

        for (int i = 0; i < 65; i++) {
            Particle p = new Particle();
            p.x = random.nextFloat() * w;
            p.y = -random.nextFloat() * (h * 0.4f);
            p.vx = (random.nextFloat() - 0.5f) * 4f;
            p.vy = 2.5f + random.nextFloat() * 4.5f;
            p.size = Math.max(8f, Math.min(w, h) * 0.018f);
            p.rotation = random.nextFloat() * 360f;
            p.vRot = (random.nextFloat() - 0.5f) * 14f;
            p.color = shapeColors[random.nextInt(shapeColors.length)];
            p.isStar = (i % 5 == 0);
            p.isConfetti = true;
            particles.add(p);
        }

        balloons.clear();
        for (int i = 0; i < 8; i++) {
            Balloon b = new Balloon();
            b.x = (w / 9f) * (i + 1);
            b.y = h + random.nextFloat() * (h * 0.35f);
            b.vy = 3.5f + random.nextFloat() * 2.5f;
            b.swayPhase = random.nextFloat() * 6.28f;
            b.radius = Math.min(w, h) * 0.075f;
            b.color = shapeColors[i % shapeColors.length];
            balloons.add(b);
        }

        invalidate();

        handler.postDelayed(() -> {
            setupLevel(getWidth(), getHeight());
            invalidate();
        }, CELEBRATION_DURATION_MS);
    }

    private void drawShape(Canvas canvas, int type, float cx, float cy, float r, Paint paint) {
        switch (type) {
            case 0: // Círculo
                canvas.drawCircle(cx, cy, r, paint);
                break;
            case 1: // Quadrado
                canvas.drawRect(cx - r, cy - r, cx + r, cy + r, paint);
                break;
            case 2: // Triângulo
                Path triangle = new Path();
                triangle.moveTo(cx, cy - r);
                triangle.lineTo(cx - r, cy + r);
                triangle.lineTo(cx + r, cy + r);
                triangle.close();
                canvas.drawPath(triangle, paint);
                break;
            case 3: // Estrela
                canvas.drawPath(createStarPath(cx, cy, r, r * 0.45f), paint);
                break;
            case 4: // Coração
                canvas.drawPath(createHeartPath(cx, cy, r), paint);
                break;
            case 5: // Losango
                Path diamond = new Path();
                diamond.moveTo(cx, cy - r);
                diamond.lineTo(cx + r * 0.80f, cy);
                diamond.lineTo(cx, cy + r);
                diamond.lineTo(cx - r * 0.80f, cy);
                diamond.close();
                canvas.drawPath(diamond, paint);
                break;
        }
    }

    private Path createStarPath(float cx, float cy, float outerR, float innerR) {
        Path path = new Path();
        double angle = -Math.PI / 2;
        double step = Math.PI / 5;
        for (int i = 0; i < 10; i++) {
            float r = (i % 2 == 0) ? outerR : innerR;
            float x = (float) (cx + Math.cos(angle) * r);
            float y = (float) (cy + Math.sin(angle) * r);
            if (i == 0) path.moveTo(x, y);
            else path.lineTo(x, y);
            angle += step;
        }
        path.close();
        return path;
    }

    private Path createHeartPath(float cx, float cy, float r) {
        Path path = new Path();
        float topY = cy - r * 0.45f;
        float bottomY = cy + r * 0.95f;

        path.moveTo(cx, topY);
        // Metade esquerda
        path.cubicTo(
                cx - r * 0.65f, cy - r * 1.15f,
                cx - r * 1.35f, cy - r * 0.15f,
                cx, bottomY
        );
        // Metade direita
        path.cubicTo(
                cx + r * 1.35f, cy - r * 0.15f,
                cx + r * 0.65f, cy - r * 1.15f,
                cx, topY
        );
        path.close();
        return path;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        float x = event.getX();
        float y = event.getY();

        if (isCelebrating) {
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                for (Balloon b : balloons) {
                    if (!b.popped && Math.hypot(x - b.x, y - b.y) <= b.radius * 1.4f) {
                        b.popped = true;
                        soundManager.playPop();
                        spawnMatchSparkles(b.x, b.y);
                        invalidate();
                        return true;
                    }
                }
            }
            return true;
        }

        switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN:
                float hitRadius = Math.max(shapeRadius * 1.45f, 60f);
                for (int i = items.size() - 1; i >= 0; i--) {
                    ShapeItem item = items.get(i);
                    if (!item.matched && Math.hypot(x - item.currentX, y - item.currentY) <= hitRadius) {
                        draggedItem = item;
                        touchOffsetX = x - item.currentX;
                        touchOffsetY = y - item.currentY;
                        soundManager.playPickUp();
                        invalidate();
                        return true;
                    }
                }
                break;

            case MotionEvent.ACTION_MOVE:
                if (draggedItem != null) {
                    draggedItem.currentX = x - touchOffsetX;
                    draggedItem.currentY = y - touchOffsetY;
                    invalidate();
                    return true;
                }
                break;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (draggedItem != null) {
                    double dist = Math.hypot(draggedItem.currentX - draggedItem.targetX,
                            draggedItem.currentY - draggedItem.targetY);
                    if (dist <= shapeRadius * snapToleranceFactor) {
                        draggedItem.currentX = draggedItem.targetX;
                        draggedItem.currentY = draggedItem.targetY;
                        draggedItem.matched = true;
                        draggedItem.bounceScale = 1.32f;
                        soundManager.playMatch();
                        spawnMatchSparkles(draggedItem.targetX, draggedItem.targetY);
                        checkAllMatched();
                    } else {
                        draggedItem.currentX = draggedItem.startX;
                        draggedItem.currentY = draggedItem.startY;
                    }
                    draggedItem = null;
                    invalidate();
                    return true;
                }
                break;
        }
        return super.onTouchEvent(event);
    }

    private void checkAllMatched() {
        for (ShapeItem item : items) {
            if (!item.matched) return;
        }
        startLevelCelebration();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        handler.removeCallbacksAndMessages(null);
        soundManager.release();
    }
}