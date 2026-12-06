package com.ide_llm.util;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.nio.file.Path;
import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.*;

class PathValidatorTest {

    @Test
    void shouldAllowValidRelativePath() {
        Path result = PathValidator.safeResolve(Paths.get("/workspace"), "src/main/java/File.java");
        assertEquals("/workspace/src/main/java/File.java", result.normalize().toString());
    }

    @Test
    void shouldBlockPathTraversal() {
        assertThrows(ResponseStatusException.class, () -> {
            PathValidator.safeResolve(Paths.get("/workspace"), "../../etc/passwd");
        });
    }

    @Test
    void shouldBlockAbsolutePathOutsideWorkspace() {
        assertThrows(ResponseStatusException.class, () -> {
            PathValidator.safeResolve(Paths.get("/workspace"), "/etc/passwd");
        });
    }

    @Test
    void shouldValidateFileName() {
        assertTrue(PathValidator.isValidFileName("file.java"));
        assertFalse(PathValidator.isValidFileName("folder/file.java"));
        assertFalse(PathValidator.isValidFileName(null));
        assertFalse(PathValidator.isValidFileName(""));
        assertFalse(PathValidator.isValidFileName(".."));
        assertFalse(PathValidator.isValidFileName("../etc/passwd"));
        assertFalse(PathValidator.isValidFileName("file<name>.java"));
    }
}