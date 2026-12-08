package com.irochi.simplebookreader.domain

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.architecture.KoArchitectureCreator.assertArchitecture
import com.lemonappdev.konsist.api.architecture.Layer
import org.junit.jupiter.api.Test

class ArchitectureTest {
    @Test
    fun `dependencies point only toward the domain`() {
        Konsist.scopeFromProduction().assertArchitecture {
            val domain = Layer("Domain", "com.irochi.simplebookreader.domain..")

            domain.dependsOnNothing()
        }
    }
}
