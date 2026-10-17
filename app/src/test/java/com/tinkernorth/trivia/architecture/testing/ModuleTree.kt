// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.architecture.testing

import java.io.File

// The app module directory, found by walking up from the working directory: Gradle runs unit tests
// from the module directory, while an IDE may run them from the repository root.
internal fun appModuleDir(): File =
    generateSequence(File(checkNotNull(System.getProperty("user.dir"))).absoluteFile) { it.parentFile }
        .flatMap { sequenceOf(it, File(it, "app")) }
        .first { File(it, "src/main/AndroidManifest.xml").isFile }
