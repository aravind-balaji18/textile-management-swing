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

    private enum DeadlineMode { NONE, BY_PREVIOUS_COMPLETION, AFTER_PREVIOUS_COMPLETION, LEGACY }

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
        ListView<String> dependencies = row(grid, "Previous process(es)", new ListView<>());
        dependencies.setPrefHeight(100);
        dependencies.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        steps.stream().map(Step::name).filter(n -> !n.equals(old.name())).forEach(dependencies.getItems()::add);
        old.dependencies().forEach(dependencies.getSelectionModel()::select);
        var any = check(grid, "Allow start after any one previous process completes", old.anyDependency());
        var hours = text(grid, "Maximum duration (hours)", old.expectedHours());
        row(grid, "", new Label("The alarm clock starts when the process is marked Started. "
                + "48 hours is 2 days; 0 disables its duration alarm."));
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

        var processRequirements = form();
        var processOptions = new ArrayList<>(steps.stream().filter(Step::active).map(Step::name).toList());
        if (!old.blocksProcess().isBlank() && !processOptions.contains(old.blocksProcess())) {
            processOptions.add(old.blocksProcess());
        }
        var neededFor = choice(processRequirements, "Required for process", processOptions,
                old.blocksProcess().isBlank() ? null : old.blocksProcess());
        neededFor.setPromptText("No process-specific requirement");
        var blocksClosure = check(processRequirements, "Block PO closure", old.blocksClosure());
        row(processRequirements, "", new Label("A required document must be received (and approved, if required) "
                + "before this process can start or complete."));

        Deadline d = old.deadline();
        var deadlines = form();
        var mode = choice(deadlines, "When should the document be due?",
                List.of(DeadlineMode.values()), deadlineMode(d));
        mode.setConverter(new StringConverter<>() {
            @Override public String toString(DeadlineMode value) {
                if (value == null) return "";
                return switch (value) {
                    case NONE -> "No deadline";
                    case BY_PREVIOUS_COMPLETION -> "By previous process completion";
                    case AFTER_PREVIOUS_COMPLETION -> "After previous process completion";
                    case LEGACY -> "Keep existing deadline rule (legacy)";
                };
            }
            @Override public DeadlineMode fromString(String value) {
                return Arrays.stream(DeadlineMode.values()).filter(item -> toString(item).equals(value))
                        .findFirst().orElse(null);
            }
        });
        var priorProcess = choice(deadlines, "Previous process", List.of(), "");
        priorProcess.setConverter(new StringConverter<>() {
            @Override public String toString(String value) { return value == null || value.isBlank() ? "PO creation" : value; }
            @Override public String fromString(String value) { return "PO creation".equals(value) ? "" : value; }
        });
        var amount = text(deadlines, "Time allowed after completion", d.offset() != null && d.offset() > 0 ? d.offset() : "");
        var unit = choice(deadlines, "Units", List.of(Unit.HOURS, Unit.DAYS),
                d.unit() == Unit.DAYS ? Unit.DAYS : Unit.HOURS);
        unit.setConverter(new StringConverter<>() {
            @Override public String toString(Unit value) { return value == null ? "" : label(value); }
            @Override public Unit fromString(String value) {
                return Arrays.stream(Unit.values()).filter(item -> label(item).equals(value)).findFirst().orElse(null);
            }
        });
        var cutoff = text(deadlines, "Day deadline cutoff (HH:mm)", d.cutoff());
        var legacy = new Label("This document uses an older deadline rule. Choose another option to replace it.");
        legacy.setWrapText(true);
        row(deadlines, "", legacy);
        row(deadlines, "", new Label("Choose a previous process for this document. It is due at that process's "
                + "maximum completion time (or earlier if it finishes early), or a set time after it actually completes. "
                + "For the first process, choose PO creation."));

        Runnable sources = () -> {
            String previous = Objects.toString(priorProcess.getValue(), "");
            var available = new ArrayList<String>();
            available.add("");
            Step target = steps.stream().filter(step -> step.name().equals(neededFor.getValue())).findFirst().orElse(null);
            if (target != null) {
                available.addAll(target.dependencies());
            } else {
                steps.stream().filter(Step::active).map(Step::name).forEach(available::add);
            }
            if (!previous.isBlank() && !available.contains(previous)) available.add(previous);
            priorProcess.getItems().setAll(available);
            priorProcess.setValue(previous);
        };
        sources.run();
        String oldSource = switch (d.trigger()) {
            case PROCESS_MAX, PROCESS_COMPLETED, PROCESS_STARTED -> d.source();
            default -> "";
        };
        if (!oldSource.isBlank()) {
            if (!priorProcess.getItems().contains(oldSource)) priorProcess.getItems().add(oldSource);
            priorProcess.setValue(oldSource);
        }
        neededFor.valueProperty().addListener((property, previous, selected) -> {
            sources.run();
            Step target = steps.stream().filter(step -> step.name().equals(selected)).findFirst().orElse(null);
            if (priorProcess.getValue().isBlank() && target != null && target.dependencies().size() == 1) {
                priorProcess.setValue(target.dependencies().getFirst());
            }
        });
        Runnable controls = () -> {
            DeadlineMode selected = mode.getValue();
            boolean after = selected == DeadlineMode.AFTER_PREVIOUS_COMPLETION;
            boolean legacyRule = selected == DeadlineMode.LEGACY;
            priorProcess.setDisable(selected == DeadlineMode.NONE || legacyRule);
            amount.setDisable(!after);
            unit.setDisable(!after);
            cutoff.setDisable(!after || unit.getValue() != Unit.DAYS);
            legacy.setVisible(legacyRule);
            legacy.setManaged(legacyRule);
        };
        mode.valueProperty().addListener((property, previous, selected) -> controls.run());
        unit.valueProperty().addListener((property, previous, selected) -> controls.run());
        controls.run();

        var alerts = form();
        Escalation e = old.escalation();
        var priority = choice(alerts, "Priority", List.of(Importance.values()), e.priority());
        var yellow = text(alerts, "Yellow minutes before", e.yellowMinutes());
        var red = text(alerts, "Red minutes before", e.redMinutes());
        var recipient = text(alerts, "Escalate to", e.recipient());
        var after = text(alerts, "Minutes overdue (optional)", e.escalateAfterMinutes());
        var sound = check(alerts, "Sound", e.sound());
        var flash = check(alerts, "Flash when overdue", e.flash());
        var tabs = new TabPane(new Tab("Document", documents), new Tab("Process requirement", processRequirements),
                new Tab("Deadline", deadlines), new Tab("Alerts", alerts));
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        tabs.getSelectionModel().select(page);
        return edit(owner, "Document rule", tabs, () -> {
            String title = name.getText().strip();
            if (title.isBlank() || rules.stream().anyMatch(r -> !r.key().equals(old.key()) && r.name().equalsIgnoreCase(title))) {
                throw new IllegalArgumentException("Enter a unique document name.");
            }
            var allowed = EnumSet.noneOf(Format.class);
            formats.forEach((format, box) -> { if (box.isSelected()) allowed.add(format); });
            Deadline deadline = switch (mode.getValue()) {
                case NONE -> new Deadline(Trigger.PO_CREATED, "", null, unit.getValue(),
                        LocalTime.parse(cutoff.getText()), null);
                case BY_PREVIOUS_COMPLETION -> new Deadline(priorProcess.getValue().isBlank()
                        ? Trigger.PO_CREATED : Trigger.PROCESS_MAX, priorProcess.getValue(), 0, unit.getValue(),
                        LocalTime.parse(cutoff.getText()), null);
                case AFTER_PREVIOUS_COMPLETION -> {
                    Integer duration = optional(amount);
                    if (duration == null || duration <= 0) {
                        throw new IllegalArgumentException("Enter a positive time after the previous process completes.");
                    }
                    yield new Deadline(priorProcess.getValue().isBlank()
                            ? Trigger.PO_CREATED : Trigger.PROCESS_COMPLETED, priorProcess.getValue(), duration,
                            unit.getValue(), LocalTime.parse(cutoff.getText()), null);
                }
                case LEGACY -> d;
            };
            return new Rule(old.key(), title, departmentValue(team), departmentValue(approver), required.isSelected(),
                    approval.isSelected(), allowed, Objects.toString(neededFor.getValue(), ""), blocksClosure.isSelected(),
                    deadline, new Escalation(priority.getValue(), number(yellow), number(red), recipient.getText(),
                    optional(after), sound.isSelected(), flash.isSelected()));
        });
    }

    private static DeadlineMode deadlineMode(Deadline deadline) {
        if (deadline.safetyDays() != null) return DeadlineMode.LEGACY;
        if (deadline.offset() == null) return DeadlineMode.NONE;
        return switch (deadline.trigger()) {
            case PROCESS_MAX -> DeadlineMode.BY_PREVIOUS_COMPLETION;
            case PROCESS_COMPLETED -> deadline.offset() == 0
                    ? DeadlineMode.BY_PREVIOUS_COMPLETION : DeadlineMode.AFTER_PREVIOUS_COMPLETION;
            case PO_CREATED -> deadline.offset() == 0
                    ? DeadlineMode.BY_PREVIOUS_COMPLETION : DeadlineMode.AFTER_PREVIOUS_COMPLETION;
            default -> DeadlineMode.LEGACY;
        };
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
