package com.autofit.domain.auth

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Owner rule, 24 Nov: Firebase enforces min 8 characters + at least one number. */
class PasswordPolicyTest {

    @Test fun eightLettersNoNumber_fails() = assertFalse(meetsPasswordPolicy("abcdefgh"))
    @Test fun sevenLettersAndANumber_passes() = assertTrue(meetsPasswordPolicy("abcdefg1"))
    @Test fun tooShortWithNumber_fails() = assertFalse(meetsPasswordPolicy("abc1"))
    @Test fun sevenCharacters_fails() = assertFalse(meetsPasswordPolicy("abcdef1"))
    @Test fun eightDigits_passes() = assertTrue(meetsPasswordPolicy("12345678"))
    @Test fun numberAtStart_passes() = assertTrue(meetsPasswordPolicy("1Password"))
    @Test fun empty_fails() = assertFalse(meetsPasswordPolicy(""))

    @Test fun emailShape() {
        assertTrue(looksLikeEmail("sam@example.com"))
        assertTrue(looksLikeEmail("  sam@example.com "))
        assertFalse(looksLikeEmail(""))
        assertFalse(looksLikeEmail("sam"))
        assertFalse(looksLikeEmail("sam@example"))
        assertFalse(looksLikeEmail("s am@example.com"))
    }
}
