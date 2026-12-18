package com.backupapp.service;

import com.backupapp.model.BackupManifest;
import com.backupapp.model.BackupType;
import com.backupapp.model.FileEntry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class BackupCatalogTest {

    private BackupCatalog catalog;

    @TempDir
    Path tempDir;

    private Path storageDir;
    private Path sourceDir;

    @BeforeEach
    void setUp() throws IOException {
        catalog = new BackupCatalog();
        storageDir = Files.createDirectory(tempDir.resolve("storage")).toRealPath();
        sourceDir = Files.createDirectory(tempDir.resolve("source")).toRealPath();
    }

    private BackupManifest createManifest(String id, BackupType type, String parentId, Path source) {
        BackupManifest m = new BackupManifest();
        m.setId(id);
        m.setType(type);
        m.setCreatedAt("2026-12-17T10:00:00");
        m.setParentId(parentId);
        m.setSourceFolder(source != null ? source.toString() : null);
        m.setStrategyName("Быстрая");
        m.setFiles(List.of(new FileEntry("a.txt", 5, 100L, "abc")));
        return m;
    }

    @ParameterizedTest
    @CsvSource({
        "20260101_000000_001, FULL, backup_20260101_000000_001_full.zip, backup_20260101_000000_001_full.json",
        "20260101_000001_002, INCREMENTAL, backup_20260101_000001_002_incr.zip, backup_20260101_000001_002_incr.json",
        "id1, FULL, backup_id1_full.zip, backup_id1_full.json",
        "id2, INCREMENTAL, backup_id2_incr.zip, backup_id2_incr.json",
        "test_99, FULL, backup_test_99_full.zip, backup_test_99_full.json"
    })
    @DisplayName("archivePath и manifestPath формируют корректные имена файлов")
    void archiveAndManifestPath_generateExpectedNames(String id, BackupType type, String expectedZip, String expectedJson) {
        BackupManifest m = createManifest(id, type, null, sourceDir);
        assertEquals(storageDir.resolve(expectedZip), catalog.archivePath(storageDir, m));
        assertEquals(storageDir.resolve(expectedJson), catalog.manifestPath(storageDir, m));
    }

    @Test
    @DisplayName("loadAll: несуществующая или пустая папка возвращает пустой список")
    void loadAll_emptyOrMissingDir_returnsEmpty() throws IOException {
        assertTrue(catalog.loadAll(storageDir).isEmpty());
        assertTrue(catalog.loadAll(tempDir.resolve("missing")).isEmpty());
    }

    @Test
    @DisplayName("save и loadAll: сохраняет манифесты, сортирует по id, не оставляет .tmp и игнорирует мусор")
    void saveAndLoadAll_sortsByIdAndIgnoresCorruptedOrUnrelated() throws IOException {
        BackupManifest m2 = createManifest("20261217_100002_000", BackupType.INCREMENTAL, "20261217_100001_000", sourceDir);
        BackupManifest m1 = createManifest("20261217_100001_000", BackupType.FULL, null, sourceDir);
        catalog.save(storageDir, m2);
        catalog.save(storageDir, m1);

        Files.writeString(storageDir.resolve("backup_broken.json"), "{not-valid-json");
        Files.writeString(storageDir.resolve("other.json"), "{\"id\":\"x\"}");
        Files.writeString(storageDir.resolve("backup_empty.json"), "{}");

        List<BackupManifest> loaded = catalog.loadAll(storageDir);
        assertEquals(2, loaded.size());
        assertEquals("20261217_100001_000", loaded.get(0).getId());
        assertEquals("20261217_100002_000", loaded.get(1).getId());
        assertFalse(Files.exists(storageDir.resolve("backup_20261217_100001_000_full.json.tmp")));
    }

    @Test
    @DisplayName("findLast: находит последнюю копию строго для указанной исходной папки")
    void findLast_filtersBySourceFolder() throws IOException {
        Path otherSource = Files.createDirectory(tempDir.resolve("other")).toRealPath();
        assertTrue(catalog.findLast(storageDir, sourceDir).isEmpty());

        catalog.save(storageDir, createManifest("20261217_100001_000", BackupType.FULL, null, sourceDir));
        catalog.save(storageDir, createManifest("20261217_100002_000", BackupType.INCREMENTAL, "20261217_100001_000", sourceDir));
        catalog.save(storageDir, createManifest("20261217_100003_000", BackupType.FULL, null, otherSource));

        Optional<BackupManifest> lastForSource = catalog.findLast(storageDir, sourceDir);
        assertTrue(lastForSource.isPresent());
        assertEquals("20261217_100002_000", lastForSource.get().getId());

        Optional<BackupManifest> lastForOther = catalog.findLast(storageDir, otherSource);
        assertTrue(lastForOther.isPresent());
        assertEquals("20261217_100003_000", lastForOther.get().getId());

        assertTrue(catalog.findLast(storageDir, tempDir.resolve("unknown")).isEmpty());
    }

    @Test
    @DisplayName("buildChain: строит цепочку от FULL до выбранного INCR и ловит разрывы/циклы")
    void buildChain_validAndBrokenChains() throws IOException, BackupException {
        BackupManifest full = createManifest("1", BackupType.FULL, null, sourceDir);
        BackupManifest incr1 = createManifest("2", BackupType.INCREMENTAL, "1", sourceDir);
        BackupManifest incr2 = createManifest("3", BackupType.INCREMENTAL, "2", sourceDir);
        catalog.save(storageDir, full);
        catalog.save(storageDir, incr1);
        catalog.save(storageDir, incr2);

        List<BackupManifest> chainFull = catalog.buildChain(storageDir, full);
        assertEquals(1, chainFull.size());

        List<BackupManifest> chainIncr2 = catalog.buildChain(storageDir, incr2);
        assertEquals(List.of("1", "2", "3"), chainIncr2.stream().map(BackupManifest::getId).toList());

        // Разрыв цепочки (нет родителя)
        BackupManifest orphan = createManifest("4", BackupType.INCREMENTAL, "999", sourceDir);
        catalog.save(storageDir, orphan);
        assertThrows(BackupException.class, () -> catalog.buildChain(storageDir, orphan));

        // Цикл в parentId
        BackupManifest cyc1 = createManifest("5", BackupType.INCREMENTAL, "6", sourceDir);
        BackupManifest cyc2 = createManifest("6", BackupType.INCREMENTAL, "5", sourceDir);
        catalog.save(storageDir, cyc1);
        catalog.save(storageDir, cyc2);
        assertThrows(BackupException.class, () -> catalog.buildChain(storageDir, cyc1));
    }

    @Test
    @DisplayName("findDependents: находит прямых и косвенных потомков, не затрагивая другие ветки")
    void findDependents_returnsTransitiveDependentsOnly() throws IOException {
        BackupManifest full = createManifest("1", BackupType.FULL, null, sourceDir);
        BackupManifest incr1 = createManifest("2", BackupType.INCREMENTAL, "1", sourceDir);
        BackupManifest incr2 = createManifest("3", BackupType.INCREMENTAL, "2", sourceDir);
        BackupManifest otherFull = createManifest("4", BackupType.FULL, null, sourceDir);
        catalog.save(storageDir, full);
        catalog.save(storageDir, incr1);
        catalog.save(storageDir, incr2);
        catalog.save(storageDir, otherFull);

        assertEquals(List.of("2", "3"), catalog.findDependents(storageDir, full).stream().map(BackupManifest::getId).toList());
        assertEquals(List.of("3"), catalog.findDependents(storageDir, incr1).stream().map(BackupManifest::getId).toList());
        assertTrue(catalog.findDependents(storageDir, incr2).isEmpty());
        assertTrue(catalog.findDependents(storageDir, otherFull).isEmpty());
    }

    @Test
    @DisplayName("cleanUpUnfinished: удаляет .tmp и осиротевшие .zip, сохраняя валидные пары и чужие файлы")
    void cleanUpUnfinished_removesOnlyTempAndOrphanZip() throws IOException {
        BackupManifest valid = createManifest("1", BackupType.FULL, null, sourceDir);
        catalog.save(storageDir, valid);
        Path validZip = Files.createFile(catalog.archivePath(storageDir, valid));
        Path orphanZip = Files.createFile(storageDir.resolve("backup_2_full.zip"));
        Path tempFile = Files.createFile(storageDir.resolve("backup_3_incr.json.tmp"));
        Path userZip = Files.createFile(storageDir.resolve("my_archive.zip"));

        catalog.cleanUpUnfinished(storageDir);

        assertTrue(Files.exists(validZip));
        assertTrue(Files.exists(userZip));
        assertFalse(Files.exists(orphanZip));
        assertFalse(Files.exists(tempFile));
    }

    @Test
    @DisplayName("delete: удаляет пару .json и .zip и не падает при отсутствии одного из файлов")
    void delete_removesManifestAndArchiveSafely() throws IOException {
        BackupManifest m1 = createManifest("1", BackupType.FULL, null, sourceDir);
        BackupManifest m2 = createManifest("2", BackupType.FULL, null, sourceDir);
        catalog.save(storageDir, m1);
        Files.createFile(catalog.archivePath(storageDir, m1));
        catalog.save(storageDir, m2);

        catalog.delete(storageDir, m1);
        assertFalse(Files.exists(catalog.manifestPath(storageDir, m1)));
        assertFalse(Files.exists(catalog.archivePath(storageDir, m1)));

        // Удаление, когда zip уже отсутствует
        catalog.delete(storageDir, m2);
        assertFalse(Files.exists(catalog.manifestPath(storageDir, m2)));

        // Повторное удаление уже удалённой копии
        assertDoesNotThrow(() -> catalog.delete(storageDir, m1));
    }
}