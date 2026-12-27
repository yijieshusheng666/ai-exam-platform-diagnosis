package com.aiexam.module.exam.service;

import com.aiexam.module.org.entity.SysUser;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SessionServiceTest {
    @Test
    void resumeUsesShuffledLettersForSingleAndMulti() {
        var shuffled = List.of("C", "D", "A", "B");
        assertEquals("C", SessionService.displayAnswer(shuffled, "A"));
        assertEquals(List.of("C", "A"), SessionService.displayAnswer(shuffled, List.of("A", "C")));
    }

    @Test
    void resumeKeepsBlankAndTextAnswers() {
        assertNull(SessionService.displayAnswer(List.of("B", "A"), null));
        assertEquals("C", SessionService.displayAnswer(null, "C"));
        assertEquals(List.of("12"), SessionService.displayAnswer(null, List.of("12")));
    }

    @Test
    void accountJsonNeverIncludesSessionOrPasswordMaterial() throws Exception {
        SysUser user = new SysUser();
        user.setUsername("demo");
        user.setSessionToken("private");
        user.setPasswordHash("private");
        user.setSalt("private");
        String json = new ObjectMapper().writeValueAsString(user);
        assertTrue(json.contains("demo"));
        assertFalse(json.contains("private"));
    }
}
