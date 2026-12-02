package com.nuvio.app.features.home.components

import com.nuvio.app.features.watchprogress.ContinueWatchingSectionStyle
import kotlin.test.Test
import kotlin.test.assertEquals

class HomeHeroSectionTest {

    @Test
    fun `mobile hero height stays compact without continue watching`() {
        val layout = homeHeroLayout(
            maxWidthDp = 390f,
            viewportHeightDp = 844f,
        )

        assertEquals(false, layout.isTablet)
        assertEquals(452.4f, layout.heroHeight.value, 0.001f)
    }

    @Test
    fun `tablet hero height remains width driven even with viewport height`() {
        val layout = homeHeroLayout(
            maxWidthDp = 840f,
            viewportHeightDp = 1200f,
        )

        assertEquals(true, layout.isTablet)
        assertEquals(386.4f, layout.heroHeight.value, 0.001f)
    }

    @Test
    fun `desktop hero leaves more of the catalog visible below the hero`() {
        val layout = homeHeroLayout(
            maxWidthDp = 2560f,
            viewportHeightDp = 1440f,
            preferDesktopLayout = true,
        )

        assertEquals(760f, layout.heroHeight.value, 0.001f)
        assertEquals(2560f, layout.contentContainerMaxWidth.value, 0.001f)
        assertEquals(32f, layout.contentHorizontalPadding.value, 0.001f)
        assertEquals(40f, layout.contentVerticalPadding.value, 0.001f)
        assertEquals(160f, layout.topFadeHeight.value, 0.001f)
        assertEquals(300f, layout.bottomFadeHeight.value, 0.001f)
        assertEquals(1f, layout.backgroundMotionStrength, 0.001f)
    }

    @Test
    fun `desktop hero scales up for an ultrawide display without taking the full height`() {
        val layout = homeHeroLayout(
            maxWidthDp = 3840f,
            viewportHeightDp = 1080f,
            preferDesktopLayout = true,
        )

        assertEquals(907.2f, layout.heroHeight.value, 0.001f)
        assertEquals(3840f, layout.contentContainerMaxWidth.value, 0.001f)
        assertEquals(120f, layout.contentHorizontalPadding.value, 0.001f)
        assertEquals(192f, layout.contentVerticalPadding.value, 0.001f)
        assertEquals(160f, layout.topFadeHeight.value, 0.001f)
        assertEquals(300f, layout.bottomFadeHeight.value, 0.001f)
        assertEquals(0f, layout.backgroundMotionStrength, 0.001f)
    }

    @Test
    fun `tv hero keeps content compact below the navigation`() {
        val layout = homeHeroLayout(
            maxWidthDp = 960f,
            viewportHeightDp = 540f,
            preferDesktopLayout = true,
            preferTelevisionLayout = true,
        )

        assertEquals(true, layout.isTelevision)
        assertEquals(460f, layout.heroHeight.value, 0.001f)
        assertEquals(0f, layout.contentVerticalPadding.value, 0.001f)
        assertEquals(220f, layout.topFadeHeight.value, 0.001f)
        assertEquals(280f, layout.bottomFadeHeight.value, 0.001f)
    }

    @Test
    fun `tv hero does not rotate while a hero action has remote focus`() {
        assertEquals(false, shouldAutoAdvanceHero(isTv = true, tvHeroActionFocused = true))
        assertEquals(true, shouldAutoAdvanceHero(isTv = true, tvHeroActionFocused = false))
        assertEquals(true, shouldAutoAdvanceHero(isTv = false, tvHeroActionFocused = true))
    }

    @Test
    fun `hero rotation pauses on low end devices and while scrolling the page`() {
        assertEquals(
            false,
            shouldAutoAdvanceHero(isTv = false, tvHeroActionFocused = false, lowEndDevice = true),
        )
        assertEquals(
            false,
            shouldAutoAdvanceHero(isTv = false, tvHeroActionFocused = false, listIsScrolling = true),
        )
        assertEquals(
            true,
            shouldAutoAdvanceHero(isTv = false, tvHeroActionFocused = false),
        )
    }

    @Test
    fun `hero backdrop motion pauses only on low end mobile layouts`() {
        assertEquals(false, shouldAnimateHomeHeroBackdrop(lowEndDevice = true, desktopFrame = false))
        assertEquals(true, shouldAnimateHomeHeroBackdrop(lowEndDevice = false, desktopFrame = false))
        assertEquals(true, shouldAnimateHomeHeroBackdrop(lowEndDevice = true, desktopFrame = true))
    }

    @Test
    fun `mobile hero height leaves room for continue watching card section`() {
        val viewportHeight = 844f
        val continueWatchingLayout = rememberContinueWatchingLayout(maxWidthDp = 390f)
        val continueWatchingHeight = continueWatchingSectionHeightEstimate(
            style = ContinueWatchingSectionStyle.Card,
            layout = continueWatchingLayout,
            basePosterWidthDp = 110,
        )
        val reserveHeight = continueWatchingHeroViewportReserveHeight(
            style = ContinueWatchingSectionStyle.Card,
            layout = continueWatchingLayout,
            basePosterWidthDp = 110,
        )
        val layout = homeHeroLayout(
            maxWidthDp = 390f,
            viewportHeightDp = viewportHeight,
            mobileBelowSectionHeightHintDp = reserveHeight.value,
        )

        assertEquals(24f, viewportHeight - layout.heroHeight.value - continueWatchingHeight.value, 0.001f)
    }

    @Test
    fun `mobile hero can shrink below default minimum to fit short viewport`() {
        val layout = homeHeroLayout(
            maxWidthDp = 390f,
            viewportHeightDp = 568f,
            mobileBelowSectionHeightHintDp = 300f,
        )

        assertEquals(false, layout.isTablet)
        assertEquals(268f, layout.heroHeight.value, 0.001f)
    }
}
