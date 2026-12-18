package com.backupapp.model;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class BackupTypeTest {

    @ParameterizedTest(name = "{0} -> displayName={1}")
    @CsvSource({
        "FULL, Полная",
        "INCREMENTAL, Инкрементальная"
    })
    @DisplayName("getDisplayName возвращает корректное русское название для каждого типа")
    void getDisplayName_returnsExpectedText(BackupType type, String expected) {
        assertEquals(expected, type.getDisplayName());
    }

    @ParameterizedTest
    @EnumSource(BackupType.class)
    @DisplayName("getDisplayName не пустое и не null для всех значений enum")
    void getDisplayName_isNotBlank(BackupType type) {
        assertNotNull(type.getDisplayName());
        assertFalse(type.getDisplayName().isBlank());
    }

    @Test
    @DisplayName("values содержит ровно 2 типа копий с уникальными displayName")
    void values_containsTwoDistinctTypes() {
        BackupType[] values = BackupType.values();
        assertEquals(2, values.length);
        assertNotEquals(values[0].getDisplayName(), values[1].getDisplayName());
    }

    @ParameterizedTest
    @ValueSource(strings = {"FULL", "INCREMENTAL"})
    @DisplayName("valueOf корректно находит существующие значения")
    void valueOf_validNames_returnsEnum(String name) {
        assertEquals(name, BackupType.valueOf(name).name());
    }

    @ParameterizedTest
    @ValueSource(strings = {"full", "PARTIAL", "DIFF", " "})
    @DisplayName("valueOf выбрасывает IllegalArgumentException для неизвестных имён")
    void valueOf_invalidNames_throwsException(String name) {
        assertThrows(IllegalArgumentException.class, () -> BackupType.valueOf(name));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @DisplayName("valueOf выбрасывает исключение для null и пустой строки")
    void valueOf_nullOrEmpty_throwsException(String name) {
        if (name == null) {
            assertThrows(NullPointerException.class, () -> BackupType.valueOf(null));
        } else {
            assertThrows(IllegalArgumentException.class, () -> BackupType.valueOf(name));
        }
    }
}