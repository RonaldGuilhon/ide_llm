package com.ide_llm.controller;

import com.ide_llm.model.ExecRequest;
import com.ide_llm.service.CommandService;
import com.ide_llm.service.CommandService.ExecResult;
import javax.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/exec")
public class ExecController {

    private final CommandService commandService;

    public ExecController(CommandService commandService) {
        this.commandService = commandService;
    }

    @PostMapping
    public ResponseEntity<ExecResult> execute(@Valid @RequestBody ExecRequest request) {
        ExecResult result = commandService.execute(request);
        return ResponseEntity.ok(result);
    }

    @GetMapping("/allowed-commands")
    public ResponseEntity<Map<String, List<String>>> allowedCommands() {
        List<String> allowed = Arrays.asList(
                "ls", "dir", "pwd", "echo", "cat", "type", "head", "tail", "wc",
                "find", "grep", "tree",
                "mkdir", "touch", "cp", "mv",
                "date", "whoami", "hostname",
                "git", "python", "python3", "node", "npm"
        );
        List<String> blocked = Arrays.asList(
                "rm", "del", "rmdir", "Remove-Item",
                "curl", "wget",
                "pip", "pip3", "poetry", "uv",
                "docker", "docker-compose",
                "format", "fdisk", "mkfs",
                "shutdown", "reboot", "halt",
                "net", "netsh", "iptables",
                "sudo", "su", "runas"
        );
        Map<String, List<String>> result = new HashMap<>();
        result.put("allowed", allowed);
        result.put("blocked", blocked);
        return ResponseEntity.ok(result);
    }
}