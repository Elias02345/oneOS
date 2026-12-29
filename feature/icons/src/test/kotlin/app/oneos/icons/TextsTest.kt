package app.oneos.icons

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.util.Locale

class TextsTest {
    @Test
    fun `Beträge sind in beiden Sprachen lesbar und kleine nie null`() {
        assertThat(formatCost(6_667_000, Locale.US)).isEqualTo("$6.67")
        assertThat(formatCost(53_770, Locale.US)).isEqualTo("$0.054")
        assertThat(formatCost(6_667_000, Locale.GERMANY).replace('\u00a0', ' ')).isEqualTo("6,67 $")
        assertThat(formatCost(0, Locale.US)).isEqualTo("$0.00")
    }
}
