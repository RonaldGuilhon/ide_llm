package com.ide_llm.service;

import com.ide_llm.config.OllamaConfig;
import com.ide_llm.model.FileRequest;
import com.ide_llm.model.RenameRequest;
import com.ide_llm.model.WorkspaceItem;
import com.ide_llm.util.FileSystemUtils;
import com.ide_llm.util.PathValidator;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

@Service
public class WorkspaceService {

    private volatile Path workspaceRoot;
    private final Path trashRoot;

    public WorkspaceService(OllamaConfig config) {
        this.workspaceRoot = Paths.get(config.getWorkspaceRoot()).toAbsolutePath().normalize();
        this.trashRoot = Paths.get(config.getTrashRoot()).toAbsolutePath().normalize();
        try {
            Files.createDirectories(workspaceRoot);
            Files.createDirectories(trashRoot);
        } catch (IOException e) {
            throw new RuntimeException("Cannot create workspace directories", e);
        }
    }

    public Path getWorkspaceRoot() {
        return workspaceRoot;
    }

    public synchronized void setWorkspaceRoot(String newRoot) {
        if (newRoot == null || newRoot.trim().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "path is required");
        }
        Path p = Paths.get(newRoot).toAbsolutePath().normalize();
        if (!Files.exists(p) || !Files.isDirectory(p)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Directory does not exist: " + p);
        }
        this.workspaceRoot = p;
    }

    public List<WorkspaceItem> listWorkspace() {
        List<WorkspaceItem> items = new ArrayList<>();
        try (Stream<Path> stream = Files.walk(workspaceRoot)) {
            stream.filter(p -> !p.equals(workspaceRoot))
                  .filter(p -> !p.getFileName().toString().startsWith("."))
                  .forEach(p -> {
                      String rel = workspaceRoot.relativize(p).toString();
                      items.add(new WorkspaceItem(
                              rel.replace("\\", "/"),
                              Files.isDirectory(p) ? "folder" : "file"
                      ));
                  });
        } catch (IOException e) {
            throw new RuntimeException("Cannot read workspace", e);
        }
        items.sort((a, b) -> {
            int typeCompare = b.getType().compareTo(a.getType());
            if (typeCompare != 0) return typeCompare;
            return a.getPath().compareToIgnoreCase(b.getPath());
        });
        return items;
    }

    public String readFile(String path) {
        Path safePath = PathValidator.safeResolve(workspaceRoot, path);
        if (!Files.exists(safePath) || !Files.isRegularFile(safePath)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "File not found");
        }
        try {
            return new String(Files.readAllBytes(safePath), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot read file: " + e.getMessage());
        }
    }

    public void writeFile(FileRequest request) {
        if (request.getPath() == null || request.getPath().trim().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "path is required");
        }
        Path safePath = PathValidator.safeResolve(workspaceRoot, request.getPath());
        try {
            Files.createDirectories(safePath.getParent());
            Files.write(safePath, request.getContent().getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Cannot write file: " + e.getMessage());
        }
    }

    public void deleteFile(String path) {
        Path safePath = PathValidator.safeResolve(workspaceRoot, path);
        if (!Files.exists(safePath)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "File not found");
        }
        try {
            if (Files.isDirectory(safePath)) {
                FileSystemUtils.deleteRecursively(safePath);
            } else {
                Files.delete(safePath);
            }
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Cannot delete file: " + e.getMessage());
        }
    }

    public void removeFromWorkspace(String path) {
        Path safePath = PathValidator.safeResolve(workspaceRoot, path);
        if (!Files.exists(safePath)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "File not found");
        }
        String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss_SSS"));
        String trashName = timestamp + "_" + safePath.getFileName().toString();
        Path trashDest = trashRoot.resolve(trashName);
        try {
            Files.move(safePath, trashDest, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Cannot move to trash: " + e.getMessage());
        }
    }

    public void renameFile(RenameRequest request) {
        Path oldSafe = PathValidator.safeResolve(workspaceRoot, request.getOldPath());
        Path newSafe = PathValidator.safeResolve(workspaceRoot, request.getNewPath());

        if (!Files.exists(oldSafe)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "File not found");
        }
        if (Files.exists(newSafe)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Destination already exists");
        }
        try {
            Files.createDirectories(newSafe.getParent());
            Files.move(oldSafe, newSafe);
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Cannot rename: " + e.getMessage());
        }
    }

    public void applyChanges(List<FileChangeRequest> changes) {
        for (FileChangeRequest change : changes) {
            if (change.getPath() == null || change.getPath().trim().isEmpty()) continue;
            Path safePath = PathValidator.safeResolve(workspaceRoot, change.getPath());
            try {
                Files.createDirectories(safePath.getParent());
                Files.write(safePath, change.getContent().getBytes(StandardCharsets.UTF_8));
            } catch (IOException e) {
                throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                        "Cannot apply changes to " + change.getPath() + ": " + e.getMessage());
            }
        }
    }

    public static class FileChangeRequest {
        private String path;
        private String content;
        public String getPath() { return path; }
        public void setPath(String path) { this.path = path; }
        public String getContent() { return content; }
        public void setContent(String content) { this.content = content; }
    }
}