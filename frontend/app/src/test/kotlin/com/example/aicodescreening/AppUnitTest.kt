package com.example.aicodescreening

import com.example.aicodescreening.presentation.screens.placesWord
import com.example.aicodescreening.presentation.screens.questionsWord
import com.example.aicodescreening.presentation.screens.roleDirection
import com.example.aicodescreening.repositoryanalysis.RepositoryUrlValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RepositoryUrlValidatorTest {
    @Test
    fun acceptsGitHubLinks() {
        assertNull(RepositoryUrlValidator.validate("github.com/alexdev/shop-dashboard"))
        assertNull(RepositoryUrlValidator.validate("https://github.com/alexdev/shop-dashboard.git"))
        assertNull(RepositoryUrlValidator.validate("https://github.com/alexdev/shop-dashboard/tree/main"))
        assertEquals("shop-dashboard", RepositoryUrlValidator.repositoryName("github.com/alexdev/shop-dashboard"))
    }

    @Test
    fun rejectsLinkWithoutRepository() {
        val error = RepositoryUrlValidator.validate("github.com/alexdev")
        assertTrue(requireNotNull(error).contains(RepositoryUrlValidator.EXAMPLE))
    }

    @Test
    fun rejectsOtherHosts() {
        assertNotNull(RepositoryUrlValidator.validate("gitlab.com/alexdev/shop"))
        assertNotNull(RepositoryUrlValidator.validate(""))
    }
}

class WordingTest {
    @Test
    fun pluralizesRussianNouns() {
        assertEquals("вопрос", questionsWord(1))
        assertEquals("вопроса", questionsWord(3))
        assertEquals("вопросов", questionsWord(18))
        assertEquals("вопросов", questionsWord(11))
        assertEquals("участков", placesWord(12))
        assertEquals("участка", placesWord(2))
    }

    @Test
    fun extractsDirectionFromRole() {
        assertEquals("Kotlin Backend", roleDirection("Kotlin Backend-разработчик"))
        assertEquals("Kotlin Multiplatform", roleDirection("Kotlin Multiplatform-разработчик"))
        assertEquals("Android", roleDirection("Android разработчик"))
    }
}
