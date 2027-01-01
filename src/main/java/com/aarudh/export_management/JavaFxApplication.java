package com.aarudh.export_management;

import com.aarudh.export_management.windows.client.SessionClient;
import com.aarudh.export_management.windows.ui.MorningReminder;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.io.IOException;
import java.util.List;

public class JavaFxApplication extends Application {

    @Override
    public void start(Stage stage) {
        showLogin(stage, "");
        stage.show();
    }

    private void showLogin(Stage stage, String message) {
        MorningReminder.stop();
        for (Window window : List.copyOf(Window.getWindows())) {
            if (window != stage) window.hide();
        }
        var title = new Label("AARUDH EXPORTS");
        title.setStyle("-fx-font-size: 23px; -fx-font-weight: bold; -fx-text-fill: #183752;");
        var username = new TextField();
        username.setPromptText("Username");
        var password = new PasswordField();
        password.setPromptText("Password");
        var error = new Label(message);
        error.setWrapText(true);
        error.setStyle("-fx-text-fill: #b91c1c;");
        var submit = new Button("Sign in");
        submit.setDefaultButton(true);
        submit.setMaxWidth(Double.MAX_VALUE);
        submit.setStyle("-fx-background-color: #155e75; -fx-text-fill: white; -fx-padding: 10;");
        var form = new VBox(12, title, new Label("Production management"), new Label("Username"),
                username, new Label("Password"), password, submit, error);
        form.setPadding(new Insets(36));
        form.setAlignment(Pos.CENTER_LEFT);
        form.setMaxWidth(430);
        var root = new VBox(form);
        root.setAlignment(Pos.CENTER);
        stage.setTitle("Aarudh Exports - Sign in");
        stage.setScene(new Scene(root, 460, 430));
        submit.setOnAction(event -> {
            String name = username.getText();
            String secret = password.getText();
            if (name.isBlank() || secret.isEmpty()) {
                error.setText("Enter your username and password.");
                return;
            }
            form.setDisable(true);
            password.clear();
            error.setText("");
            submit.setText("Signing in...");
            var login = new Task<Void>() {
                @Override
                protected Void call() throws Exception {
                    SessionClient.login(name, secret, reason -> Platform.runLater(() -> showLogin(stage, reason)));
                    return null;
                }
            };
            login.setOnFailed(e -> {
                form.setDisable(false);
                submit.setText("Sign in");
                var cause = login.getException();
                error.setText(cause instanceof IOException && cause.getMessage() != null
                        ? cause.getMessage() : "Sign-in failed. Check the API connection.");
                password.requestFocus();
            });
            login.setOnSucceeded(e -> {
                try {
                    var loader = new FXMLLoader(getClass().getResource("/com/aarudh/export_management/po/po-tracking.fxml"));
                    Scene tracking = new Scene(loader.load());
                    if (!SessionClient.signedIn()) return;
                    stage.setScene(tracking);
                    stage.setTitle("Aarudh Export - PO Tracking");
                    stage.sizeToScene();
                    stage.centerOnScreen();
                    MorningReminder.start();
                } catch (IOException | RuntimeException ex) {
                    new Alert(Alert.AlertType.ERROR, "Cannot load PO tracking: " + ex.getMessage()).showAndWait();
                    Platform.exit();
                }
            });
            Thread.startVirtualThread(login);
        });
        stage.sizeToScene();
        stage.centerOnScreen();
        username.requestFocus();
    }

    @Override
    public void stop() throws Exception {
        MorningReminder.stop();
        if (SessionClient.signedIn()) SessionClient.current().logout();
    }

    public static void main(String[] args) {
        launch(args);
    }
}