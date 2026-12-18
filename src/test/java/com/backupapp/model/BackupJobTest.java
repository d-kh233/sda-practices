package com.backupapp.model;

import com.backupapp.strategy.ChangeDetectionStrategy;
import com.backupapp.strategy.FastMetadataStrategy;
import com.backupapp.strategy.ReliableHashStrategy;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class BackupJobTest {

    @TempDir
    Path tempDir;

    @ParameterizedTest(name = "source={0}, storage={1}, compression={2}")
    @CsvSource({
        "src1, store1, true",
        "src2, store2, false",
        "nested/src, nested/store, true",
        "a, b, false",
        "docs, archive/2026, true"
    })
    @DisplayName("Конструктор и геттеры сохраняют все переданные параметры")
    void constructorAndGetters_preserveAllFields(String srcName, String storeName, boolean compression) {
        Path source = tempDir.resolve(srcName);
        Path storage = tempDir.resolve(storeName);
        ChangeDetectionStrategy strategy = new FastMetadataStrategy();

        BackupJob job = new BackupJob(source, storage, strategy, compression);

        assertEquals(source, job.getSourceDir());
        assertEquals(storage, job.getStorageDir());
        assertSame(strategy, job.getStrategy());
        assertEquals(compression, job.isCompressionEnabled());
    }

    @Test
    @DisplayName("getStrategy возвращает FastMetadataStrategy при передаче быстрой стратегии")
    void getStrategy_fastMetadata() {
        BackupJob job = new BackupJob(tempDir, tempDir.resolve("out"), new FastMetadataStrategy(), true);
        assertInstanceOf(FastMetadataStrategy.class, job.getStrategy());
    }

    @Test
    @DisplayName("getStrategy возвращает ReliableHashStrategy при передаче надёжной стратегии")
    void getStrategy_reliableHash() {
        BackupJob job = new BackupJob(tempDir, tempDir.resolve("out"), new ReliableHashStrategy(), false);
        assertInstanceOf(ReliableHashStrategy.class, job.getStrategy());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    @DisplayName("isCompressionEnabled возвращает точное значение флага сжатия")
    void isCompressionEnabled_returnsFlag(boolean enabled) {
        BackupJob job = new BackupJob(tempDir, tempDir.resolve("out"), new FastMetadataStrategy(), enabled);
        assertEquals(enabled, job.isCompressionEnabled());
    }

    @Test
    @DisplayName("Геттеры корректно возвращают null, если поля не заданы напрямую в package-private конструкторе")
    void getters_handleNullFields() {
        BackupJob job = new BackupJob(null, null, null, false);
        assertNull(job.getSourceDir());
        assertNull(job.getStorageDir());
        assertNull(job.getStrategy());
        assertFalse(job.isCompressionEnabled());
    }
}