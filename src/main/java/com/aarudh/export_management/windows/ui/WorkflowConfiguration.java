package com.aarudh.export_management.windows.ui;

import com.aarudh.export_management.dto.Workflow.*;
import com.aarudh.export_management.model.enums.OrderType;
import com.aarudh.export_management.windows.client.PurchaseOrderApiClient;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.StringConverter;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import static com.aarudh.export_management.windows.ui.WorkflowForms.*;

final class WorkflowConfiguration {
    private final PurchaseOrderApiClient api = new PurchaseOrderApiClient();
    private final Stage window = new Stage();
    private final TabPane tabs = new TabPane();
    private final ComboBox<OrderType> type = new ComboBox<>();
    private final ComboBox<String> template = new ComboBox<>();
    private final Label version = new Label();
    private final List<Step> steps = new ArrayList<>();
    private final List<Rule> rules = new ArrayList<>();
    private final List<String> departments = new ArrayList<>();
    private List<Config> configs;
    private Supplier<Notifications> notifications;
    private Config current;

    void show(Window owner) {
        try {
            configs = api.configurations();
            departments.clear();
            departments.addAll(api.workflowDepartments());
        } catch (Exception ex) {
            error(ex.getMessage());
            return;
        }
        window.initOwner(owner);
        window.initModality(Modality.WINDOW_MODAL);
        window.setTitle("Aarudh Exports - Workflow configuration");
        type.getItems().setAll(OrderType.values());
        type.setValue(OrderType.DOMESTIC);
        template.setPrefWidth(220);
        var load = new Button("Load saved template");
        var copy = new Button("Copy current draft...");
        var manageDepartments = new Button("Manage departments...");
        var save = new Button("Save revision...");
        var preview = new Button("Preview sample deadlines...");
        var cancel = new Button("Cancel");
        type.setOnAction(event -> listTemplates());
        load.setOnAction(event -> {
            if (confirm("Replace the current draft with the selected configuration?")) load(selected());
        });
        copy.setOnAction(event -> copy());
        manageDepartments.setOnAction(event -> manageDepartments());
        save.setOnAction(event -> save());
        preview.setOnAction(event -> preview());
        cancel.setOnAction(event -> window.close());
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        var intro = new Label("Load opens the saved revision for editing. Copy makes a separate draft from the current edits. "
                + "Changes take effect only after saving a revision.");
        intro.setWrapText(true);
        var root = new VBox(14, new HBox(10, type, template, load, copy, manageDepartments), intro, version, tabs,
                new HBox(12, preview, cancel, save));
        root.setPadding(new Insets(18));
        VBox.setVgrow(tabs, javafx.scene.layout.Priority.ALWAYS);
        listTemplates();
        load(selected());
        window.setScene(new Scene(root, 940, 690));
        window.showAndWait();
    }

    private void listTemplates() {
        template.getItems().setAll(configs.stream().filter(c -> c.type() == type.getValue()).map(Config::name).toList());
        template.setValue("Standard");
    }

    private Config selected() {
        return configs.stream().filter(c -> c.type() == type.getValue() && c.name().equals(template.getValue()))
                .findFirst().orElseThrow();
    }

    private void load(Config config) {
        current = config;
        version.setText("Editing: " + config.type() + " / " + config.name() + "   |   revision " + config.revision()
                + "   |   edits are unsaved until you save a revision");
        steps.clear();
        rules.clear();
        steps.addAll(config.steps());
        rules.addAll(config.rules());
        var grid = form();
        notifications = notifications(grid, config.notifications());
        tabs.getTabs().setAll(new Tab("Processes"), new Tab("Documents"), new Tab("Deadline triggers"),
                new Tab("Time to submit"), new Tab("Alerts"), new Tab("Notifications", new ScrollPane(grid)));
        refresh();
    }

    private void manageDepartments() {
        var list = new ListView<String>();
        list.getItems().setAll(departments);
        list.setPrefHeight(230);
        list.setPlaceholder(new Label("No departments configured."));
        var add = new Button("Add...");
        var remove = new Button("Remove selected");
        remove.disableProperty().bind(list.getSelectionModel().selectedItemProperty().isNull());
        add.setOnAction(event -> {
            var input = new TextInputDialog();
            input.initOwner(window);
            input.setTitle("Add department");
            input.setHeaderText("Add a shared department");
            input.setContentText("Department name:");
            input.showAndWait().map(String::strip).filter(name -> !name.isEmpty()).ifPresent(name -> {
                if (list.getItems().stream().anyMatch(existing -> existing.equalsIgnoreCase(name))) {
                    error("That department is already in the list.");
                } else {
                    list.getItems().add(name);
                    list.getItems().sort(String.CASE_INSENSITIVE_ORDER);
                }
            });
        });
        remove.setOnAction(event -> list.getItems().remove(list.getSelectionModel().getSelectedItem()));

        var dialog = new Dialog<ButtonType>();
        dialog.initOwner(window);
        dialog.setTitle("Manage departments");
        var help = new Label("This shared list is used for process owners, document owners and approving departments. "
                + "Removing a name does not rewrite existing saved workflows.");
        help.setWrapText(true);
        dialog.getDialogPane().setContent(new VBox(10, help, list, new HBox(10, add, remove)));
        dialog.getDialogPane().setPrefWidth(470);
        var save = new ButtonType("Save departments", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(save, ButtonType.CANCEL);
        dialog.getDialogPane().lookupButton(save).addEventFilter(javafx.event.ActionEvent.ACTION, event -> {
            try {
                var saved = api.saveWorkflowDepartments(List.copyOf(list.getItems()));
                departments.clear();
                departments.addAll(saved);
            } catch (Exception ex) {
                event.consume();
                error(ex.getMessage());
            }
        });
        dialog.showAndWait();
    }

    private void refresh() {
        for (int i = 0; i < 5; i++) {
            int page = i;
            var list = new ListView<String>();
            if (page == 0) {
                for (Step step : steps) list.getItems().add(step.name() + "  |  " + step.department()
                        + "  |  " + step.expectedHours() + "h  |  depends on " + step.dependencies()
                        + (step.active() ? "" : "  [inactive]"));
            } else {
                for (Rule r : rules) list.getItems().add(summary(page, r));
            }
            var add = new Button(page == 0 ? "+ Process" : "+ Document rule");
            var change = new Button("Edit selected");
            var remove = new Button("Remove");
            var up = new Button("Move up");
            var down = new Button("Move down");
            var index = list.getSelectionModel().selectedIndexProperty();
            change.disableProperty().bind(index.lessThan(0));
            remove.disableProperty().bind(index.lessThan(0));
            up.disableProperty().bind(index.lessThan(1));
            down.disableProperty().bind(index.lessThan(0).or(index.greaterThanOrEqualTo(list.getItems().size() - 1)));
            add.setOnAction(e -> modify(page, -1));
            change.setOnAction(e -> modify(page, index.get()));
            list.setOnMouseClicked(e -> { if (e.getClickCount() == 2 && index.get() >= 0) modify(page, index.get()); });
            remove.setOnAction(e -> {
                if (confirm("Remove this item from the draft? Built-in document types must be retained.")) {
                    if (page == 0) steps.remove(index.get()); else rules.remove(index.get());
                    refresh();
                }
            });
            up.setOnAction(e -> { Collections.swap(steps, index.get(), index.get() - 1); refresh(); });
            down.setOnAction(e -> { Collections.swap(steps, index.get(), index.get() + 1); refresh(); });
            var buttons = new HBox(10, add, change, remove);
            if (page == 0) buttons.getChildren().addAll(up, down);
            var box = new VBox(12, list, buttons);
            VBox.setVgrow(list, javafx.scene.layout.Priority.ALWAYS);
            box.setPadding(new Insets(12));
            tabs.getTabs().get(i).setContent(box);
        }
    }

    private String summary(int page, Rule r) {
        var d = r.deadline();
        var e = r.escalation();
        String source = rules.stream().filter(other -> other.key().equals(d.source())).map(Rule::name)
                .findFirst().orElse(d.source());
        return r.name() + "  |  " + switch (page) {
            case 1 -> (r.required() ? "Required" : "Optional") + "  |  " + r.formats() + "  |  " + r.department()
                    + (r.approval() ? "  |  Approval: " + r.approver() : "");
            case 2 -> label(d.trigger()) + " " + source + (r.blocksClosure() ? "  |  Blocks closure" : "")
                    + (r.blocksProcess().isBlank() ? "" : "  |  Blocks " + r.blocksProcess());
            case 3 -> (d.offset() == null ? "No timer" : d.offset() + " " + label(d.unit())
                    + (d.trigger() == Trigger.DELIVERY_DATE ? " before " : " after ") + label(d.trigger()) + " " + source)
                    + (d.safetyDays() == null ? "" : "  |  Safety: delivery - " + d.safetyDays() + " days");
            default -> e.priority() + "  |  Yellow: " + e.yellowMinutes() + " min  |  Red: " + e.redMinutes()
                    + " min  |  " + e.recipient();
        };
    }

    private void modify(int page, int index) {
        if (page == 0) {
            Step old = index < 0 ? new Step("", "", "", null, List.of(), false, 0, false, false, true) : steps.get(index);
            process(window, old, steps, departments).ifPresent(value -> {
                if (index < 0) steps.add(value); else steps.set(index, value);
                refresh();
            });
        } else {
            Rule old = index < 0 ? new Rule(UUID.randomUUID().toString(), "", "", "", true, false,
                    Set.of(Format.PDF), "", false, new Deadline(Trigger.PO_CREATED, "", null, Unit.HOURS,
                    LocalTime.of(17, 0), null), new Escalation(Importance.MEDIUM, 1440, 0, "", null, true, true))
                    : rules.get(index);
            document(window, old, steps, rules, page - 1, departments).ifPresent(value -> {
                if (index < 0) rules.add(value); else rules.set(index, value);
                refresh();
            });
        }
    }

    private Config draft() {
        return new Config(current.type(), current.name(), current.revision(), List.copyOf(steps),
                List.copyOf(rules), notifications.get());
    }

    private void copy() {
        var dialog = new TextInputDialog();
        dialog.initOwner(window);
        dialog.setHeaderText("New template name for " + current.type());
        dialog.showAndWait().map(String::strip).ifPresent(name -> {
            if (name.isEmpty() || configs.stream().anyMatch(c -> c.type() == current.type() && c.name().equalsIgnoreCase(name))) {
                error("Enter a unique name.");
                return;
            }
            try {
                load(new Config(current.type(), name, 0, List.copyOf(steps), List.copyOf(rules), notifications.get()));
            } catch (IllegalArgumentException | java.time.DateTimeException ex) {
                error(ex.getMessage());
            }
        });
    }

    private void preview() {
        var grid = form();
        var help = new Label("Preview calculates document due dates using a sample PO's creation and delivery dates. "
                + "Delivery is only used by delivery-based deadlines or the optional delivery safety deadline.");
        help.setWrapText(true);
        row(grid, "", help);
        var created = text(grid, "Sample PO created at (factory time)", LocalDateTime.now().withSecond(0).withNano(0));
        var delivery = row(grid, "Sample PO delivery date", new DatePicker(LocalDate.now().plusDays(30)));
        var request = edit(window, "Preview sample document deadlines", grid,
                () -> new Preview(draft(), LocalDateTime.parse(created.getText()), delivery.getValue()));
        if (request.isEmpty()) return;
        try {
            new WorkflowChecklist().show(window, null, "Sample PO at creation", api.preview(request.get()));
        } catch (Exception ex) {
            error(ex.getMessage());
        }
    }

    private void save() {
        try {
            Config config = draft();
            var grid = form();
            var scope = choice(grid, "Apply this revision to", List.of(Scope.values()), Scope.NEW_ONLY);
            scope.setConverter(new StringConverter<>() {
                @Override public String toString(Scope value) {
                    if (value == null) return "";
                    return switch (value) {
                        case NEW_ONLY -> "New POs only (recommended)";
                        case SELECTED -> "Selected active POs";
                        case ALL_ACTIVE -> "All active POs of this type";
                    };
                }
                @Override public Scope fromString(String value) {
                    return Arrays.stream(Scope.values()).filter(item -> toString(item).equals(value)).findFirst().orElse(null);
                }
            });
            var active = api.activeWorkflowOrders(config.type());
            ListView<ActiveOrder> list = row(grid, "Choose active POs", new ListView<>());
            list.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
            list.setPrefHeight(170);
            list.setPlaceholder(new Label("No active " + config.type() + " POs were found."));
            list.setCellFactory(view -> new ListCell<>() {
                @Override protected void updateItem(ActiveOrder item, boolean empty) {
                    super.updateItem(item, empty);
                    setText(empty || item == null ? null : item.poNumber() + "  |  Current template: " + item.template());
                }
            });
            list.getItems().setAll(active);
            list.disableProperty().bind(scope.valueProperty().isNotEqualTo(Scope.SELECTED));
            row(grid, "", new Label(active.size() + " active " + config.type()
                    + " PO(s) found. The list is selectable only when you choose Selected active POs."));
            var request = edit(window, "Save revision - " + config.type(), grid, () -> {
                var selected = list.getSelectionModel().getSelectedItems().stream()
                        .map(ActiveOrder::id).collect(Collectors.toSet());
                if (scope.getValue() == Scope.SELECTED && selected.isEmpty()) {
                    throw new IllegalArgumentException("Select at least one active PO.");
                }
                return new Save(config, scope.getValue(), selected);
            });
            if (request.isEmpty()) return;
            if (request.get().scope() != Scope.NEW_ONLY && !confirm("Replace workflows and recalculate deadlines on "
                    + (request.get().scope() == Scope.ALL_ACTIVE ? "ALL active " + config.type() : "selected") + " orders?")) return;
            api.saveWorkflow(request.get());
            window.close();
        } catch (Exception ex) {
            error(ex.getMessage());
        }
    }

    private boolean confirm(String text) {
        var confirm = new Alert(Alert.AlertType.CONFIRMATION, text);
        confirm.initOwner(window);
        return confirm.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK;
    }
}
