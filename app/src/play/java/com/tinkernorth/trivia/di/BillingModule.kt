// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.di

import com.tinkernorth.trivia.source.billing.BillingGateway
import com.tinkernorth.trivia.source.billing.PlayBillingGateway
import com.tinkernorth.trivia.source.billing.SupporterPlanMemory
import com.tinkernorth.trivia.source.store.SupporterPlanStore
import com.tinkernorth.trivia.source.support.PlaySupporterStatus
import com.tinkernorth.trivia.source.support.SupporterStatus
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class BillingModule {
    @Binds
    @Singleton
    abstract fun bindBillingGateway(gateway: PlayBillingGateway): BillingGateway

    @Binds
    @Singleton
    abstract fun bindSupporterPlanMemory(store: SupporterPlanStore): SupporterPlanMemory

    // The support reminder's monthly supporter; the GitHub build binds its own in SupportModule.
    @Binds
    @Singleton
    abstract fun bindSupporterStatus(status: PlaySupporterStatus): SupporterStatus
}
