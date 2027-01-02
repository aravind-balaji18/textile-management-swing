package com.aarudh.export_management.windows.ui;

import com.aarudh.export_management.dto.Workflow;
import com.aarudh.export_management.dto.Workflow.*;
import com.aarudh.export_management.windows.client.PurchaseOrderApiClient;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.io.File;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.UUID;

import static com.aarudh.export_management.windows.ui.WorkflowForms.*;

final class WorkflowChecklist {
    private final Stage window = new Stage();
    private final PurchaseOrderApiClient api = new PurchaseOrderApiClient();
    private final VBox documents = new VBox(10);
    private final VBox processes = new VBox(10);
    private final Label heading = new Label();
    private final Label projectionNote = new Label();
    private final Label closure = new Label();
    private final ArrayList<Runnable> timers = new ArrayList<>();
    private UUID id;
    private Board board;
    private long loaded;

    void show(Window owner, UUID poId, String title, Board initial) {
        id = poId;
        window.initOwner(owner);
        window.initModality(Modality.WINDOW_MODAL);
        window.setTitle(title + " - Document checklist");
        var tabs = new TabPane(new Tab("Document checklist", scroll(documents)), new Tab("Processes", scroll(processes)));
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        var refresh = new Button("Refresh");
        refresh.setDisable(id == null);
        refresh.setOnAction(e -> run(() -> api.board(id)));
        var done = new Button("Close");
        done.setOnAction(e -> window.close());
        closure.setWrapText(true);
        projectionNote.setWrapText(true);
        var root = new VBox(10, new HBox(14, heading, refresh, done), projectionNote, closure, tabs);
        root.setPadding(new Insets(16));
        VBox.setVgrow(tabs, Priority.ALWAYS);
        window.setScene(new Scene(root, 920, 640));
        render(initial);
        Timeline timer = new Timeline(new KeyFrame(javafx.util.Duration.seconds(1), e -> timers.forEach(Runnable::run)));
        timer.setCycleCount(Timeline.INDEFINITE);
        if (id != null && !board.closed()) timer.play();
        window.setOnHidden(e -> timer.stop());
        window.showAndWait();
    }

    private ScrollPane scroll(VBox content) {
        content.setPadding(new Insets(10));
        var scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        return scroll;
    }

    private void render(Board value) {
        board = value;
        loaded = System.nanoTime();
        timers.clear();
        documents.getChildren().clear();
        processes.getChildren().clear();
        heading.setText(board.template() + " v" + board.revision() + "  |  " + board.notifications().zone()
                + (board.closed() ? "  |  Closed - read only" : ""));
        projectionNote.setManaged(board.projected());
        projectionNote.setVisible(board.projected());
        projectionNote.setText(board.projected()
                ? "Estimated only: each process starts after its prerequisites and finishes within its maximum time. "
                    + "Required documents are assumed to arrive by their deadlines."
                : "");
        closure.setText(board.closureBlockers().isEmpty() ? "All closure requirements met"
                : "Blocks closure: " + String.join(", ", board.closureBlockers()));
        for (Task task : board.tasks()) documents.getChildren().add(document(task));
        for (ProcessView p : board.processes()) {
            Step s = p.step();
            String starts = board.projected() ? "Estimated start: " : "Started: ";
            String completions = board.projected() ? "Estimated completion: " : "Completed: ";
            String maximum = s.expectedHours() > 0 ? "Maximum: " + s.expectedHours() + "h"
                    : "Maximum time not configured (no process alarm)";
            var details = new Label(starts + date(p.started()) + "    " + completions + date(p.completed())
                    + "    " + maximum);
            var time = new Label();
            var box = new VBox(6, new Label(s.name() + "  |  " + s.department() + "  |  " + s.description()),
                    details, time);
            Runnable tick = () -> {
                var now = board.now().plusNanos(System.nanoTime() - loaded);
                boolean late = !board.projected() && p.completed() == null && p.due() != null
                        && !now.isBefore(p.due());
                boolean completedLate = p.completed() != null && p.due() != null && p.completed().isAfter(p.due());
                String remaining = p.due() == null || p.completed() != null || board.projected() ? ""
                        : "   |   " + remaining(Duration.between(now, p.due()));
                String status = late ? "OVERDUE" : completedLate ? "COMPLETED LATE"
                        : board.projected() ? "ESTIMATED" : "ON TIME";
                time.setText(status + "   |   Maximum completion: " + date(p.due()) + remaining);
                box.setStyle("-fx-background-radius: 6; -fx-background-color: "
                        + color(late ? Level.OVERDUE : Level.NORMAL, p.completed() != null, board.closed()) + ";");
            };
            timers.add(tick);
            tick.run();
            if (!p.blockedBy().isBlank()) box.getChildren().add(new Label("Waiting for " + p.blockedBy()));
            else if (editable() && p.completed() == null) {
                box.getChildren().add(action(p.started() == null ? Operation.START : Operation.COMPLETE, s.name()));
            }
            processes.getChildren().addAll(box, new Separator());
        }
    }

    private VBox document(Task task) {
        Rule r = task.rule();
        var heading = new Label(r.name() + "   |   " + label(task.status()) + "   |   "
                + (r.required() ? "Required" : "Optional") + "   |   " + r.escalation().priority());
        heading.setStyle("-fx-font-weight: bold; -fx-font-size: 14px;");
        var details = new Label(task.reason() + "   |   " + r.department()
                + (r.approval() ? "   |   Approval: " + r.approver() : ""));
        details.setWrapText(true);
        var time = new Label();
        var box = new VBox(6, heading, details, time);
        box.setPadding(new Insets(12));
        Runnable tick = () -> {
            var now = board.now().plusNanos(System.nanoTime() - loaded);
            var level = Workflow.level(r, task.satisfied(), board.closed(), now, task.due());
            String remaining = task.due() == null || task.satisfied() || board.closed() ? "" : "   |   "
                    + remaining(Duration.between(now, task.due()));
            time.setText(label(level) + "   |   Anchor: " + date(task.triggered()) + "   |   Due: " + date(task.due()) + remaining);
            box.setStyle("-fx-background-radius: 6; -fx-background-color: " + color(level, task.satisfied(), board.closed()) + ";");
        };
        timers.add(tick);
        tick.run();
        var actions = new HBox(8);
        if (!task.versions().isEmpty() && id != null) {
            var versions = new ComboBox<String>();
            int number = 0;
            for (FileVersion version : task.versions()) {
                versions.getItems().add("v" + (++number) + " - " + version.name() + " - " + date(version.uploaded()));
            }
            versions.setPrefWidth(290);
            versions.getSelectionModel().selectLast();
            var open = new Button("Open");
            open.setOnAction(e -> {
                int selected = versions.getSelectionModel().getSelectedIndex();
                try {
                    api.openVersion(id, r.key(), selected + 1, task.versions().get(selected).name());
                } catch (Exception ex) {
                    error(ex.getMessage());
                }
            });
            actions.getChildren().addAll(versions, open);
        }
        if (editable()) {
            if (task.status() == Status.NOT_REQUIRED) {
                actions.getChildren().add(action(Operation.REINSTATE, r.key()));
            } else {
                if (task.status() == Status.NOT_REQUESTED) actions.getChildren().add(action(Operation.REQUEST, r.key()));
                var upload = new Button("Upload " + r.formats());
                upload.setOnAction(e -> {
                    File file = new FileChooser().showOpenDialog(window);
                    if (file != null) run(() -> {
                        api.uploadVersion(id, r.key(), board.sequence(), file);
                        return api.board(id);
                    });
                });
                actions.getChildren().add(upload);
                if (task.status() == Status.AWAITING_APPROVAL) actions.getChildren().add(action(Operation.APPROVE, r.key()));
                if (java.util.Arrays.stream(com.aarudh.export_management.model.enums.OrderType.values())
                        .flatMap(type -> Workflow.dispatch(type).stream()).noneMatch(type -> type.name().equals(r.key()))) {
                    actions.getChildren().add(action(Operation.WAIVE, r.key()));
                }
            }
        }
        box.getChildren().add(actions);
        return box;
    }

    static String color(Level level, boolean satisfied, boolean closed) {
        if (closed) return "#e5e7eb";
        if (satisfied) return "#dcfce7";
        return switch (level) {
            case NORMAL -> "#ffffff";
            case YELLOW -> "#fff2ac";
            case RED, OVERDUE -> "#ffc7c7";
        };
    }

    private String date(LocalDateTime time) {
        return time == null ? "-" : time.format(DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm"));
    }

    private String remaining(Duration time) {
        var span = time.abs();
        return "%d days %02d:%02d:%02d %s".formatted(span.toDays(), span.toHoursPart(), span.toMinutesPart(),
                span.toSecondsPart(), time.isNegative() || time.isZero() ? "overdue" : "remaining");
    }

    private boolean editable() {
        return id != null && !board.closed();
    }

    private Button action(Operation op, String key) {
        var button = new Button(op == Operation.WAIVE ? "Not required" : label(op));
        button.setOnAction(event -> {
            String reason = "";
            if (op == Operation.WAIVE) {
                var prompt = new TextInputDialog();
                prompt.initOwner(window);
                prompt.setHeaderText("Why is this document not required?");
                var answer = prompt.showAndWait();
                if (answer.isEmpty()) return;
                reason = answer.get();
            }
            var request = new Action(op, key, reason, board.sequence());
            run(() -> api.act(id, request));
        });
        return button;
    }

    private void run(java.util.concurrent.Callable<Board> operation) {
        try {
            render(operation.call());
        } catch (Exception ex) {
            error(ex.getMessage());
        }
    }
}
