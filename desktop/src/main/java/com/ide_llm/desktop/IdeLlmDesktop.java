package com.ide_llm.desktop;

import javafx.application.Application;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.*;
import javafx.stage.DirectoryChooser;
import javafx.stage.Stage;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * IDE desktop (JavaFX) estilo VS Code.
 * Chat integrado ao Ollama via backend local (/api/chat).
 */
public class IdeLlmDesktop extends Application {

    private static final String DEFAULT_API_BASE = "http://localhost:8080/api";
    private static final String DEFAULT_MODEL = "qwen2.5-coder:7b";
    private static final String SYSTEM_PROMPT =
            "Voce e o assistente de IA integrado ao ide_llm, uma IDE local especializada em desenvolvimento de software. " +
            "Responda em portugues quando o usuario falar portugues. Seja objetivo, tecnico e pratico. " +
            "Ajude com: explicacao de codigo, bugs, refatoracao, testes, arquitetura, performance, seguranca, Git e comandos. " +
            "Quando gerar codigo, prefira codigo completo e pronto para uso. " +
            "Quando sugerir comandos de terminal, use blocos markdown ```bash```. " +
            "Quando sugerir alteracoes em arquivos, indique claramente o caminho do arquivo.";

    private TextField apiBaseField;
    private PasswordField apiKeyField;
    private ComboBox<String> modelBox;
    private Label statusLabel;
    private Label ollamaLabel;
    private Label cursorLabel;
    private Label workspaceLabel;

    private TreeView<String> explorer;
    private TabPane editorTabs;
    private TextArea chatHistory;
    private TextArea promptArea;
    private TextArea terminalArea;
    private TextField terminalInput;
    private TextArea outputArea;
    private Button sendButton;
    private List<Map<String, String>> conversation = new ArrayList<Map<String, String>>();

    @Override
    public void start(Stage primaryStage) {
        primaryStage.setTitle("ide_llm — IDE local (Ollama)");
        primaryStage.setMinWidth(1320);
        primaryStage.setMinHeight(820);

        BorderPane root = new BorderPane();
        root.setTop(buildTop());
        root.setLeft(buildActivityAndSidebar());
        root.setCenter(buildEditorAndBottom());
        root.setRight(buildChatPanel());
        root.setBottom(buildStatusBar());

        Scene scene = new Scene(root, 1500, 900);
        java.net.URL css = getClass().getResource("/style.css");
        if (css != null) scene.getStylesheets().add(css.toExternalForm());
        installShortcuts(scene);

        primaryStage.setScene(scene);
        primaryStage.show();

        log("IDE iniciada.");
        log("1) Inicie o Ollama (app Ollama ou: ollama serve)");
        log("2) Baixe o modelo: ollama pull " + DEFAULT_MODEL);
        log("3) Inicie o backend: docker compose up -d --build  (ou mvn spring-boot:run)");
        log("4) Clique em 'Conectar/Testar' para validar backend + Ollama.");
        refreshWorkspace();
        refreshModels();
        checkStatus();
    }

    private VBox buildTop() {
        MenuBar menuBar = buildMenuBar();

        apiBaseField = new TextField(DEFAULT_API_BASE);
        apiBaseField.setPrefWidth(250);
        apiKeyField = new PasswordField();
        apiKeyField.setText("change-me-in-production");
        apiKeyField.setPrefWidth(170);

        modelBox = new ComboBox<String>();
        modelBox.setEditable(true);
        modelBox.getItems().add(DEFAULT_MODEL);
        modelBox.setValue(DEFAULT_MODEL);
        modelBox.setPrefWidth(220);

        Button testBtn = new Button("Conectar/Testar");
        testBtn.setOnAction(e -> { checkStatus(); refreshModels(); refreshWorkspace(); });
        Button openFolderBtn = new Button("Abrir pasta");
        openFolderBtn.setOnAction(e -> openFolderPicker());
        Button refreshWsBtn = new Button("Atualizar");
        refreshWsBtn.setOnAction(e -> refreshWorkspace());
        Button saveBtn = new Button("Salvar");
        saveBtn.setOnAction(e -> saveCurrentTab());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        ollamaLabel = new Label("Ollama: verificando...");
        ollamaLabel.getStyleClass().add("pill-label");

        HBox toolbar = new HBox(8,
                new Label("API:"), apiBaseField,
                new Label("API Key:"), apiKeyField,
                new Label("Modelo:"), modelBox,
                testBtn, new Separator(Orientation.VERTICAL),
                openFolderBtn, refreshWsBtn, saveBtn,
                spacer, ollamaLabel);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        toolbar.setPadding(new Insets(6, 10, 6, 10));
        toolbar.getStyleClass().add("top-toolbar");

        VBox top = new VBox(menuBar, toolbar);
        top.getStyleClass().add("top-box");
        return top;
    }

    private MenuBar buildMenuBar() {
        Menu file = new Menu("Arquivo");
        MenuItem miOpenFolder = new MenuItem("Abrir pasta...");
        miOpenFolder.setAccelerator(new KeyCodeCombination(KeyCode.O, KeyCombination.CONTROL_DOWN, KeyCombination.SHIFT_DOWN));
        miOpenFolder.setOnAction(e -> openFolderPicker());
        MenuItem miOpenFolderPath = new MenuItem("Abrir pasta por caminho...");
        miOpenFolderPath.setOnAction(e -> openFolderByPath());
        MenuItem miNew = new MenuItem("Novo arquivo");
        miNew.setAccelerator(new KeyCodeCombination(KeyCode.N, KeyCombination.CONTROL_DOWN));
        miNew.setOnAction(e -> createNewFile());
        MenuItem miSave = new MenuItem("Salvar");
        miSave.setAccelerator(new KeyCodeCombination(KeyCode.S, KeyCombination.CONTROL_DOWN));
        miSave.setOnAction(e -> saveCurrentTab());
        MenuItem miClose = new MenuItem("Fechar aba");
        miClose.setAccelerator(new KeyCodeCombination(KeyCode.W, KeyCombination.CONTROL_DOWN));
        miClose.setOnAction(e -> closeCurrentTab());
        MenuItem miRefresh = new MenuItem("Atualizar workspace");
        miRefresh.setOnAction(e -> refreshWorkspace());
        file.getItems().addAll(miOpenFolder, miOpenFolderPath, new SeparatorMenuItem(), miNew, miSave, miClose, new SeparatorMenuItem(), miRefresh);

        Menu edit = new Menu("Editar");
        MenuItem miCopyPath = new MenuItem("Copiar caminho do arquivo");
        miCopyPath.setOnAction(e -> copyCurrentPath());
        MenuItem miFind = new MenuItem("Focar terminal");
        miFind.setOnAction(e -> terminalInput.requestFocus());
        edit.getItems().addAll(miCopyPath, miFind);

        Menu view = new Menu("Exibir");
        MenuItem miWelcome = new MenuItem("Abrir boas-vindas");
        miWelcome.setOnAction(e -> openWelcomeTab());
        view.getItems().addAll(miWelcome);

        Menu run = new Menu("Executar");
        MenuItem miRun = new MenuItem("Executar comando no terminal");
        miRun.setOnAction(e -> terminalInput.requestFocus());
        run.getItems().addAll(miRun);

        Menu ai = new Menu("IA (Ollama)");
        MenuItem miExplain = new MenuItem("Explicar codigo selecionado");
        miExplain.setOnAction(e -> quickAction("Explique este codigo de forma clara e aponte possiveis problemas:\n\n"));
        MenuItem miFix = new MenuItem("Corrigir bug");
        miFix.setOnAction(e -> quickAction("Encontre e corrija bugs neste codigo. Mostre o codigo corrigido:\n\n"));
        MenuItem miRefactor = new MenuItem("Refatorar");
        miRefactor.setOnAction(e -> quickAction("Refatore este codigo mantendo o comportamento, melhorando legibilidade e boas praticas:\n\n"));
        MenuItem miTests = new MenuItem("Gerar testes");
        miTests.setOnAction(e -> quickAction("Gere testes unitarios para este codigo (JUnit/Mockito quando apropriado):\n\n"));
        ai.getItems().addAll(miExplain, miFix, miRefactor, miTests);

        Menu help = new Menu("Ajuda");
        MenuItem miAbout = new MenuItem("Sobre");
        miAbout.setOnAction(e -> showInfo("ide_llm\n\nIDE local com chat IA via Ollama (backend Spring Boot).\nUse o painel 'Chat IA' para desenvolvimento."));
        help.getItems().addAll(miAbout);

        MenuBar mb = new MenuBar(file, edit, view, run, ai, help);
        mb.getStyleClass().add("menu-bar-dark");
        return mb;
    }

    private HBox buildActivityAndSidebar() {
        VBox activity = new VBox(8);
        activity.setPadding(new Insets(10, 6, 10, 6));
        activity.setAlignment(Pos.TOP_CENTER);
        activity.getStyleClass().add("activity-bar");
        Label filesIcon = activityIcon("EX");
        Label chatIcon = activityIcon("AI");
        Label termIcon = activityIcon(">_");
        filesIcon.setTooltip(new Tooltip("Explorador"));
        chatIcon.setTooltip(new Tooltip("Focar chat IA"));
        termIcon.setTooltip(new Tooltip("Focar terminal"));
        chatIcon.setOnMouseClicked(e -> promptArea.requestFocus());
        termIcon.setOnMouseClicked(e -> terminalInput.requestFocus());
        activity.getChildren().addAll(filesIcon, chatIcon, termIcon);

        VBox sidebar = buildExplorerSidebar();
        HBox wrap = new HBox(activity, sidebar);
        HBox.setHgrow(sidebar, Priority.ALWAYS);
        return wrap;
    }

    private Label activityIcon(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("activity-icon");
        l.setMinWidth(34);
        l.setAlignment(Pos.CENTER);
        return l;
    }

    private VBox buildExplorerSidebar() {
        Label title = new Label("EXPLORADOR");
        title.getStyleClass().add("sidebar-title");
        Button openFolder = miniButton("Pasta", e -> openFolderPicker());
        Button newFile = miniButton("+Arq", e -> createNewFile());
        Button newFolder = miniButton("+Dir", e -> createNewFolder());
        Button refresh = miniButton("↻", e -> refreshWorkspace());
        Region sp = new Region(); HBox.setHgrow(sp, Priority.ALWAYS);
        HBox actions = new HBox(6, title, sp, openFolder, newFile, newFolder, refresh);
        actions.setAlignment(Pos.CENTER_LEFT);
        actions.setPadding(new Insets(8, 8, 6, 8));
        actions.getStyleClass().add("sidebar-header");

        explorer = buildExplorer();
        VBox.setVgrow(explorer, Priority.ALWAYS);

        workspaceLabel = new Label("Workspace: (via backend)");
        workspaceLabel.getStyleClass().add("muted-label");
        workspaceLabel.setPadding(new Insets(6, 8, 8, 8));
        workspaceLabel.setWrapText(true);

        VBox box = new VBox(actions, explorer, workspaceLabel);
        box.setPrefWidth(310);
        box.setMinWidth(240);
        box.getStyleClass().add("sidebar");
        return box;
    }

    private Button miniButton(String text, javafx.event.EventHandler<javafx.event.ActionEvent> handler) {
        Button b = new Button(text);
        b.setOnAction(handler);
        b.getStyleClass().add("mini-button");
        return b;
    }

    private SplitPane buildEditorAndBottom() {
        editorTabs = new TabPane();
        editorTabs.getStyleClass().add("editor-tabs");
        editorTabs.setTabClosingPolicy(TabPane.TabClosingPolicy.ALL_TABS);
        openWelcomeTab();

        TabPane bottom = buildBottomPanel();
        SplitPane split = new SplitPane(editorTabs, bottom);
        split.setOrientation(Orientation.VERTICAL);
        split.setDividerPositions(0.72);
        split.getStyleClass().add("main-split");
        return split;
    }

    private void openWelcomeTab() {
        for (Tab t : editorTabs.getTabs()) {
            if ("Bem-vindo".equals(t.getText())) { editorTabs.getSelectionModel().select(t); return; }
        }
        TextArea t = new TextArea();
        t.setEditable(false);
        t.setWrapText(true);
        t.setText("ide_llm — IDE local com IA (Ollama)\n\n" +
                "Esta IDE usa o backend local para falar com o Ollama. O Ollama roda por tras (servico local).\n\n" +
                "Passo a passo:\n" +
                "1. Inicie o Ollama no PC: abra o app Ollama ou rode 'ollama serve'.\n" +
                "2. Instale um modelo: ollama pull qwen2.5-coder:7b\n" +
                "3. Inicie o backend: docker compose up -d --build (ou mvn spring-boot:run).\n" +
                "4. Aqui na IDE, clique em 'Conectar/Testar'.\n\n" +
                "Uso:\n" +
                "- Explorador (esquerda): abra/crie/renomeie/remova arquivos do workspace.\n" +
                "- Editor (centro): edite e salve (Ctrl+S).\n" +
                "- Chat IA (direita): peca para explicar, corrigir, refatorar ou gerar testes.\n" +
                "- Terminal (abaixo): executa comandos permitidos pelo backend.\n\n" +
                "Atalhos: Ctrl+S salvar | Ctrl+N novo arquivo | Ctrl+W fechar aba | Ctrl+Enter enviar chat.\n");
        t.getStyleClass().add("welcome-area");
        Tab tab = new Tab("Bem-vindo", t);
        tab.setClosable(true);
        editorTabs.getTabs().add(tab);
        editorTabs.getSelectionModel().select(tab);
    }

    private TabPane buildBottomPanel() {
        TabPane bottom = new TabPane();
        bottom.getStyleClass().add("bottom-panel");
        bottom.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);

        // Terminal
        terminalArea = new TextArea();
        terminalArea.setEditable(false);
        terminalArea.setWrapText(false);
        terminalArea.getStyleClass().add("terminal-area");
        terminalInput = new TextField();
        terminalInput.setPromptText("Digite um comando (ex: dir, git status, node -v) e pressione Enter");
        terminalInput.setOnAction(e -> runTerminalCommand());
        Button runBtn = new Button("Executar");
        runBtn.setOnAction(e -> runTerminalCommand());
        Button clearTerm = new Button("Limpar");
        clearTerm.setOnAction(e -> terminalArea.clear());
        HBox termRow = new HBox(8, new Label(">"), terminalInput, runBtn, clearTerm);
        HBox.setHgrow(terminalInput, Priority.ALWAYS);
        termRow.setAlignment(Pos.CENTER_LEFT);
        termRow.setPadding(new Insets(6));
        VBox termBox = new VBox(0, terminalArea, termRow);
        VBox.setVgrow(terminalArea, Priority.ALWAYS);
        Tab termTab = new Tab("Terminal", termBox);

        // Output
        outputArea = new TextArea();
        outputArea.setEditable(false);
        outputArea.setWrapText(true);
        outputArea.getStyleClass().add("output-area");
        Tab outTab = new Tab("Saida", outputArea);

        // Problems (placeholder simples)
        TextArea problems = new TextArea("Nenhum problema detectado.\n\nDica: use o Chat IA para analisar erros/stack traces.");
        problems.setEditable(false);
        problems.setWrapText(true);
        problems.getStyleClass().add("output-area");
        Tab probTab = new Tab("Problemas", problems);

        bottom.getTabs().addAll(termTab, outTab, probTab);
        return bottom;
    }

    private VBox buildChatPanel() {
        Label title = new Label("CHAT IA (Ollama)");
        title.getStyleClass().add("panel-title");
        Label subtitle = new Label("Assistente especializado em desenvolvimento");
        subtitle.getStyleClass().add("muted-label");

        chatHistory = new TextArea();
        chatHistory.setEditable(false);
        chatHistory.setWrapText(true);
        chatHistory.setPromptText("Converse com a IA. O backend encaminha para o Ollama local.");
        VBox.setVgrow(chatHistory, Priority.ALWAYS);

        promptArea = new TextArea();
        promptArea.setPromptText("Pergunte algo... (Ctrl+Enter para enviar)\nEx: explique este erro, gere testes, refatore este arquivo");
        promptArea.setPrefRowCount(5);
        promptArea.setWrapText(true);
        promptArea.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER && e.isControlDown()) {
                sendChat();
                e.consume();
            }
        });

        sendButton = new Button("Enviar (Ctrl+Enter)");
        sendButton.getStyleClass().add("primary-button");
        sendButton.setOnAction(e -> sendChat());
        Button clearBtn = new Button("Limpar");
        clearBtn.setOnAction(e -> { conversation.clear(); chatHistory.clear(); log("Chat limpo."); });
        Button copyBtn = new Button("Copiar ultima resposta");
        copyBtn.setOnAction(e -> copyLastAssistantReply());
        HBox actions = new HBox(8, sendButton, clearBtn);
        actions.setAlignment(Pos.CENTER_LEFT);

        FlowPane quick = new FlowPane(6, 6);
        quick.getChildren().addAll(
                quickBtn("Explicar seleção", () -> quickAction("Explique este codigo:\n\n")),
                quickBtn("Corrigir", () -> quickAction("Corrija bugs e melhore este codigo:\n\n")),
                quickBtn("Refatorar", () -> quickAction("Refatore este codigo mantendo comportamento:\n\n")),
                quickBtn("Gerar testes", () -> quickAction("Gere testes unitarios para este codigo:\n\n")),
                quickBtn("Documentar", () -> quickAction("Documente este codigo (comentarios/Javadoc quando util):\n\n"))
        );

        HBox util = new HBox(8, copyBtn);
        util.setAlignment(Pos.CENTER_LEFT);

        Label hint = new Label("Dica: selecione codigo no editor e use um botao rapido.");
        hint.getStyleClass().add("muted-label");
        hint.setWrapText(true);

        VBox box = new VBox(8, title, subtitle, new Separator(), chatHistory,
                new Label("Acoes rapidas (usa selecao do editor):"), quick,
                new Label("Prompt:"), promptArea, actions, util, hint);
        box.setPadding(new Insets(10));
        box.setPrefWidth(430);
        box.setMinWidth(340);
        box.getStyleClass().add("chat-panel");
        return box;
    }

    private Button quickBtn(String text, Runnable action) {
        Button b = new Button(text);
        b.getStyleClass().add("quick-button");
        b.setOnAction(e -> action.run());
        return b;
    }

    private void quickAction(String prefix) {
        String selected = getSelectedEditorText();
        if (selected == null || selected.trim().isEmpty()) {
            String path = getCurrentPath();
            promptArea.setText(prefix + (path != null ? ("[Arquivo: " + path + "]\n") : "") + "(cole ou selecione o codigo no editor)");
            promptArea.requestFocus();
            promptArea.positionCaret(promptArea.getText().length());
            return;
        }
        String path = getCurrentPath();
        String ctx = path != null ? ("Arquivo: " + path + "\n\n") : "";
        promptArea.setText(prefix + ctx + "```\n" + selected + "\n```");
        sendChat();
    }

    // --------------------- Explorer / files ---------------------

    private TreeView<String> buildExplorer() {
        TreeItem<String> rootItem = new TreeItem<String>("workspace");
        rootItem.setExpanded(true);
        TreeView<String> tree = new TreeView<String>(rootItem);
        tree.getStyleClass().add("explorer");
        tree.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2) {
                TreeItem<String> sel = tree.getSelectionModel().getSelectedItem();
                if (sel != null && sel.getParent() != null) {
                    String path = treePath(sel);
                    if (path != null && !path.isEmpty() && sel.isLeaf()) openFileInEditor(path);
                }
            }
        });
        ContextMenu menu = new ContextMenu();
        MenuItem open = new MenuItem("Abrir"); open.setOnAction(e -> { TreeItem<String> s = tree.getSelectionModel().getSelectedItem(); if (s!=null){ String p=treePath(s); if(p!=null && !p.isEmpty() && s.isLeaf()) openFileInEditor(p);} });
        MenuItem rename = new MenuItem("Renomear"); rename.setOnAction(e -> renameSelected());
        MenuItem del = new MenuItem("Mover para lixeira"); del.setOnAction(e -> deleteSelected());
        MenuItem copyPath = new MenuItem("Copiar caminho"); copyPath.setOnAction(e -> { TreeItem<String> s = tree.getSelectionModel().getSelectedItem(); if (s!=null) copyToClipboard(treePath(s)); });
        MenuItem refresh = new MenuItem("Atualizar"); refresh.setOnAction(e -> refreshWorkspace());
        menu.getItems().addAll(open, rename, del, copyPath, new SeparatorMenuItem(), refresh);
        tree.setContextMenu(menu);
        return tree;
    }

    private String treePath(TreeItem<String> item) {
        if (item == null || item.getParent() == null) return "";
        LinkedList<String> parts = new LinkedList<String>();
        TreeItem<String> cur = item;
        while (cur != null && cur.getParent() != null) { parts.addFirst(cur.getValue()); cur = cur.getParent(); }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.size(); i++) { if (i > 0) sb.append('/'); sb.append(parts.get(i)); }
        return sb.toString();
    }

    private void refreshWorkspace() {
        runAsync("Carregando workspace...", new Task<String>() {
            @Override protected String call() throws Exception { return httpGet(apiBase() + "/workspace", true); }
        }, result -> {
            List<WorkspaceItemDto> items = parseWorkspaceItems(result);
            String rootName = "workspace";
            String rootPath = getCurrentWorkspaceRootCached();
            if (rootPath != null && !rootPath.isEmpty()) {
                rootName = shortName(rootPath.replace('\\', '/'));
                if (rootName.isEmpty()) rootName = rootPath;
            }
            TreeItem<String> root = new TreeItem<String>(rootName);
            root.setExpanded(true);
            Map<String, TreeItem<String>> dirs = new HashMap<String, TreeItem<String>>();
            dirs.put("", root);
            Collections.sort(items, new Comparator<WorkspaceItemDto>() {
                @Override public int compare(WorkspaceItemDto a, WorkspaceItemDto b) {
                    if (a.type.equals(b.type)) return a.path.compareToIgnoreCase(b.path);
                    return "folder".equals(a.type) ? -1 : 1;
                }
            });
            for (WorkspaceItemDto item : items) {
                String path = item.path.replace('\\', '/');
                String[] parts = path.split("/");
                StringBuilder acc = new StringBuilder();
                TreeItem<String> parent = root;
                for (int i = 0; i < parts.length; i++) {
                    String part = parts[i]; if (part.isEmpty()) continue;
                    if (acc.length() > 0) acc.append('/'); acc.append(part);
                    String key = acc.toString();
                    boolean isLast = (i == parts.length - 1);
                    boolean isFolder = isLast ? "folder".equals(item.type) : true;
                    TreeItem<String> existing = dirs.get(key);
                    if (existing == null) {
                        TreeItem<String> node = new TreeItem<String>(part);
                        node.setExpanded(isFolder && i < 1);
                        parent.getChildren().add(node);
                        if (isFolder) dirs.put(key, node);
                        existing = node;
                    }
                    parent = existing;
                }
            }
            sortTree(root);
            explorer.setRoot(root);
            workspaceLabel.setText((rootPath != null && !rootPath.isEmpty() ? rootPath : "Workspace") + " (" + items.size() + " itens)");
            status("Workspace atualizado (" + items.size() + " itens)");
            refreshWorkspaceRootLabel();
        }, err -> log("[erro workspace] " + err.getMessage()));
    }

    private String currentWorkspaceRoot;

    private String getCurrentWorkspaceRootCached() {
        return currentWorkspaceRoot;
    }

    private void refreshWorkspaceRootLabel() {
        runAsync("Lendo pasta do workspace...", new Task<String>() {
            @Override protected String call() throws Exception { return httpGet(apiBase() + "/workspace/root", true); }
        }, result -> {
            String root = extractJsonString(result, "root");
            if (root != null && !root.isEmpty()) {
                currentWorkspaceRoot = root;
                workspaceLabel.setText(root);
                log("[workspace] " + root);
            }
        }, err -> { /* ignore */ });
    }

    private void openFolderPicker() {
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle("Selecionar pasta do projeto");
        try {
            if (currentWorkspaceRoot != null) {
                File cur = new File(currentWorkspaceRoot);
                if (cur.exists() && cur.isDirectory()) chooser.setInitialDirectory(cur);
            }
        } catch (Exception ignored) {}
        File selected = chooser.showDialog(editorTabs.getScene() != null ? editorTabs.getScene().getWindow() : null);
        if (selected == null) return;
        setWorkspaceRoot(selected.getAbsolutePath());
    }

    private void openFolderByPath() {
        TextInputDialog d = new TextInputDialog(currentWorkspaceRoot != null ? currentWorkspaceRoot : "");
        d.setTitle("Abrir pasta");
        d.setHeaderText("Informe o caminho completo da pasta do projeto");
        d.setContentText("Pasta:");
        Optional<String> r = d.showAndWait();
        if (!r.isPresent()) return;
        String path = r.get().trim();
        if (path.isEmpty()) return;
        setWorkspaceRoot(path);
    }

    private void setWorkspaceRoot(final String path) {
        runAsync("Abrindo pasta...", new Task<String>() {
            @Override protected String call() throws Exception {
                String json = "{\"path\":" + jsonQuote(path) + "}";
                return httpSend(apiBase() + "/workspace/root", "POST", json, true);
            }
        }, result -> {
            String root = extractJsonString(result, "root");
            if (root == null) root = path;
            currentWorkspaceRoot = root;
            log("[workspace] aberto: " + root);
            status("Pasta aberta: " + root);
            refreshWorkspace();
        }, err -> showError("Erro ao abrir pasta", err.getMessage()));
    }

    private void sortTree(TreeItem<String> node) {
        Collections.sort(node.getChildren(), new Comparator<TreeItem<String>>() {
            @Override public int compare(TreeItem<String> a, TreeItem<String> b) {
                boolean af = !a.isLeaf(); boolean bf = !b.isLeaf();
                if (af != bf) return af ? -1 : 1;
                return a.getValue().compareToIgnoreCase(b.getValue());
            }
        });
        for (TreeItem<String> c : node.getChildren()) sortTree(c);
    }

    private void openFileInEditor(final String path) {
        runAsync("Abrindo " + path + "...", new Task<String>() {
            @Override protected String call() throws Exception {
                return httpGet(apiBase() + "/workspace/file?path=" + urlEnc(path), true);
            }
        }, result -> {
            String content = extractJsonString(result, "content");
            if (content == null) content = "";
            openTab(path, content);
            status("Aberto: " + path);
        }, err -> log("[erro abrir] " + err.getMessage()));
    }

    private void openTab(String path, String content) {
        for (Tab tab : editorTabs.getTabs()) {
            if (path.equals(tab.getUserData())) {
                editorTabs.getSelectionModel().select(tab);
                TextArea area = findTextArea(tab);
                if (area != null) area.setText(content);
                return;
            }
        }
        TextArea area = new TextArea(content);
        area.setWrapText(false);
        area.getStyleClass().add("code-editor");
        area.caretPositionProperty().addListener((obs, o, n) -> updateCursor(area));
        area.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.S && e.isControlDown()) { saveCurrentTab(); e.consume(); }
        });

        BorderPane wrap = new BorderPane(area);
        wrap.setPadding(Insets.EMPTY);

        Tab tab = new Tab(shortName(path), wrap);
        tab.setUserData(path);
        tab.setTooltip(new Tooltip(path));
        tab.setOnCloseRequest(e -> { /* could check dirty */ });
        editorTabs.getTabs().add(tab);
        editorTabs.getSelectionModel().select(tab);
        updateCursor(area);
    }

    private TextArea findTextArea(Tab tab) {
        if (tab == null) return null;
        if (tab.getContent() instanceof TextArea) return (TextArea) tab.getContent();
        if (tab.getContent() instanceof BorderPane) {
            BorderPane bp = (BorderPane) tab.getContent();
            if (bp.getCenter() instanceof TextArea) return (TextArea) bp.getCenter();
        }
        return null;
    }

    private String shortName(String path) {
        int i = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'));
        return i >= 0 ? path.substring(i + 1) : path;
    }

    private String getCurrentPath() {
        Tab tab = editorTabs.getSelectionModel().getSelectedItem();
        if (tab != null && tab.getUserData() instanceof String) return (String) tab.getUserData();
        return null;
    }

    private String getSelectedEditorText() {
        Tab tab = editorTabs.getSelectionModel().getSelectedItem();
        TextArea area = findTextArea(tab);
        if (area == null) return null;
        String sel = area.getSelectedText();
        return (sel != null && !sel.isEmpty()) ? sel : null;
    }

    private void saveCurrentTab() {
        final String path = getCurrentPath();
        if (path == null) { showInfo("Nenhum arquivo de workspace aberto para salvar."); return; }
        final TextArea area = findTextArea(editorTabs.getSelectionModel().getSelectedItem());
        if (area == null) return;
        final String content = area.getText();
        runAsync("Salvando " + path + "...", new Task<String>() {
            @Override protected String call() throws Exception {
                String json = "{\"path\":" + jsonQuote(path) + ",\"content\":" + jsonQuote(content) + "}";
                return httpSend(apiBase() + "/workspace/file", "POST", json, true);
            }
        }, result -> { status("Salvo: " + path); log("[salvo] " + path); refreshWorkspace(); },
           err -> showError("Erro ao salvar", err.getMessage()));
    }

    private void closeCurrentTab() {
        Tab tab = editorTabs.getSelectionModel().getSelectedItem();
        if (tab != null && tab.isClosable()) editorTabs.getTabs().remove(tab);
    }

    private void createNewFile() {
        TextInputDialog d = new TextInputDialog("src/Main.java");
        d.setTitle("Novo arquivo");
        d.setHeaderText("Caminho do arquivo (relativo ao workspace)");
        d.setContentText("Path:");
        Optional<String> r = d.showAndWait();
        if (!r.isPresent()) return;
        final String path = r.get().trim().replace('\\', '/');
        if (path.isEmpty()) return;
        runAsync("Criando arquivo...", new Task<String>() {
            @Override protected String call() throws Exception {
                String json = "{\"path\":" + jsonQuote(path) + ",\"content\":" + jsonQuote("") + "}";
                return httpSend(apiBase() + "/workspace/file", "POST", json, true);
            }
        }, result -> { refreshWorkspace(); openFileInEditor(path); }, err -> showError("Erro ao criar arquivo", err.getMessage()));
    }

    private void createNewFolder() {
        TextInputDialog d = new TextInputDialog("nova-pasta");
        d.setTitle("Nova pasta");
        d.setHeaderText("A pasta sera criada com um arquivo .keep");
        d.setContentText("Pasta:");
        Optional<String> r = d.showAndWait();
        if (!r.isPresent()) return;
        final String folder = r.get().trim().replace('\\', '/');
        if (folder.isEmpty()) return;
        runAsync("Criando pasta...", new Task<String>() {
            @Override protected String call() throws Exception {
                String json = "{\"path\":" + jsonQuote(folder + "/.keep") + ",\"content\":" + jsonQuote("") + "}";
                return httpSend(apiBase() + "/workspace/file", "POST", json, true);
            }
        }, result -> refreshWorkspace(), err -> showError("Erro ao criar pasta", err.getMessage()));
    }

    private void renameSelected() {
        TreeItem<String> sel = explorer.getSelectionModel().getSelectedItem();
        if (sel == null || sel.getParent() == null) return;
        final String oldPath = treePath(sel);
        TextInputDialog d = new TextInputDialog(oldPath);
        d.setTitle("Renomear");
        d.setHeaderText("Novo caminho (relativo ao workspace)");
        d.setContentText("Novo path:");
        Optional<String> r = d.showAndWait();
        if (!r.isPresent()) return;
        final String newPath = r.get().trim().replace('\\', '/');
        if (newPath.isEmpty() || newPath.equals(oldPath)) return;
        runAsync("Renomeando...", new Task<String>() {
            @Override protected String call() throws Exception {
                String json = "{\"oldPath\":" + jsonQuote(oldPath) + ",\"newPath\":" + jsonQuote(newPath) + "}";
                return httpSend(apiBase() + "/workspace/rename", "POST", json, true);
            }
        }, result -> { refreshWorkspace(); log("[rename] " + oldPath + " -> " + newPath); }, err -> showError("Erro ao renomear", err.getMessage()));
    }

    private void deleteSelected() {
        TreeItem<String> sel = explorer.getSelectionModel().getSelectedItem();
        if (sel == null || sel.getParent() == null) return;
        final String path = treePath(sel);
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION, "Mover para lixeira?\n" + path, ButtonType.OK, ButtonType.CANCEL);
        confirm.setHeaderText("Confirmar remocao");
        Optional<ButtonType> r = confirm.showAndWait();
        if (!r.isPresent() || r.get() != ButtonType.OK) return;
        runAsync("Removendo...", new Task<String>() {
            @Override protected String call() throws Exception {
                String json = "{\"path\":" + jsonQuote(path) + "}";
                return httpSend(apiBase() + "/workspace/remove", "POST", json, true);
            }
        }, result -> { refreshWorkspace(); log("[lixeira] " + path); }, err -> showError("Erro ao remover", err.getMessage()));
    }

    // --------------------- Chat (Ollama via backend) ---------------------

    private void sendChat() {
        final String prompt = promptArea.getText().trim();
        if (prompt.isEmpty()) return;
        final String model = modelBox.getValue() != null ? modelBox.getValue().trim() : DEFAULT_MODEL;
        promptArea.clear();
        appendChat("Voce", prompt);
        Map<String, String> userMsg = new HashMap<String, String>();
        userMsg.put("role", "user");
        userMsg.put("content", prompt);
        conversation.add(userMsg);

        sendButton.setDisable(true);
        status("Consultando Ollama (" + model + ")...");
        log("[chat] enviando para modelo " + model);

        runAsync("Chat...", new Task<String>() {
            @Override protected String call() throws Exception {
                StringBuilder json = new StringBuilder();
                json.append("{");
                json.append("\"prompt\":").append(jsonQuote(prompt)).append(",");
                json.append("\"model\":").append(jsonQuote(model)).append(",");
                json.append("\"messages\":[");
                // system prompt + últimas mensagens
                json.append("{\"role\":\"system\",\"content\":").append(jsonQuote(SYSTEM_PROMPT)).append("}");
                int start = Math.max(0, conversation.size() - 20);
                for (int i = start; i < conversation.size(); i++) {
                    Map<String, String> m = conversation.get(i);
                    json.append(",{\"role\":").append(jsonQuote(m.get("role")))
                        .append(",\"content\":").append(jsonQuote(m.get("content"))).append("}");
                }
                json.append("]}");
                return httpSend(apiBase() + "/chat", "POST", json.toString(), true);
            }
        }, result -> {
            String response = extractJsonString(result, "response");
            if (response == null) response = result;
            List<String> commands = extractJsonStringArray(result, "commands");
            Map<String, String> assistantMsg = new HashMap<String, String>();
            assistantMsg.put("role", "assistant");
            assistantMsg.put("content", response);
            conversation.add(assistantMsg);
            appendChat("Assistente (Ollama)", response);
            if (!commands.isEmpty()) {
                appendChat("Comandos sugeridos", join(commands, "\n"));
                appendTerminal("[sugestoes da IA]\n" + join(commands, "\n") + "\n");
            }
            sendButton.setDisable(false);
            status("Resposta recebida");
            log("[chat] resposta recebida (" + response.length() + " chars)");
        }, err -> {
            String msg = err.getMessage();
            appendChat("Erro", "Falha ao falar com o backend/Ollama: " + msg +
                    "\n\nVerifique: Ollama rodando, backend rodando, modelo instalado e API key correta.");
            log("[erro chat] " + msg);
            sendButton.setDisable(false);
            status("Erro no chat");
        });
    }

    private void copyLastAssistantReply() {
        for (int i = conversation.size() - 1; i >= 0; i--) {
            Map<String, String> m = conversation.get(i);
            if ("assistant".equals(m.get("role"))) { copyToClipboard(m.get("content")); status("Resposta copiada"); return; }
        }
        showInfo("Nao ha resposta da IA para copiar.");
    }

    // --------------------- Terminal ---------------------

    private void runTerminalCommand() {
        final String cmd = terminalInput.getText().trim();
        if (cmd.isEmpty()) return;
        terminalInput.clear();
        appendTerminal("> " + cmd + "\n");
        runAsync("Executando...", new Task<String>() {
            @Override protected String call() throws Exception {
                String json = "{\"command\":" + jsonQuote(cmd) + "}";
                return httpSend(apiBase() + "/exec", "POST", json, true);
            }
        }, result -> {
            String output = extractJsonString(result, "output");
            String exit = extractJsonRaw(result, "exitCode");
            if (output == null || output.isEmpty()) output = "(sem saida)";
            appendTerminal(output + "\n");
            appendTerminal("[exit " + (exit == null ? "?" : exit) + "]\n");
        }, err -> appendTerminal("[erro exec] " + err.getMessage() + "\n"));
    }

    // --------------------- Status/connection ---------------------

    private void checkStatus() {
        runAsync("Testando conexao...", new Task<String>() {
            @Override protected String call() throws Exception { return httpGet(apiBase() + "/chat/status", false); }
        }, result -> {
            String available = extractJsonString(result, "available");
            String msg = extractJsonString(result, "message");
            boolean ok = "true".equalsIgnoreCase(available) || (msg != null && msg.toLowerCase().contains("running"));
            ollamaLabel.setText(ok ? "Ollama: conectado" : "Ollama: indisponivel");
            ollamaLabel.setStyle("-fx-text-fill: " + (ok ? "#89d185;" : "#f48771;"));
            log("[status] " + (msg != null ? msg : result));
            status(ok ? "Backend/Ollama conectados" : "Backend ok, Ollama indisponivel");
        }, err -> {
            ollamaLabel.setText("Backend/Ollama: erro");
            ollamaLabel.setStyle("-fx-text-fill: #f48771;");
            log("[erro status] " + err.getMessage());
            status("Erro de conexao");
        });
    }

    private void refreshModels() {
        runAsync("Buscando modelos...", new Task<String>() {
            @Override protected String call() throws Exception { return httpGet(apiBase() + "/chat/models", false); }
        }, result -> {
            List<String> models = extractJsonStringArray(result, "models");
            String current = modelBox.getValue();
            if (!models.isEmpty()) {
                modelBox.getItems().setAll(models);
                if (current != null && models.contains(current)) modelBox.setValue(current);
                else modelBox.setValue(models.get(0));
                log("[modelos] " + models);
            } else {
                log("[modelos] nenhum modelo retornado (Ollama pode estar off).");
            }
        }, err -> log("[erro modelos] " + err.getMessage()));
    }

    // --------------------- HTTP helpers (Java 8) ---------------------

    private String apiBase() { String base = apiBaseField.getText().trim(); while (base.endsWith("/")) base = base.substring(0, base.length() - 1); return base; }
    private String apiKey() { return apiKeyField.getText() == null ? "" : apiKeyField.getText().trim(); }

    private String httpGet(String urlStr, boolean auth) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(8000);
        conn.setReadTimeout(30000);
        if (auth) conn.setRequestProperty("X-API-KEY", apiKey());
        return readResponse(conn);
    }

    private String httpSend(String urlStr, String method, String jsonBody, boolean auth) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setRequestMethod(method);
        conn.setConnectTimeout(8000);
        conn.setReadTimeout(120000);
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
        if (auth) conn.setRequestProperty("X-API-KEY", apiKey());
        byte[] bytes = jsonBody.getBytes(StandardCharsets.UTF_8);
        OutputStream os = conn.getOutputStream();
        try { os.write(bytes); } finally { os.close(); }
        return readResponse(conn);
    }

    private String readResponse(HttpURLConnection conn) throws Exception {
        int code = conn.getResponseCode();
        InputStream is = null;
        try {
            is = (code >= 200 && code < 300) ? conn.getInputStream() : conn.getErrorStream();
            if (is == null) {
                if (code >= 200 && code < 300) return "";
                throw new IOException("HTTP " + code);
            }
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            byte[] buf = new byte[4096]; int n;
            while ((n = is.read(buf)) != -1) baos.write(buf, 0, n);
            String body = new String(baos.toByteArray(), StandardCharsets.UTF_8);
            if (code < 200 || code >= 300) {
                String msg = extractJsonString(body, "message");
                if (msg == null) msg = extractJsonString(body, "error");
                throw new IOException("HTTP " + code + (msg != null ? ": " + msg : (body.isEmpty() ? "" : ": " + trimForError(body))));
            }
            return body;
        } finally {
            if (is != null) try { is.close(); } catch (IOException ignored) {}
            conn.disconnect();
        }
    }

    private String trimForError(String s) { String t = s.replaceAll("\\s+", " ").trim(); return t.length() > 300 ? t.substring(0, 300) + "..." : t; }

    // --------------------- JSON helpers ---------------------

    private static String jsonQuote(String s) {
        if (s == null) return "null";
        StringBuilder sb = new StringBuilder("\"");
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                case '\b': sb.append("\\b"); break;
                case '\f': sb.append("\\f"); break;
                default:
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
            }
        }
        sb.append('"');
        return sb.toString();
    }

    private static String extractJsonString(String json, String key) {
        if (json == null) return null;
        String pattern = "\"" + Pattern.quote(key) + "\"\\s*:\\s*\"";
        Matcher m = Pattern.compile(pattern).matcher(json);
        if (!m.find()) return null;
        int start = m.end();
        StringBuilder out = new StringBuilder();
        boolean esc = false;
        for (int i = start; i < json.length(); i++) {
            char c = json.charAt(i);
            if (esc) {
                switch (c) {
                    case 'n': out.append('\n'); break;
                    case 'r': out.append('\r'); break;
                    case 't': out.append('\t'); break;
                    case '"': out.append('"'); break;
                    case '\\': out.append('\\'); break;
                    case '/': out.append('/'); break;
                    case 'b': out.append('\b'); break;
                    case 'f': out.append('\f'); break;
                    case 'u':
                        if (i + 4 < json.length()) {
                            String hex = json.substring(i + 1, i + 5);
                            try { out.append((char) Integer.parseInt(hex, 16)); } catch (Exception ignored) { out.append("\\u").append(hex); }
                            i += 4;
                        }
                        break;
                    default: out.append(c);
                }
                esc = false;
            } else if (c == '\\') { esc = true; }
            else if (c == '"') { return out.toString(); }
            else { out.append(c); }
        }
        return null;
    }

    private static String extractJsonRaw(String json, String key) {
        if (json == null) return null;
        Pattern p = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*(-?\\d+|true|false|null)");
        Matcher m = p.matcher(json);
        if (m.find()) return m.group(1);
        return null;
    }

    private static List<String> extractJsonStringArray(String json, String key) {
        List<String> result = new ArrayList<String>();
        if (json == null) return result;
        Pattern p = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*\\[(.*?)\\]", Pattern.DOTALL);
        Matcher m = p.matcher(json);
        if (!m.find()) return result;
        String inner = m.group(1);
        Pattern s = Pattern.compile("\"((?:\\\\.|[^\"\\\\])*)\"");
        Matcher sm = s.matcher(inner);
        while (sm.find()) result.add(unescapeJsonString(sm.group(1)));
        return result;
    }

    private static String unescapeJsonString(String s) {
        StringBuilder out = new StringBuilder();
        boolean esc = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (esc) {
                switch (c) {
                    case 'n': out.append('\n'); break;
                    case 'r': out.append('\r'); break;
                    case 't': out.append('\t'); break;
                    case '"': out.append('"'); break;
                    case '\\': out.append('\\'); break;
                    case '/': out.append('/'); break;
                    case 'b': out.append('\b'); break;
                    case 'f': out.append('\f'); break;
                    case 'u':
                        if (i + 4 < s.length()) {
                            String hex = s.substring(i + 1, i + 5);
                            try { out.append((char) Integer.parseInt(hex, 16)); } catch (Exception ignored) { out.append("\\u").append(hex); }
                            i += 4;
                        }
                        break;
                    default: out.append(c);
                }
                esc = false;
            } else if (c == '\\') { esc = true; } else { out.append(c); }
        }
        return out.toString();
    }

    private static class WorkspaceItemDto { String path; String type; WorkspaceItemDto(String path, String type) { this.path = path; this.type = type; } }
    private static List<WorkspaceItemDto> parseWorkspaceItems(String json) {
        List<WorkspaceItemDto> items = new ArrayList<WorkspaceItemDto>();
        if (json == null) return items;
        Pattern obj = Pattern.compile("\\{(.*?)\\}", Pattern.DOTALL);
        Matcher m = obj.matcher(json);
        while (m.find()) {
            String o = m.group(1);
            String path = extractJsonString("{" + o + "}", "path");
            String type = extractJsonString("{" + o + "}", "type");
            if (path != null && type != null) items.add(new WorkspaceItemDto(path, type));
        }
        return items;
    }

    private static String urlEnc(String s) throws Exception { return URLEncoder.encode(s, "UTF-8"); }
    private static String join(List<String> items, String sep) { StringBuilder sb = new StringBuilder(); for (int i = 0; i < items.size(); i++) { if (i > 0) sb.append(sep); sb.append(items.get(i)); } return sb.toString(); }

    // --------------------- UI helpers ---------------------

    private interface UiSuccess { void ok(String result); }
    private interface UiError { void err(Exception e); }

    private void runAsync(String statusMsg, final Task<String> task, final UiSuccess onOk, final UiError onErr) {
        status(statusMsg);
        task.setOnSucceeded(e -> onOk.ok(task.getValue()));
        task.setOnFailed(e -> { Throwable ex = task.getException(); Exception err = (ex instanceof Exception) ? (Exception) ex : new Exception(String.valueOf(ex)); onErr.err(err); });
        Thread t = new Thread(task, "ide-llm-task");
        t.setDaemon(true);
        t.start();
    }

    private void appendChat(String who, String text) { chatHistory.appendText("[" + who + "]\n" + text + "\n\n"); }
    private void appendTerminal(String text) { terminalArea.appendText(text); }
    private void log(String msg) { if (outputArea != null) outputArea.appendText(msg + "\n"); }
    private void status(String msg) { statusLabel.setText(msg); }

    private void updateCursor(TextArea area) {
        if (area == null) { cursorLabel.setText(""); return; }
        int caret = area.getCaretPosition();
        String text = area.getText(0, caret);
        int line = 1; int col = 1;
        for (int i = 0; i < text.length(); i++) { if (text.charAt(i) == '\n') { line++; col = 1; } else { col++; } }
        cursorLabel.setText("Ln " + line + ", Col " + col);
    }

    private void installShortcuts(Scene scene) {
        scene.getAccelerators().put(new KeyCodeCombination(KeyCode.S, KeyCombination.CONTROL_DOWN), this::saveCurrentTab);
        scene.getAccelerators().put(new KeyCodeCombination(KeyCode.N, KeyCombination.CONTROL_DOWN), this::createNewFile);
        scene.getAccelerators().put(new KeyCodeCombination(KeyCode.W, KeyCombination.CONTROL_DOWN), this::closeCurrentTab);
    }

    private void copyToClipboard(String text) {
        ClipboardContent c = new ClipboardContent(); c.putString(text == null ? "" : text); Clipboard.getSystemClipboard().setContent(c);
    }
    private void copyCurrentPath() { String p = getCurrentPath(); if (p != null) { copyToClipboard(p); status("Caminho copiado: " + p); } }

    private void showError(String title, String msg) {
        Alert a = new Alert(Alert.AlertType.ERROR, msg, ButtonType.OK); a.setHeaderText(title); a.showAndWait(); log("[erro] " + title + ": " + msg);
    }
    private void showInfo(String msg) { Alert a = new Alert(Alert.AlertType.INFORMATION, msg, ButtonType.OK); a.setHeaderText(null); a.showAndWait(); }

    private HBox buildStatusBar() {
        statusLabel = new Label("Pronto");
        cursorLabel = new Label("Ln 1, Col 1");
        Label right = new Label("Ollama via backend local");
        right.getStyleClass().add("muted-label");
        Region sp1 = new Region(); HBox.setHgrow(sp1, Priority.ALWAYS);
        Region sp2 = new Region(); HBox.setHgrow(sp2, Priority.ALWAYS);
        HBox bar = new HBox(12, statusLabel, sp1, cursorLabel, sp2, right);
        bar.setPadding(new Insets(4, 10, 4, 10));
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.getStyleClass().add("status-bar");
        return bar;
    }

    public static void main(String[] args) { launch(args); }
}
