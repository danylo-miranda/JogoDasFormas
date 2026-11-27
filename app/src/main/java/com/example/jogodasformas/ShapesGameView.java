package com.example.jogodasformas;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class ShapesGameView extends View {

    private static class ShapeItem {
        int type; // 0: Círculo, 1: Quadrado, 2: Triângulo, 3: Estrela
        int color;
        float startX, startY;
        float currentX, currentY;
        float targetX, targetY;
        boolean matched = false;
    }

    private final List<ShapeItem> items = new ArrayList<>();
    private ShapeItem draggedItem = null;
    private float touchOffsetX, touchOffsetY;

    private final Paint shapePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bgPaint = new Paint();

    private final GameSoundManager soundManager = new GameSoundManager();
    private final Handler handler = new Handler(Looper.getMainLooper());

    private float shapeRadius;

    public ShapesGameView(Context context) {
        this(context, null);
    }

    public ShapesGameView(Context context, AttributeSet attrs) {
        super(context, attrs);
        shadowPaint.setColor(Color.parseColor("#B0BEC5"));
        shadowPaint.setStyle(Paint.Style.FILL);
        bgPaint.setColor(Color.parseColor("#E3F2FD")); // Fundo azul-claro suave
    }

    private void setupLevel(int w, int h) {
        if (w <= 0 || h <= 0) return;

        shapeRadius = Math.min(w, h) * 0.11f;
        items.clear();

        int[] types = {0, 1, 2, 3};
        int[] colors = {
                Color.parseColor("#FF5252"), // Vermelho
                Color.parseColor("#2979FF"), // Azul
                Color.parseColor("#FFC400"), // Amarelo
                Color.parseColor("#00E676")  // Verde
        };

        List<Float> topPositionsX = new ArrayList<>();
        List<Float> bottomPositionsX = new ArrayList<>();

        for (int i = 0; i < 4; i++) {
            float x = (w / 5f) * (i + 1);
            topPositionsX.add(x);
            bottomPositionsX.add(x);
        }

        Collections.shuffle(topPositionsX);
        Collections.shuffle(bottomPositionsX);

        float targetY = h * 0.28f;
        float startY = h * 0.72f;

        for (int i = 0; i < 4; i++) {
            ShapeItem item = new ShapeItem();
            item.type = types[i];
            item.color = colors[i];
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

        // Garante que as peças sejam criadas assim que a tela tiver tamanho
        if (items.isEmpty() && w > 0 && h > 0) {
            setupLevel(w, h);
        }

        canvas.drawRect(0, 0, w, h, bgPaint);

        // 1. Sombras no topo
        for (ShapeItem item : items) {
            drawShape(canvas, item.type, item.targetX, item.targetY, shapeRadius, shadowPaint);
        }

        // 2. Peças paradas ou já encaixadas
        for (ShapeItem item : items) {
            if (item != draggedItem) {
                shapePaint.setColor(item.color);
                drawShape(canvas, item.type, item.currentX, item.currentY, shapeRadius, shapePaint);
            }
        }

        // 3. Peça sendo arrastada em destaque por cima
        if (draggedItem != null) {
            shapePaint.setColor(draggedItem.color);
            drawShape(canvas, draggedItem.type, draggedItem.currentX, draggedItem.currentY, shapeRadius * 1.15f, shapePaint);
        }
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

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        float x = event.getX();
        float y = event.getY();

        switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN:
                float hitRadius = shapeRadius * 1.4f;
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
                    if (dist <= shapeRadius * 1.25f) {
                        draggedItem.currentX = draggedItem.targetX;
                        draggedItem.currentY = draggedItem.targetY;
                        draggedItem.matched = true;
                        soundManager.playMatch();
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
        soundManager.playLevelComplete();
        handler.postDelayed(() -> {
            setupLevel(getWidth(), getHeight());
            invalidate();
        }, 1500);
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        soundManager.release();
    }
}
