// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.di

import com.tinkernorth.trivia.source.music.ExoMusicGateway
import com.tinkernorth.trivia.source.music.MusicGateway
import com.tinkernorth.trivia.source.portrait.BitmapMaskGateway
import com.tinkernorth.trivia.source.portrait.LiteRtSegmentationGateway
import com.tinkernorth.trivia.source.portrait.MaskGateway
import com.tinkernorth.trivia.source.portrait.SegmentationGateway
import com.tinkernorth.trivia.source.session.GlyphChecker
import com.tinkernorth.trivia.source.session.PaintGlyphChecker
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

// The boundaries a trivia session works through.
@Module
@InstallIn(SingletonComponent::class)
abstract class SessionModule {
    @Binds
    @Singleton
    abstract fun bindMusicGateway(gateway: ExoMusicGateway): MusicGateway

    @Binds
    @Singleton
    abstract fun bindMaskGateway(gateway: BitmapMaskGateway): MaskGateway

    @Binds
    @Singleton
    abstract fun bindSegmentationGateway(gateway: LiteRtSegmentationGateway): SegmentationGateway

    @Binds
    @Singleton
    abstract fun bindGlyphChecker(checker: PaintGlyphChecker): GlyphChecker
}
