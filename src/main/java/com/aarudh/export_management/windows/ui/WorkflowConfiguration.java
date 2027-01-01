package com.aarudh.export_management.windows.ui;

import com.aarudh.export_management.dto.PurchaseOrderResponse;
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
    private List<Config> configs;
    private Supplier<Notifications> notifications;
    private Config current;

    void show(Window owner) {
        try {
            configs = api.configurations();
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
        var load = new Button("Load");
        var copy = new Button("Copy template");
        var save = new Button("Save changes");
        var preview = new Button("Preview workflow");
        var cancel = new Button("Cancel");
        type.setOnAction(event -> listTemplates());
        load.setOnAction(event -> {
            if (confirm("Replace the current draft with the selected configuration?")) load(selected());
        });
        copy.setOnAction(event -> copy());
        save.setOnAction(event -> save());
        preview.setOnAction(event -> preview());
        cancel.setOnAction(event -> window.close());
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        var root = new VBox(14, new HBox(10, type, template, load, copy), version, tabs,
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
                + "   |   Select Load to switch drafts");
        steps.clear();
        rules.clear();
        steps.addAll(config.steps());
        rules.addAll(config.rules());
        var grid = form();
        notifications = notifications(grid, config.notifications());
        tabs.getTabs().setAll(new Tab("Processes"), new Tab("Documents"), new Tab("Workflow"),
                new Tab("Deadlines"), new Tab("Escalations"), new Tab("Notifications", new ScrollPane(grid)));
        refresh();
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
            process(window, old, steps).ifPresent(value -> {
                if (index < 0) steps.add(value); else steps.set(index, value);
                refresh();
            });
        } else {
            Rule old = index < 0 ? new Rule(UUID.randomUUID().toString(), "", "", "", true, false,
                    Set.of(Format.PDF), "", false, new Deadline(Trigger.PO_CREATED, "", null, Unit.HOURS,
                    LocalTime.of(17, 0), null), new Escalation(Importance.MEDIUM, 1440, 0, "", null, true, true))
                    : rules.get(index);
            document(window, old, steps, rules, page - 1).ifPresent(value -> {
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
        var created = text(grid, "Created (factory time)", LocalDateTime.now().withSecond(0).withNano(0));
        var delivery = row(grid, "Delivery", new DatePicker(LocalDate.now().plusDays(30)));
        var request = edit(window, "Preview dates", grid,
                () -> new Preview(draft(), LocalDateTime.parse(created.getText()), delivery.getValue()));
        if (request.isEmpty()) return;
        try {
            new WorkflowChecklist().show(window, null, "Preview at creation", api.preview(request.get()));
        } catch (Exception ex) {
            error(ex.getMessage());
        }
    }

    private void save() {
        try {
            Config config = draft();
            var grid = form();
            var scope = choice(grid, "Apply to", List.of(Scope.values()), Scope.NEW_ONLY);
            var active = api.getAllPurchaseOrders().stream().filter(po -> po.orderType() == config.type()
                    && !po.workflow().closed()).toList();
            ListView<String> list = row(grid, "Active POs (multi-select)", new ListView<>());
            list.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
            list.getItems().setAll(active.stream().map(po -> po.poNumber() + " / " + po.workflow().template()).toList());
            list.disableProperty().bind(scope.valueProperty().isNotEqualTo(Scope.SELECTED));
            var request = edit(window, "Save revision - " + config.type(), grid, () -> new Save(config, scope.getValue(),
                    list.getSelectionModel().getSelectedIndices().stream().map(active::get)
                            .map(PurchaseOrderResponse::id).collect(Collectors.toSet())));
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
