package com.example.ruzhtranslator.service.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import com.example.ruzhtranslator.core.model.OcrBlock
import com.example.ruzhtranslator.core.util.AppLogger

class FloatingBubbleController(
    private val context: Context,
    private val onBubbleClicked: () -> Unit
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var bubbleView: View? = null
    private var params: WindowManager.LayoutParams? = null

    @SuppressLint("ClickableViewAccessibility")
    fun show() {
        if (bubbleView != null) return

        val view = ImageView(context).apply {
            setImageResource(android.R.drawable.ic_menu_search)
            setBackgroundColor(Color.parseColor("#CC1976D2"))
            setPadding(28, 28, 28, 28)
        }

        val layoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 100
            y = 300
        }

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f

        view.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = layoutParams.x
                    initialY = layoutParams.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    layoutParams.x = initialX + (event.rawX - initialTouchX).toInt()
                    layoutParams.y = initialY + (event.rawY - initialTouchY).toInt()
                    try {
                        windowManager.updateViewLayout(view, layoutParams)
                    } catch (e: Exception) {
                        AppLogger.e("FloatingBubbleController", "Error updating bubble layout: ${e.message}")
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val diffX = Math.abs(event.rawX - initialTouchX)
                    val diffY = Math.abs(event.rawY - initialTouchY)
                    if (diffX < 10 && diffY < 10) {
                        onBubbleClicked()
                    }
                    true
                }
                else -> false
            }
        }

        this.bubbleView = view
        this.params = layoutParams
        try {
            windowManager.addView(view, layoutParams)
            AppLogger.i("FloatingBubbleController", "Плавающая кнопка оверлея успешно создана на экране")
        } catch (e: Exception) {
            AppLogger.e("FloatingBubbleController", "Не удалось добавить плавающую кнопку WindowManager (проверьте разрешение 'Поверх других окон'): ${e.message}", e)
        }
    }

    fun hide() {
        bubbleView?.let {
            try { windowManager.removeView(it) } catch (_: Exception) {}
        }
        bubbleView = null
    }
}

class TranslationOverlayRenderer(
    private val context: Context
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var overlayContainer: FrameLayout? = null

    @SuppressLint("ClickableViewAccessibility")
    fun renderTranslationOverlay(blocks: List<OcrBlock>) {
        hideOverlay()

        if (blocks.isEmpty()) return

        val container = FrameLayout(context).apply {
            setBackgroundColor(Color.TRANSPARENT)
        }

        // Touching ANYWHERE on screen immediately dismisses the translated overlay text
        container.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_DOWN || event.action == MotionEvent.ACTION_UP) {
                AppLogger.d("TranslationOverlayRenderer", "Касание экрана: закрытие оверлея перевода")
                hideOverlay()
            }
            true
        }

        for (block in blocks) {
            var pureText = block.translatedText ?: block.text
            if (pureText.isBlank()) continue

            // Clean any residual prefixes
            pureText = pureText
                .replace("[Local]", "")
                .replace("[Online]", "")
                .replace("Перевод с китайского:", "")
                .replace("Перевод:", "")
                .trim()

            if (pureText.isBlank()) continue

            val boxWidth = Math.max(block.boundingBox.right - block.boundingBox.left, 80)
            val boxHeight = Math.max(block.boundingBox.bottom - block.boundingBox.top, 36)

            val textView = TextView(context).apply {
                text = pureText
                setTextColor(Color.parseColor("#FFD700")) // Bright Gold/Yellow
                setBackgroundColor(Color.TRANSPARENT) // 100% Transparent background (NO dark blocks covering images)
                textSize = 14f
                setPadding(4, 2, 4, 2)
                setShadowLayer(8f, 2f, 2f, Color.BLACK) // High contrast text shadow
            }

            val lp = FrameLayout.LayoutParams(boxWidth, boxHeight).apply {
                leftMargin = Math.max(block.boundingBox.left, 0)
                topMargin = Math.max(block.boundingBox.top, 0)
            }
            container.addView(textView, lp)
        }

        val layoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = 0
        }

        this.overlayContainer = container
        try {
            windowManager.addView(container, layoutParams)
            AppLogger.i("TranslationOverlayRenderer", "Отображен чистый прозрачный оверлей из ${blocks.size} блоков перевода (пиксельно точные координаты)")
        } catch (e: Exception) {
            AppLogger.e("TranslationOverlayRenderer", "Ошибка отображения оверлея WindowManager: ${e.message}", e)
        }
    }

    fun hideOverlay() {
        overlayContainer?.let {
            try { windowManager.removeView(it) } catch (_: Exception) {}
        }
        overlayContainer = null
    }
}

class OverlayController(
    context: Context,
    private val onTranslateScreenClicked: () -> Unit
) {
    private val bubbleController = FloatingBubbleController(context) {
        if (isOverlayShowing) {
            clearOverlay()
        } else {
            onTranslateScreenClicked()
        }
    }
    private val overlayRenderer = TranslationOverlayRenderer(context)
    private var isOverlayShowing = false

    fun showBubble() = bubbleController.show()
    fun hideBubble() = bubbleController.hide()

    fun renderTranslation(blocks: List<OcrBlock>) {
        isOverlayShowing = true
        overlayRenderer.renderTranslationOverlay(blocks)
    }

    fun clearOverlay() {
        isOverlayShowing = false
        overlayRenderer.hideOverlay()
    }
}
