// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.di

import com.tinkernorth.trivia.source.update.NoUpdateNotices
import com.tinkernorth.trivia.source.update.UpdateNotices
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

// Every build shows no update notices for now; see NoUpdateNotices.
@Module
@InstallIn(SingletonComponent::class)
abstract class UpdateModule {
    @Binds
    @Singleton
    abstract fun bindUpdateNotices(notices: NoUpdateNotices): UpdateNotices
}
