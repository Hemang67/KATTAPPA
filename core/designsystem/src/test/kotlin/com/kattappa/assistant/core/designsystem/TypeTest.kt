package com.kattappa.assistant.core.designsystem

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.designsystem.theme.Exo2
import com.kattappa.assistant.core.designsystem.theme.KattappaTypography
import com.kattappa.assistant.core.designsystem.theme.ZenDots
import org.junit.Test

class TypeTest {
    @Test fun headings_useZenDots() {
        assertThat(KattappaTypography.displayLarge.fontFamily).isEqualTo(ZenDots)
        assertThat(KattappaTypography.displayMedium.fontFamily).isEqualTo(ZenDots)
        assertThat(KattappaTypography.headlineMedium.fontFamily).isEqualTo(ZenDots)
        assertThat(KattappaTypography.titleLarge.fontFamily).isEqualTo(ZenDots)
    }

    @Test fun bodyText_staysExo2() {
        assertThat(KattappaTypography.bodyLarge.fontFamily).isEqualTo(Exo2)
        assertThat(KattappaTypography.titleMedium.fontFamily).isEqualTo(Exo2)
    }
}
