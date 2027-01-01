package com.aarudh.export_management.windows.ui;

import com.aarudh.export_management.dto.Access.*;
import com.aarudh.export_management.windows.client.SessionClient;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.io.IOException;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;

import static com.aarudh.export_management.windows.ui.WorkflowForms.*;

final class AccessManagement {
    private final SessionClient api = SessionClient.current();
    private final Stage window = new Stage();
    private final ListView<Account> users = new ListView<>();
    private final ListView<Role> roles = new ListView<>();
    private final Label status = new Label();

    void show(Window owner) {
        window.initOwner(owner);
        window.initModality(Modality.WINDOW_MODAL);
        window.setTitle("Aarudh Exports - Users & roles");
        render(users, user -> user.username() + (user.enabled() ? "" : " (disabled)") + "   |   "
                + String.join(", ", new TreeSet<>(user.roles())));
        render(roles, role -> role.name() + (role.builtIn() ? " (built-in)" : "") + "   |   "
                + (role.permissions().isEmpty() ? "Standard PO access only" : String.join(", ",
                role.permissions().stream().sorted().map(WorkflowForms::label).toList())));

        var addUser = new Button("New user");
        var editUser = new Button("Edit user");
        var addRole = new Button("New role");
        var editRole = new Button("Edit role");
        addUser.setOnAction(e -> account(null));
        editUser.setOnAction(e -> account(users.getSelectionModel().getSelectedItem()));
        addRole.setOnAction(e -> role(null));
        editRole.setOnAction(e -> role(roles.getSelectionModel().getSelectedItem()));
        editUser.setDisable(true);
        editRole.setDisable(true);
        users.getSelectionModel().selectedItemProperty().addListener((p, old, user) ->
                editUser.setDisable(user == null || user.username().equals(api.username())));
        roles.getSelectionModel().selectedItemProperty().addListener((p, old, role) ->
                editRole.setDisable(role == null || role.builtIn()));
        var tabs = new TabPane(
                new Tab("Users", panel("Users receive all permissions from their selected roles. You cannot edit your own account.",
                        users, addUser, editUser)),
                new Tab("Roles", panel("Only ADMIN can manage users and configure workflows. Built-in roles cannot be edited.",
                        roles, addRole, editRole)));
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        var refresh = new Button("Refresh");
        refresh.setOnAction(e -> reload());
        var close = new Button("Close");
        close.setOnAction(e -> window.close());
        var root = new VBox(12, tabs, new HBox(12, refresh, close), status);
        root.setPadding(new Insets(16));
        VBox.setVgrow(tabs, Priority.ALWAYS);
        status.setWrapText(true);
        window.setScene(new Scene(root, 780, 480));
        if (reload()) window.showAndWait();
        else if (SessionClient.signedIn()) new Alert(Alert.AlertType.ERROR, status.getText()).showAndWait();
    }

    private static VBox panel(String help, ListView<?> list, Button add, Button edit) {
        var hint = new Label(help);
        hint.setWrapText(true);
        var pane = new VBox(12, hint, list, new HBox(12, add, edit));
        pane.setPadding(new Insets(12));
        VBox.setVgrow(list, Priority.ALWAYS);
        return pane;
    }

    private static <T> void render(ListView<T> list, Function<T, String> display) {
        list.setCellFactory(view -> new ListCell<>() {
            @Override protected void updateItem(T item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : display.apply(item));
            }
        });
    }

    private boolean reload() {
        try {
            var directory = api.directory();
            users.getItems().setAll(directory.users());
            roles.getItems().setAll(directory.roles());
            status.setText("");
            return true;
        } catch (IOException ex) {
            status.setText("Cannot refresh users and roles: " + ex.getMessage());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            status.setText("Refresh interrupted.");
        }
        return false;
    }

    private void account(Account old) {
        var grid = form();
        var username = text(grid, "Username", old == null ? "" : old.username());
        username.setEditable(old == null);
        var enabled = check(grid, "Enabled", old == null || old.enabled());
        var password = row(grid, old == null ? "Password" : "Reset password", new PasswordField());
        if (old != null) password.setPromptText("Leave blank to keep current password");
        var confirm = row(grid, "Confirm password", new PasswordField());
        row(grid, "", new Label("At least 12 characters, up to 72 UTF-8 bytes."));
        var choices = new VBox(8);
        var boxes = new LinkedHashMap<String, CheckBox>();
        for (Role role : roles.getItems()) {
            var box = new CheckBox(role.name());
            box.setSelected(old == null ? role.name().equals("STAFF") : old.roles().contains(role.name()));
            boxes.put(role.name(), box);
            choices.getChildren().add(box);
        }
        var scroll = row(grid, "Roles", new ScrollPane(choices));
        scroll.setPrefViewportHeight(145);
        scroll.setPadding(new Insets(8));
        editor(old == null ? "New user" : "Edit user", grid, () -> {
            if (!password.getText().equals(confirm.getText())) throw new IOException("Passwords do not match.");
            Set<String> selected = new TreeSet<>();
            boxes.forEach((name, box) -> { if (box.isSelected()) selected.add(name); });
            api.saveUser(new SaveAccount(username.getText(), selected, enabled.isSelected(),
                    password.getText().isEmpty() ? null : password.getText(), old == null ? null : old.version()));
        });
        password.clear();
        confirm.clear();
    }

    private void role(Role old) {
        var grid = form();
        var name = text(grid, "Role name", old == null ? "" : old.name());
        name.setEditable(old == null);
        var create = check(grid, "Create customer", old != null && old.permissions().contains(Permission.CREATE_CUSTOMER));
        var edit = check(grid, "Edit customer", old != null && old.permissions().contains(Permission.EDIT_CUSTOMER));
        editor(old == null ? "New role" : "Edit role", grid, () -> {
            var permissions = EnumSet.noneOf(Permission.class);
            if (create.isSelected()) permissions.add(Permission.CREATE_CUSTOMER);
            if (edit.isSelected()) permissions.add(Permission.EDIT_CUSTOMER);
            api.saveRole(new SaveRole(name.getText(), permissions, old == null ? null : old.version()));
        });
    }

    @FunctionalInterface
    private interface Save {
        void run() throws IOException, InterruptedException;
    }

    private void editor(String title, GridPane grid, Save save) {
        var dialog = new Dialog<ButtonType>();
        dialog.initOwner(window);
        dialog.setTitle(title);
        var message = new Label();
        message.setWrapText(true);
        message.setStyle("-fx-text-fill: #b91c1c;");
        var pane = dialog.getDialogPane();
        pane.setContent(new VBox(8, grid, message));
        pane.setPrefWidth(560);
        var saveButton = new ButtonType("Save", ButtonBar.ButtonData.OK_DONE);
        pane.getButtonTypes().addAll(saveButton, ButtonType.CANCEL);
        pane.lookupButton(saveButton).addEventFilter(ActionEvent.ACTION, event -> {
            try {
                save.run();
            } catch (IOException ex) {
                event.consume();
                message.setText(ex.getMessage());
            } catch (InterruptedException ex) {
                event.consume();
                Thread.currentThread().interrupt();
                message.setText("Save interrupted. Refresh before retrying.");
            }
        });
        if (dialog.showAndWait().orElse(ButtonType.CANCEL) == saveButton && reload()) {
            status.setText("Saved. Users whose access changed must sign in again.");
        }
    }
}
