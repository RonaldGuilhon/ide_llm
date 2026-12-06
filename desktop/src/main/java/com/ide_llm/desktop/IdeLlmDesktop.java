package com.ide_llm.desktop;

import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;

public class IdeLlmDesktop extends Application {

    private static final String API_BASE = "http://localhost:8080/api";

    @Override
    public void start(Stage primaryStage) {
        primaryStage.setTitle("ide_llm - Local IDE + AI");
        primaryStage.setMinWidth(1200);
        primaryStage.setMinHeight(800);

        BorderPane root = new BorderPane();

        // Top bar
        ToolBar topBar = new ToolBar();
        topBar.getItems().addAll(
            new Label("ide_llm"),
            new Separator(),
            new Button("Connector ao Backend")
        );
        root.setTop(topBar);

        // Left: Explorer
        TreeView<String> explorer = new TreeView<>();
        explorer.setRoot(new TreeItem<>("Workspace"));
        root.setLeft(explorer);

        // Center: Editor
        TabPane tabPane = new TabPane();
        root.setCenter(tabPane);

        // Right: Chat
        VBox chatPanel = new VBox();
        chatPanel.getChildren().addAll(
            new Label("AI Chat"),
            new TextArea(),
            new TextField(),
            new Button("Send")
        );
        root.setRight(chatPanel);

        // Bottom: Terminal
        TextArea terminal = new TextArea();
        terminal.setPromptText("Terminal... (digite comandos)");
        root.setBottom(terminal);

        Scene scene = new Scene(root);
        scene.getStylesheets().add(getClass().getResource("/style.css").toExternalForm());
        primaryStage.setScene(scene);
        primaryStage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}