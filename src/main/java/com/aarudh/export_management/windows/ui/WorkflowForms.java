package com.aarudh.export_management.windows.ui;

import com.aarudh.export_management.dto.Workflow.*;
import com.aarudh.export_management.model.enums.ProductionStage;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.stage.Window;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.*;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import javafx.util.StringConverter;

final class WorkflowForms {
    private WorkflowForms() {}

    static void error(String message) {
        var alert = new Alert(Alert.AlertType.ERROR, message);
        alert.setHeaderText("Workflow could not be updated");
        alert.showAndWait();
    }

    static String label(Object value) {
        return value == null ? "" : value.toString().replace('_', ' ');
    }

    static GridPane form() {
        var grid = new GridPane();
        grid.setPadding(new Insets(16));
        grid.setHgap(16);
        grid.setVgap(10);
        return grid;
    }

    static <T extends Node> T row(GridPane grid, String name, T input) {
        var label = new Label(name);
        label.setMinWidth(Label.USE_PREF_SIZE);
        GridPane.setHgrow(input, Priority.ALWAYS);
        grid.addRow(grid.getRowCount(), label, input);
        return input;
    }

    static TextField text(GridPane grid, String name, Object value) {
        return row(grid, name, new TextField(Objects.toString(value, "")));
    }

    static CheckBox check(GridPane grid, String name, boolean value) {
        var check = row(grid, name, new CheckBox());
        check.setSelected(value);
        return check;
    }

    private static ComboBox<String> department(GridPane grid, String label, String selected,
                                                Collection<String> available) {
        var options = new ArrayList<>(available);
        if (selected != null && !selected.isBlank() && !options.contains(selected)) options.add(selected);
        var box = choice(grid, label, options, selected == null || selected.isBlank() ? null : selected);
        box.setPromptText("Select department (optional)");
        return box;
    }

    private static String departmentValue(ComboBox<String> field) {
        return Objects.toString(field.getValue(), "");
    }

    static <T> ComboBox<T> choice(GridPane grid, String label, Collection<T> values, T initial) {
        ComboBox<T> box = row(grid, label, new ComboBox<>());
        box.getItems().setAll(values);
        box.setValue(initial);
        box.setMaxWidth(Double.MAX_VALUE);
        return box;
    }

    static Integer optional(TextField field) {
        return field.getText().isBlank() ? null : number(field);
    }

    static int number(TextField field) {
        try {
            return Integer.parseInt(field.getText().strip());
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Expected a whole number: " + field.getText(), ex);
        }
    }

    static <T> Optional<T> edit(Window owner, String title, Node body, Supplier<T> read) {
        Dialog<T> dialog = new Dialog<>();
        dialog.initOwner(owner);
        dialog.setTitle(title);
        dialog.setResizable(true);
        dialog.getDialogPane().setContent(body);
        dialog.getDialogPane().setPrefWidth(620);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        dialog.setResultConverter(button -> null);
        dialog.getDialogPane().lookupButton(ButtonType.OK).addEventFilter(ActionEvent.ACTION, event -> {
            event.consume();
            try {
                dialog.setResult(read.get());
            } catch (IllegalArgumentException | java.time.DateTimeException ex) {
                error(ex.getMessage());
            }
        });
        return dialog.showAndWait();
    }

    static Optional<Step> process(Window owner, Step old, List<Step> steps, List<String> departments) {
        var grid = form();
        var name = text(grid, "Process name", old.name());
        name.setEditable(old.name().isEmpty());
        var description = text(grid, "Description", old.description());
        var team = department(grid, "Responsible department", old.department(), departments);
        var stage = choice(grid, "Production log link", Arrays.asList(ProductionStage.values()), old.stage());
        stage.setPromptText("Manual process");
        var unlink = new Button("Clear production link");
        unlink.setOnAction(e -> stage.setValue(null));
        row(grid, "", unlink);
        ListView<String> dependencies = row(grid, "Depends on (multi-select)", new ListView<>());
        dependencies.setPrefHeight(100);
        dependencies.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        steps.stream().map(Step::name).filter(n -> !n.equals(old.name())).forEach(dependencies.getItems()::add);
        old.dependencies().forEach(dependencies.getSelectionModel()::select);
        var any = check(grid, "Any dependency (off = all)", old.anyDependency());
        var hours = text(grid, "Expected hours (0 = unspecified)", old.expectedHours());
        var mandatory = check(grid, "Required before closure", old.mandatory());
        var auto = check(grid, "Complete on satisfying documents", old.automatic());
        var active = check(grid, "Active", old.active());
        return edit(owner, "Process - independent processes can run in parallel", grid, () -> {
            String key = name.getText().strip();
            if (key.isBlank() || (old.name().isBlank() && steps.stream().anyMatch(s -> s.name().equalsIgnoreCase(key)))) {
                throw new IllegalArgumentException("Enter a unique process name.");
            }
            return new Step(key, description.getText(), departmentValue(team), stage.getValue(),
                    List.copyOf(dependencies.getSelectionModel().getSelectedItems()), any.isSelected(),
                    number(hours), mandatory.isSelected(), auto.isSelected(), active.isSelected());
        });
    }

    static Optional<Rule> document(Window owner, Rule old, List<Step> steps, List<Rule> rules, int page,
                                   List<String> departments) {
        var documents = form();
        var name = text(documents, "Document name", old.name());
        var team = department(documents, "Responsible department", old.department(), departments);
        var required = check(documents, "Required", old.required());
        var approval = check(documents, "Approval required", old.approval());
        var approver = department(documents, "Approving department", old.approver(), departments);
        var formats = new EnumMap<Format, CheckBox>(Format.class);
        var boxes = row(documents, "Allowed uploads", new HBox(10));
        for (Format format : Format.values()) {
            var box = new CheckBox(format.name());
            box.setSelected(old.formats().contains(format));
            formats.put(format, box);
            boxes.getChildren().add(box);
        }
        row(documents, "Revisions", new Label("All uploaded versions are retained."));

        var link = form();
        Deadline d = old.deadline();
        row(link, "", new Label("The trigger is the event that starts this document's deadline clock."));
        var trigger = choice(link, "Start deadline when", List.of(Trigger.values()), d.trigger());
        trigger.setConverter(new StringConverter<>() {
            @Override public String toString(Trigger value) {
                if (value == null) return "";
                return switch (value) {
                    case PO_CREATED -> "PO is created";
                    case DELIVERY_DATE -> "Delivery date";
                    case PROCESS_STARTED -> "A process starts";
                    case PROCESS_COMPLETED -> "A process completes";
                    case DOCUMENT_UPLOADED -> "Another document is uploaded";
                    case DOCUMENT_APPROVED -> "Another document is approved";
                };
            }
            @Override public Trigger fromString(String value) {
                return Arrays.stream(Trigger.values()).filter(item -> toString(item).equals(value)).findFirst().orElse(null);
            }
        });
        ComboBox<String> source = choice(link, "Source process or document", List.of(), "");
        var processes = new ArrayList<String>();
        processes.add("");
        steps.stream().filter(Step::active).map(Step::name).forEach(processes::add);
        var byName = new LinkedHashMap<String, String>();
        rules.stream().filter(r -> !r.key().equals(old.key())).forEach(r -> byName.put(r.name(), r.key()));
        Runnable sources = () -> {
            source.getItems().clear();
            switch (trigger.getValue()) {
                case PROCESS_STARTED, PROCESS_COMPLETED -> source.getItems().addAll(processes);
                case DOCUMENT_UPLOADED, DOCUMENT_APPROVED -> source.getItems().addAll(byName.keySet());
                default -> { }
            }
            source.setDisable(source.getItems().isEmpty());
            source.setValue("");
        };
        sources.run();
        source.setValue(switch (d.trigger()) {
            case DOCUMENT_UPLOADED, DOCUMENT_APPROVED -> rules.stream().filter(r -> r.key().equals(d.source()))
                    .map(Rule::name).findFirst().orElse("");
            default -> d.source();
        });
        trigger.setOnAction(event -> sources.run());
        var gate = choice(link, "Blocks completion of", processes, old.blocksProcess());
        gate.setPromptText("None");
        var closure = check(link, "Block PO closure", old.blocksClosure());

        var deadlines = form();
        var offset = new TextField(Objects.toString(d.offset(), ""));
        var offsetName = new Label(offsetCaption(d.trigger()));
        offsetName.setMinWidth(Label.USE_PREF_SIZE);
        GridPane.setHgrow(offset, Priority.ALWAYS);
        deadlines.addRow(deadlines.getRowCount(), offsetName, offset);
        trigger.valueProperty().addListener((property, previous, selected) ->
                offsetName.setText(offsetCaption(selected)));
        row(deadlines, "", new Label("Example: 4 hours after PO creation, or 3 days before delivery. "
                + "Blank turns off the primary due date and its alerts; a configured safety deadline can still alert."));
        var unit = choice(deadlines, "Units", List.of(Unit.values()), d.unit());
        unit.setConverter(new StringConverter<>() {
            @Override public String toString(Unit value) { return value == null ? "" : label(value); }
            @Override public Unit fromString(String value) {
                return Arrays.stream(Unit.values()).filter(item -> label(item).equals(value)).findFirst().orElse(null);
            }
        });
        var cutoff = text(deadlines, "Cutoff for day-based deadlines (HH:mm)", d.cutoff());
        var safety = text(deadlines, "Safety: days before delivery", d.safetyDays());
        row(deadlines, "", new Label("Optional backup deadline based on delivery, even if the trigger is still waiting. "
                + "The earlier deadline applies. Day-based offsets use the cutoff time; minutes/hours do not."));

        var alerts = form();
        Escalation e = old.escalation();
        var priority = choice(alerts, "Priority", List.of(Importance.values()), e.priority());
        var yellow = text(alerts, "Yellow minutes before", e.yellowMinutes());
        var red = text(alerts, "Red minutes before", e.redMinutes());
        var recipient = text(alerts, "Escalate to", e.recipient());
        var after = text(alerts, "Minutes overdue (optional)", e.escalateAfterMinutes());
        var sound = check(alerts, "Sound", e.sound());
        var flash = check(alerts, "Flash when overdue", e.flash());
        var tabs = new TabPane(new Tab("Documents", documents), new Tab("When deadline starts", link),
                new Tab("Deadlines", deadlines), new Tab("Escalations", alerts));
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        tabs.getSelectionModel().select(page);
        return edit(owner, "Document rule", tabs, () -> {
            String title = name.getText().strip();
            if (title.isBlank() || rules.stream().anyMatch(r -> !r.key().equals(old.key()) && r.name().equalsIgnoreCase(title))) {
                throw new IllegalArgumentException("Enter a unique document name.");
            }
            var allowed = EnumSet.noneOf(Format.class);
            formats.forEach((format, box) -> { if (box.isSelected()) allowed.add(format); });
            String selected = Objects.toString(source.getValue(), "");
            String key = switch (trigger.getValue()) {
                case DOCUMENT_UPLOADED, DOCUMENT_APPROVED -> byName.getOrDefault(selected, "");
                default -> selected;
            };
            return new Rule(old.key(), title, departmentValue(team), departmentValue(approver), required.isSelected(),
                    approval.isSelected(), allowed, Objects.toString(gate.getValue(), ""), closure.isSelected(),
                    new Deadline(trigger.getValue(), key, optional(offset), unit.getValue(),
                            LocalTime.parse(cutoff.getText()), optional(safety)),
                    new Escalation(priority.getValue(), number(yellow), number(red), recipient.getText(),
                            optional(after), sound.isSelected(), flash.isSelected()));
        });
    }

    private static String offsetCaption(Trigger trigger) {
        return trigger == Trigger.DELIVERY_DATE
                ? "Offset before delivery (blank = off)" : "Offset after trigger (blank = off)";
    }

    static Supplier<Notifications> notifications(GridPane grid, Notifications n) {
        var morning = text(grid, "Morning reminder (HH:mm)", n.morning());
        var extra = text(grid, "Additional time (optional)", n.additional());
        var repeat = text(grid, "Repeat minutes (blank = off)", n.repeatMinutes());
        var sound = check(grid, "Sound", n.sound());
        var flash = check(grid, "Flashing", n.flash());
        var popup = check(grid, "Desktop pop-up", n.popup());
        var weekends = check(grid, "Include weekends", n.weekends());
        var from = text(grid, "Working hours from", n.from());
        var until = text(grid, "Working hours until", n.until());
        var zone = text(grid, "Factory time zone", n.zone());
        var holidays = text(grid, "Holidays (YYYY-MM-DD, ...)", n.holidays().stream().sorted()
                .map(LocalDate::toString).collect(Collectors.joining(", ")));
        return () -> new Notifications(LocalTime.parse(morning.getText()),
                extra.getText().isBlank() ? null : LocalTime.parse(extra.getText()), optional(repeat),
                sound.isSelected(), flash.isSelected(), popup.isSelected(), weekends.isSelected(),
                LocalTime.parse(from.getText()), LocalTime.parse(until.getText()), zone.getText().strip(),
                Arrays.stream(holidays.getText().split(",")).map(String::strip).filter(s -> !s.isBlank())
                        .map(LocalDate::parse).collect(Collectors.toSet()));
    }
}
