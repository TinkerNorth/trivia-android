// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.di

import com.tinkernorth.trivia.source.support.NoSupporterStatus
import com.tinkernorth.trivia.source.support.SupporterStatus
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

// The GitHub build knows of no supporter; the Google Play build binds its own in BillingModule.
@Module
@InstallIn(SingletonComponent::class)
abstract class SupportModule {
    @Binds
    @Singleton
    abstract fun bindSupporterStatus(status: NoSupporterStatus): SupporterStatus
}
