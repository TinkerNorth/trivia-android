// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Typeface
import android.view.LayoutInflater
import android.widget.FrameLayout
import androidx.core.view.isVisible
import androidx.core.widget.TextViewCompat
import com.tinkernorth.trivia.core.model.SlideColors
import com.tinkernorth.trivia.core.session.PictureSlot
import com.tinkernorth.trivia.core.slideshow.SlideKind
import com.tinkernorth.trivia.core.slideshow.SlideshowState
import com.tinkernorth.trivia.databinding.ViewSlideBackgroundBinding
import com.tinkernorth.trivia.databinding.ViewSlideChromeBinding
import com.tinkernorth.trivia.ui.common.SlideCanvasLayout
import kotlin.reflect.KClass

/**
 * Draws the slide artboard for each PlayerUiState: the letterbox and the background in the theme's
 * colours, the theme's decorations, the chips and the countdown bar, and the slide's own content
 * through the binder for its kind (each inflated once, the first time a slide of its kind shows). With
 * no slide on screen only the background shows, glowing in the accent. Pictures and fonts that are not
 * loaded yet are drawn when they arrive.
 */
class SlideRenderer(
    private val canvas: SlideCanvasLayout,
    private val background: ViewSlideBackgroundBinding,
    private val content: FrameLayout,
    private val chrome: ViewSlideChromeBinding,
    private val media: SlideMedia,
    private val clock: () -> Long,
) {
    private val inflater = LayoutInflater.from(content.context)
    private val binders = HashMap<KClass<out SlideContent>, SlideBinder>()
    private val roundChip = SlideText(chrome.roundChip, display = true)
    private val answerChip = SlideText(chrome.answerChip, display = true)
    private val decorations =
        listOf(background.decorationFirst, background.decorationSecond, background.decorationThird, background.decorationFourth)
    private var state: PlayerUiState? = null
    private var shown: SlideBinder? = null
    private var picture: Bitmap? = null
    private var displayFont: Typeface? = null
    private var bodyFont: Typeface? = null

    // While render() asks for what the state needs, an answer that is ready at once only stores it, so
    // the artboard is drawn once at the end rather than once per answer.
    private var collecting = false

    fun render(state: PlayerUiState) {
        this.state = state
        val look = state.look
        collecting = true
        media.picture(background.backgroundPaint, state.slide?.background ?: look.idleBackground, PictureSlot.Background, ::showPicture)
        media.typeface(DISPLAY_FONT, look.displayFont, ::showDisplayFont)
        media.typeface(BODY_FONT, look.bodyFont, ::showBodyFont)
        decorations.forEachIndexed { index, view ->
            val file = look.decorations.getOrNull(index)
            view.isVisible = file != null
            media.picture(view, file, PictureSlot.Decoration, view::setImageBitmap)
        }
        collecting = false
        draw()
    }

    private fun showPicture(loaded: Bitmap?) {
        picture = loaded
        draw()
    }

    private fun showDisplayFont(loaded: Typeface?) {
        displayFont = loaded
        draw()
    }

    private fun showBodyFont(loaded: Typeface?) {
        bodyFont = loaded
        draw()
    }

    private fun draw() {
        val state = state ?: return
        if (collecting) return
        val theme = state.look.theme
        val colors = theme.colors
        canvas.setBackgroundColor(colors.background)
        val glow = glowOf(state.slide, colors)
        background.backgroundPaint.setLook(BackgroundLook(colors.background, colors.backgroundGradientEnd, glow, theme.glowAlpha, picture))
        val slide = state.slide
        chrome.chips.isVisible = slide != null
        chrome.countdownBar.isVisible = slide != null
        if (slide == null) {
            show(null)
            return
        }
        val style = SlideStyle(colors, displayFont, bodyFont, media)
        drawChrome(slide, state.countdown, style)
        val binder = binderFor(slide.content)
        show(binder)
        binder.bind(slide, style)
    }

    private fun drawChrome(
        slide: SlideModel,
        countdown: SlideshowState?,
        style: SlideStyle,
    ) {
        val colors = style.colors
        val roundColour = colors.rounds.getValue(slide.round)
        val roundInk = readableInk(roundColour, inkOn(roundColour, colors))
        chrome.roundChip.setText(roundLabelOf(slide.round))
        chrome.roundChip.setCompoundDrawablesRelativeWithIntrinsicBounds(roundIconOf(slide.round), 0, 0, 0)
        chrome.roundChip.paintPill(roundColour)
        roundChip.paint(roundInk, style)
        TextViewCompat.setCompoundDrawableTintList(chrome.roundChip, ColorStateList.valueOf(roundInk))
        chrome.answerChip.isVisible = slide.kind == SlideKind.Answer
        chrome.answerChip.paintPill(colors.correct)
        val answerInk = readableInk(colors.correct, colors.onCorrect)
        answerChip.paint(answerInk, style)
        TextViewCompat.setCompoundDrawableTintList(chrome.answerChip, ColorStateList.valueOf(answerInk))
        val timer = if (slide.kind == SlideKind.Question) colors.timerQuestion else colors.timerAnswer
        val outline = countdownOutline(colors)
        chrome.countdownBar.setColors(colors.timerTrack, timer, outline)
        chrome.countdownBar.setCountdown(countdown, clock)
    }

    private fun show(binder: SlideBinder?) {
        if (binder === shown) return
        media.releaseContentPictures()
        content.removeAllViews()
        binder?.let { content.addView(it.root) }
        shown = binder
    }

    private fun binderFor(slide: SlideContent): SlideBinder =
        binders.getOrPut(slide::class) {
            when (slide) {
                is SlideContent.ChoiceQuestion -> ChoiceQuestionBinder(inflater, content)
                is SlideContent.ChoiceAnswer -> ChoiceAnswerBinder(inflater, content)
                is SlideContent.LineQuestion -> LineQuestionBinder(inflater, content)
                is SlideContent.LineAnswer -> LineAnswerBinder(inflater, content)
                is SlideContent.TitleQuestion -> TitleQuestionBinder(inflater, content)
                is SlideContent.TitleAnswer -> TitleAnswerBinder(inflater, content)
                is SlideContent.EmojiQuestion -> EmojiQuestionBinder(inflater, content)
                is SlideContent.EmojiAnswer -> EmojiAnswerBinder(inflater, content)
                is SlideContent.TrueFalseQuestion -> TrueFalseQuestionBinder(inflater, content)
                is SlideContent.TrueFalseAnswer -> TrueFalseAnswerBinder(inflater, content)
                is SlideContent.StarQuestion -> StarQuestionBinder(inflater, content)
                is SlideContent.StarAnswer -> StarAnswerBinder(inflater, content)
            }
        }

    private companion object {
        // Keys for SlideMedia: the artboard wants one display and one body font at a time.
        val DISPLAY_FONT = Any()
        val BODY_FONT = Any()
    }
}

// Questions glow in their round's colour and answers in the correct colour; with no slide, the accent.
private fun glowOf(
    slide: SlideModel?,
    colors: SlideColors,
): Int =
    when (slide?.kind) {
        null -> colors.accent
        SlideKind.Question -> colors.rounds.getValue(slide.round)
        SlideKind.Answer -> colors.correct
    }
