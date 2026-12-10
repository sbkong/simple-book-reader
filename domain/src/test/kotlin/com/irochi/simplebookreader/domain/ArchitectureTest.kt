package com.irochi.simplebookreader.domain

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.architecture.KoArchitectureCreator.assertArchitecture
import com.lemonappdev.konsist.api.architecture.Layer
import com.lemonappdev.konsist.api.ext.list.withNameEndingWith
import com.lemonappdev.konsist.api.verify.assertTrue
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ArchitectureTest {
    @Test
    fun `dependencies point only toward the domain`() {
        Konsist.scopeFromProduction().assertArchitecture {
            val domain = Layer("Domain", "com.irochi.simplebookreader.domain..")

            domain.dependsOnNothing()
        }
    }

    @Test
    fun `no view model takes the app's whole container, each is given the parts it uses`() {
        val models = Konsist.scopeFromProduction().classes().withNameEndingWith("ViewModel")

        // The rule must be looking at the app's view models, or it would hold by seeing nothing.
        assertTrue(models.size >= KNOWN_VIEW_MODELS, "found only ${models.map { it.name }}")
        models.assertTrue { model ->
            model.constructors.none { made -> made.parameters.any { it.type.name == "AppContainer" } }
        }
    }

    private companion object {
        const val KNOWN_VIEW_MODELS = 6
    }
}
