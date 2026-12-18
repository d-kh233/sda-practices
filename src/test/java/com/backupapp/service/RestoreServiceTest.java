package com.backupapp.service;

import com.backupapp.model.BackupJob;
import com.backupapp.model.BackupJobBuilder;
import com.backupapp.model.BackupManifest;
import com.backupapp.strategy.FastMetadataStrategy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;

import static org.junit.jupiter.api.Assertions.*;

class RestoreServiceTest {

    private BackupCatalog catalog;
    private BackupService backupService;
    private RestoreService restoreService;

    @TempDir
    Path tempDir;

    private Path sourceDir;
    private Path storageDir;
    private Path restoreDir;

    @BeforeEach
    void setUp() throws IOException {
        catalog = new BackupCatalog();
        ZipArchiver archiver = new ZipArchiver();
        backupService = new BackupService(catalog, archiver, new FolderScanner());
        restoreService = new RestoreService(catalog, archiver);

        sourceDir = Files.createDirectory(tempDir.resolve("source")).toRealPath();
        storageDir = Files.createDirectory(tempDir.resolve("storage")).toRealPath();
        restoreDir = tempDir.resolve("restored");
    }

    private BackupJob job() {
        return new BackupJobBuilder()
                .sourceFolder(sourceDir.toString())
                .storageFolder(storageDir.toString())
                .changeDetection(new FastMetadataStrategy())
                .compression(true)
                .build();
    }

    @Test
    @DisplayName("restore: восстанавливает полную копию и создаёт целевую папку автоматически")
    void restore_fullBackup_createsDirAndExtractsFiles() throws Exception {
        Files.writeString(sourceDir.resolve("a.txt"), "alpha");
        Files.createDirectories(sourceDir.resolve("sub"));
        Files.writeString(sourceDir.resolve("sub/b.txt"), "beta");

        BackupManifest full = backupService.createFull(job());
        int count = restoreService.restore(storageDir, full, restoreDir);

        assertEquals(2, count);
        assertEquals("alpha", Files.readString(restoreDir.resolve("a.txt")));
        assertEquals("beta", Files.readString(restoreDir.resolve("sub/b.txt")));
    }

    @Test
    @DisplayName("restore: восстанавливает цепочку FULL + INCR с обновлением изменённого файла")
    void restore_fullAndIncrement_appliesModifications() throws Exception {
        Path file = sourceDir.resolve("doc.txt");
        Files.writeString(file, "v1");
        BackupManifest full = backupService.createFull(job());

        Files.writeString(file, "v2 updated");
        Files.setLastModifiedTime(file, FileTime.fromMillis(System.currentTimeMillis() + 5000));
        Files.writeString(sourceDir.resolve("new.txt"), "added");
        BackupManifest incr = backupService.createIncremental(job());

        int count = restoreService.restore(storageDir, incr, restoreDir);

        assertEquals(2, count);
        assertEquals("v2 updated", Files.readString(restoreDir.resolve("doc.txt")));
        assertEquals("added", Files.readString(restoreDir.resolve("new.txt")));
    }

    @Test
    @DisplayName("restore: удалённые в инкрементальной копии файлы удаляются при восстановлении")
    void restore_incrementalWithDeletion_deletesRemovedFiles() throws Exception {
        Path removable = sourceDir.resolve("temp.txt");
        Files.writeString(sourceDir.resolve("keep.txt"), "keep");
        Files.writeString(removable, "bye");
        backupService.createFull(job());

        Files.delete(removable);
        BackupManifest incr = backupService.createIncremental(job());

        int count = restoreService.restore(storageDir, incr, restoreDir);

        assertEquals(1, count);
        assertTrue(Files.exists(restoreDir.resolve("keep.txt")));
        assertFalse(Files.exists(restoreDir.resolve("temp.txt")));
    }

    @Test
    @DisplayName("restore: позволяет восстановиться на более раннюю копию в цепочке (откат во времени)")
    void restore_pointInTimeToFull_ignoresLaterIncrements() throws Exception {
        Files.writeString(sourceDir.resolve("doc.txt"), "v1");
        BackupManifest full = backupService.createFull(job());

        Files.writeString(sourceDir.resolve("doc.txt"), "v2-later");
        Files.setLastModifiedTime(sourceDir.resolve("doc.txt"), FileTime.fromMillis(System.currentTimeMillis() + 5000));
        backupService.createIncremental(job());

        restoreService.restore(storageDir, full, restoreDir);
        assertEquals("v1", Files.readString(restoreDir.resolve("doc.txt")));
    }

    @Test
    @DisplayName("restore: выбрасывает BackupException, если отсутствует ZIP-архив одной из копий цепочки")
    void restore_missingArchiveZip_throwsBackupException() throws Exception {
        Files.writeString(sourceDir.resolve("a.txt"), "v1");
        BackupManifest full = backupService.createFull(job());
        Files.writeString(sourceDir.resolve("b.txt"), "v2");
        BackupManifest incr = backupService.createIncremental(job());

        Files.delete(catalog.archivePath(storageDir, full));

        assertThrows(BackupException.class, () -> restoreService.restore(storageDir, incr, restoreDir));
    }

    @Test
    @DisplayName("restore: выбрасывает BackupException при повреждённой цепочке манифестов")
    void restore_brokenChain_throwsBackupException() throws Exception {
        Files.writeString(sourceDir.resolve("a.txt"), "v1");
        BackupManifest full = backupService.createFull(job());
        Files.writeString(sourceDir.resolve("b.txt"), "v2");
        BackupManifest incr = backupService.createIncremental(job());

        Files.delete(catalog.manifestPath(storageDir, full));

        assertThrows(BackupException.class, () -> restoreService.restore(storageDir, incr, restoreDir));
    }

    @Test
    @DisplayName("restore: перезаписывает существующие файлы в целевой папке")
    void restore_existingDestination_overwritesFile() throws Exception {
        Files.writeString(sourceDir.resolve("a.txt"), "fresh");
        BackupManifest full = backupService.createFull(job());

        Files.createDirectories(restoreDir);
        Files.writeString(restoreDir.resolve("a.txt"), "stale");

        restoreService.restore(storageDir, full, restoreDir);
        assertEquals("fresh", Files.readString(restoreDir.resolve("a.txt")));
    }
}