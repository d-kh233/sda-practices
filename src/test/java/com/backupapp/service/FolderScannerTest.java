package com.backupapp.service;

import com.backupapp.model.FileEntry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class FolderScannerTest {

    private FolderScanner scanner;

    @TempDir
    Path tempDir;

    @BeforeEach
    void setUp() {
        scanner = new FolderScanner();
    }

    @Test
    @DisplayName("scan: пустая папка возвращает пустую карту")
    void scan_emptyFolder_returnsEmptyMap() throws IOException {
        Map<String, FileEntry> result = scanner.scan(tempDir);
        assertTrue(result.isEmpty());
    }

    @Test
    @DisplayName("scan: пустые подпапки не попадают в список файлов")
    void scan_onlyEmptySubdirectories_returnsEmptyMap() throws IOException {
        Files.createDirectories(tempDir.resolve("a/b/c"));
        Files.createDirectories(tempDir.resolve("empty"));
        assertTrue(scanner.scan(tempDir).isEmpty());
    }

    @Test
    @DisplayName("scan: одиночный файл в корне корректно считывается с размером")
    void scan_singleFile_returnsExactSizeAndNullHash() throws IOException {
        Path file = tempDir.resolve("doc.txt");
        byte[] content = "hello world".getBytes();
        Files.write(file, content);

        Map<String, FileEntry> result = scanner.scan(tempDir);
        assertEquals(1, result.size());
        FileEntry entry = result.get("doc.txt");
        assertNotNull(entry);
        assertEquals("doc.txt", entry.path());
        assertEquals(content.length, entry.size());
        assertNull(entry.hash());
    }

    @Test
    @DisplayName("scan: файл нулевого размера корректно учитывается")
    void scan_zeroByteFile_isIncluded() throws IOException {
        Files.createFile(tempDir.resolve("empty.dat"));
        Map<String, FileEntry> result = scanner.scan(tempDir);
        assertEquals(1, result.size());
        assertEquals(0L, result.get("empty.dat").size());
    }

    @Test
    @DisplayName("scan: вложенные файлы отсортированы по алфавиту с прямыми слешами '/'")
    void scan_nestedFiles_sortedWithForwardSlashes() throws IOException {
        Files.createDirectories(tempDir.resolve("z_dir"));
        Files.createDirectories(tempDir.resolve("a_dir/sub"));
        Files.writeString(tempDir.resolve("z_dir/last.txt"), "1");
        Files.writeString(tempDir.resolve("a_dir/sub/first.txt"), "123");
        Files.writeString(tempDir.resolve("mid.txt"), "12");

        Map<String, FileEntry> result = scanner.scan(tempDir);
        assertEquals(List.of("a_dir/sub/first.txt", "mid.txt", "z_dir/last.txt"), List.copyOf(result.keySet()));
    }

    @Test
    @DisplayName("scan: несуществующая папка выбрасывает IOException")
    void scan_nonExistentFolder_throwsIOException() {
        Path missing = tempDir.resolve("does_not_exist");
        assertThrows(NoSuchFileException.class, () -> scanner.scan(missing));
    }

    @ParameterizedTest(name = "rel={0}")
    @CsvSource({
        "file.txt",
        "sub/file.txt",
        "a/b/c/deep.log",
        "folder with spaces/test data.json",
        "кириллица/файл.txt"
    })
    @DisplayName("toRelativePath строит относительный путь со слешами '/'")
    void toRelativePath_variousDepths_usesForwardSlashes(String relative) {
        Path file = tempDir.resolve(relative);
        assertEquals(relative, FolderScanner.toRelativePath(tempDir, file));
    }

    @Test
    @DisplayName("toRelativePath при одинаковых путях возвращает пустую строку")
    void toRelativePath_samePath_returnsEmptyString() {
        assertEquals("", FolderScanner.toRelativePath(tempDir, tempDir));
    }
}