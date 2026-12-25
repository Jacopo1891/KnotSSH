package com.knotssh.presentation.terminal

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.knotssh.R
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TerminalNavigationButtonTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun tapAndLongPressFollowTheSelectedAction() {
        val tapTerminates = mutableStateOf(false)
        val actions = mutableListOf<String>()
        val label = InstrumentationRegistry.getInstrumentation().targetContext
            .getString(R.string.terminal_navigation_actions)

        compose.setContent {
            TerminalNavigationButton(
                tapTerminatesSession = tapTerminates.value,
                onLeave = { actions += "leave" },
                onTerminate = { actions += "terminate" }
            )
        }

        compose.onNodeWithContentDescription(label).performClick()
        compose.onNodeWithContentDescription(label).performTouchInput { longClick() }
        compose.runOnIdle { tapTerminates.value = true }
        compose.onNodeWithContentDescription(label).performClick()
        compose.onNodeWithContentDescription(label).performTouchInput { longClick() }

        compose.runOnIdle {
            assertEquals(listOf("leave", "terminate", "terminate", "leave"), actions)
        }
    }
}
