package com.backupapp.model;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class BackupManifestTest {

    @Test
    @DisplayName("isFull возвращает true только для BackupType.FULL")
    void isFull_checksType() {
        BackupManifest manifest = new BackupManifest();
        assertFalse(manifest.isFull());

        manifest.setType(BackupType.FULL);
        assertTrue(manifest.isFull());

        manifest.setType(BackupType.INCREMENTAL);
        assertFalse(manifest.isFull());

        manifest.setType(null);
        assertFalse(manifest.isFull());
    }

    @ParameterizedTest(name = "createdAt={0} -> display={1}")
    @CsvSource({
        "2026-11-19T22:30:15, 19.11.2026 22:30:15",
        "2026-01-01T00:00:00, 01.01.2026 00:00:00",
        "2024-02-29T23:59:59, 29.02.2024 23:59:59",
        "2026-12-31T12:05:09, 31.12.2026 12:05:09",
        "2000-07-08T09:10:11, 08.07.2000 09:10:11"
    })
    @DisplayName("getCreatedAtText форматирует дату из STORAGE_FORMAT в ДД.ММ.ГГГГ ЧЧ:ММ:СС")
    void getCreatedAtText_validDates_formatsCorrectly(String raw, String expected) {
        BackupManifest manifest = new BackupManifest();
        manifest.setCreatedAt(raw);
        assertEquals(expected, manifest.getCreatedAtText());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "2026-11-19", "19.11.2026 22:30:15", "not-a-date", "2026-13-01T00:00:00"})
    @DisplayName("getCreatedAtText выбрасывает DateTimeParseException для неверного формата")
    void getCreatedAtText_invalidDates_throwsException(String invalid) {
        BackupManifest manifest = new BackupManifest();
        manifest.setCreatedAt(invalid);
        assertThrows(DateTimeParseException.class, manifest::getCreatedAtText);
    }

    @Test
    @DisplayName("getCreatedAtText выбрасывает NullPointerException при createdAt == null")
    void getCreatedAtText_null_throwsException() {
        BackupManifest manifest = new BackupManifest();
        assertThrows(NullPointerException.class, manifest::getCreatedAtText);
    }

    @Test
    @DisplayName("getFilesAsMap: пустой список возвращает пустую Map")
    void getFilesAsMap_emptyList_returnsEmptyMap() {
        BackupManifest manifest = new BackupManifest();
        assertTrue(manifest.getFilesAsMap().isEmpty());
    }

    @Test
    @DisplayName("getFilesAsMap: сохраняет порядок и индексирует файлы по пути")
    void getFilesAsMap_multipleEntries_preservesOrderAndKeys() {
        BackupManifest manifest = new BackupManifest();
        FileEntry f1 = new FileEntry("a.txt", 10, 100L, "h1");
        FileEntry f2 = new FileEntry("dir/b.txt", 20, 200L, "h2");
        FileEntry f3 = new FileEntry("c.txt", 30, 300L, "h3");
        manifest.setFiles(List.of(f1, f2, f3));

        Map<String, FileEntry> map = manifest.getFilesAsMap();
        assertEquals(3, map.size());
        assertEquals(List.of("a.txt", "dir/b.txt", "c.txt"), List.copyOf(map.keySet()));
        assertEquals(f2, map.get("dir/b.txt"));
    }

    @Test
    @DisplayName("getFilesAsMap: дублирующийся путь перезаписывается последним значением")
    void getFilesAsMap_duplicatePath_lastWins() {
        BackupManifest manifest = new BackupManifest();
        FileEntry oldEntry = new FileEntry("a.txt", 10, 100L, "h1");
        FileEntry newEntry = new FileEntry("a.txt", 99, 200L, "h2");
        manifest.setFiles(List.of(oldEntry, newEntry));

        Map<String, FileEntry> map = manifest.getFilesAsMap();
        assertEquals(1, map.size());
        assertEquals(newEntry, map.get("a.txt"));
    }

    @Test
    @DisplayName("Геттеры и сеттеры всех полей корректно сохраняют и возвращают данные")
    void allGettersAndSetters_workCorrectly() {
        BackupManifest m = new BackupManifest();
        m.setId("20261217_120000_001");
        m.setType(BackupType.INCREMENTAL);
        m.setCreatedAt("2026-12-17T12:00:00");
        m.setParentId("20261217_110000_001");
        m.setSourceFolder("/src");
        m.setStrategyName("Быстрая");
        m.setCompressed(true);
        m.setArchiveSize(4096L);
        m.setChangedFiles(List.of("a.txt"));
        m.setDeletedFiles(List.of("old.txt"));
        m.setSkippedFiles(List.of("locked.txt"));

        assertEquals("20261217_120000_001", m.getId());
        assertEquals(BackupType.INCREMENTAL, m.getType());
        assertEquals("2026-12-17T12:00:00", m.getCreatedAt());
        assertEquals("20261217_110000_001", m.getParentId());
        assertEquals("/src", m.getSourceFolder());
        assertEquals("Быстрая", m.getStrategyName());
        assertTrue(m.isCompressed());
        assertEquals(4096L, m.getArchiveSize());
        assertEquals(List.of("a.txt"), m.getChangedFiles());
        assertEquals(List.of("old.txt"), m.getDeletedFiles());
        assertEquals(List.of("locked.txt"), m.getSkippedFiles());
    }
}