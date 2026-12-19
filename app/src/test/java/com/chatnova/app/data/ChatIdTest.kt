package com.chatnova.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ChatIdTest {

    @Test
    fun chatIdIsTheSameFromBothSides() {
        assertEquals(
            ChatRepository.chatIdFor("bravo", "alpha"),
            ChatRepository.chatIdFor("alpha", "bravo"),
        )
    }

    @Test
    fun chatIdPutsSmallerUidFirst() {
        assertEquals("alpha_bravo", ChatRepository.chatIdFor("bravo", "alpha"))
    }
}
