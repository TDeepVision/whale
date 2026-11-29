package com.whale.app.domain.model

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class OutputTemplateValidationTest {

    @Test
    fun `preset templates are valid`() {
        assertNull(outputTemplateError(OutputTemplates.DEFAULT))
        assertNull(outputTemplateError(OutputTemplates.WITH_ID))
    }

    @Test
    fun `template without the extension is invalid`() {
        assertNotNull(outputTemplateError("%(title)s"))
    }

    @Test
    fun `template without the title is invalid`() {
        assertNotNull(outputTemplateError("%(id)s.%(ext)s"))
    }
}
