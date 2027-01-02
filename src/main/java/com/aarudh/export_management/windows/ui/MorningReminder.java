package com.aarudh.export_management.windows.ui;

import com.aarudh.export_management.dto.PurchaseOrderResponse;
import com.aarudh.export_management.dto.Workflow.*;
import com.aarudh.export_management.model.enums.ProductionStage;
import com.aarudh.export_management.windows.client.PurchaseOrderApiClient;
import com.aarudh.export_management.windows.client.SessionClient;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.util.Duration;

import java.awt.Toolkit;
import java.lang.ref.WeakReference;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Consumer;

public final class MorningReminder {
    static final BooleanProperty pulse = new SimpleBooleanProperty();
    private static final Map<UUID, String> lastSlot = new HashMap<>();
    private static Set<String> activeAlerts = Set.of();
    private static final Map<UUID, EnumSet<ProductionStage>> highlights = new HashMap<>();
    private static final Set<UUID> materials = new HashSet<>();
    private static Consumer<List<PurchaseOrderResponse>> refresh;
    private static Timeline timeline;
    private static Timeline flash;
    private static boolean loading;
    private static boolean failed;
    private static WeakReference<Button> yarn;
    private static WeakReference<Button> weaving;
    private static WeakReference<Button> material;
    private static UUID showing;

    private MorningReminder() {}

    public static void start() {
        if (timeline != null) return;
        timeline = new Timeline(new KeyFrame(Duration.seconds(30), event -> poll()));
        timeline.setCycleCount(Animation.INDEFINITE);
        timeline.play();
        flash = new Timeline(new KeyFrame(Duration.seconds(1), e -> pulse.set(!pulse.get())));
        flash.setCycleCount(Animation.INDEFINITE);
        flash.play();
        poll();
    }

    public static void stop() {
        if (timeline == null) return;
        timeline.stop();
        flash.stop();
        timeline = null;
        refresh = null;
        showing = null;
        loading = false;
        failed = false;
        lastSlot.clear();
        activeAlerts = Set.of();
        highlights.clear();
        materials.clear();
        pulse.set(false);
    }

    static void onRefresh(Consumer<List<PurchaseOrderResponse>> listener) {
        refresh = listener;
    }

    static void highlight(UUID id, Button yarnButton, Button weavingButton, Button materialsButton) {
        showing = id;
        yarn = new WeakReference<>(yarnButton);
        weaving = new WeakReference<>(weavingButton);
        material = new WeakReference<>(materialsButton);
        updateButtons();
    }

    private static void poll() {
        if (loading || !SessionClient.signedIn()) return;
        var activeTimer = timeline;
        var api = new PurchaseOrderApiClient();
        loading = true;
        Thread.startVirtualThread(() -> {
            try {
                var orders = api.getAllPurchaseOrders();
                Platform.runLater(() -> {
                    if (timeline != activeTimer) return;
                    loading = false;
                    failed = false;
                    if (refresh != null) refresh.accept(orders);
                    notifyUsers(orders);
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    if (timeline != activeTimer) return;
                    loading = false;
                    if (!failed) new Alert(Alert.AlertType.WARNING, "PO alerts could not refresh: " + ex.getMessage()).show();
                    failed = true;
                });
            }
        });
    }

    static String slot(Board board) {
        var n = board.notifications();
        var day = board.now().toLocalDate();
        var now = board.now().toLocalTime().truncatedTo(ChronoUnit.MINUTES);
        LocalTime start = now.isBefore(n.morning()) ? null : n.morning();
        if (n.additional() != null && !now.isBefore(n.additional()) && (start == null || start.isBefore(n.additional()))) {
            start = n.additional();
        }
        if (start == null) return null;
        long repeat = n.repeatMinutes() == null ? 0 : ChronoUnit.MINUTES.between(start, now) / n.repeatMinutes();
        return day + "/" + start + "/" + repeat;
    }

    private static void notifyUsers(List<PurchaseOrderResponse> orders) {
        var messages = new ArrayList<String>();
        Set<String> currentAlerts = new HashSet<>();
        boolean sound = false;
        highlights.clear();
        materials.clear();
        for (var po : orders) {
            var board = po.workflow();
            var settings = board.notifications();
            var day = board.now().toLocalDate();
            var now = board.now().toLocalTime().truncatedTo(ChronoUnit.MINUTES);
            if (board.closed() || now.isBefore(settings.from()) || now.isAfter(settings.until())
                    || (!settings.weekends() && day.getDayOfWeek().getValue() > 5)
                    || settings.holidays().contains(day)) continue;
            String slot = slot(board);
            boolean scheduled = slot != null && !slot.equals(lastSlot.put(po.id(), slot));
            var pending = new ArrayList<String>();
            boolean audible = false;
            var stages = EnumSet.noneOf(ProductionStage.class);
            for (var p : board.processes()) {
                var stage = p.step().stage();
                if ((stage == ProductionStage.YARN_DESPATCHED || stage == ProductionStage.WEAVING_PRODUCTION)
                        && p.completed() == null && p.blockedBy().isEmpty()) {
                    if (scheduled) pending.add(p.step().name());
                    stages.add(stage);
                    audible = scheduled;
                }
            }
            if (settings.flash() && slot != null) highlights.put(po.id(), stages);
            for (var task : board.tasks()) {
                if (task.satisfied() || !task.rule().required()
                        || (task.triggered() == null && task.level() == Level.NORMAL)) continue;
                if (task.rule().deadline().trigger() == Trigger.DELIVERY_DATE && task.level() == Level.NORMAL
                        && task.triggered().isAfter(board.now())) continue;
                String key = po.id() + "/" + task.rule().key() + "/" + task.level() + "/" + task.reason();
                currentAlerts.add(key);
                if (settings.flash() && task.rule().escalation().flash() && task.rule().key().endsWith("_ARTWORK")) {
                    materials.add(po.id());
                }
                boolean event = task.rule().deadline().trigger() != Trigger.PO_CREATED
                        && task.rule().deadline().trigger() != Trigger.DELIVERY_DATE;
                if (!scheduled && (activeAlerts.contains(key) || (!event && task.level() == Level.NORMAL))) continue;
                pending.add(task.rule().name() + " (" + task.level() + ": " + task.reason() + ")");
                audible |= task.rule().escalation().sound();
            }
            for (var process : board.processes()) {
                if (process.level() != Level.OVERDUE) continue;
                String key = po.id() + "/process/" + process.step().name() + "/OVERDUE";
                currentAlerts.add(key);
                if (!scheduled && activeAlerts.contains(key)) continue;
                pending.add(process.step().name() + " (OVERDUE: maximum process time exceeded)");
                audible = true;
            }
            if (board.revision() == 0 && slot != null) {
                if (scheduled) pending.add("Material Status");
                materials.add(po.id());
                audible |= scheduled;
            }
            if (pending.isEmpty()) continue;
            if (settings.popup()) messages.add(po.poNumber() + ": " + String.join(", ", pending));
            sound |= audible && settings.sound();
        }
        activeAlerts = currentAlerts;
        updateButtons();
        if (sound) Toolkit.getDefaultToolkit().beep();
        if (!messages.isEmpty()) {
            var alert = new Alert(Alert.AlertType.INFORMATION);
            alert.setTitle("Production reminders");
            alert.setHeaderText("Pending work - open the PO checklist for details");
            var text = new javafx.scene.control.TextArea(String.join("\n\n", messages));
            text.setWrapText(true);
            text.setEditable(false);
            alert.getDialogPane().setContent(text);
            alert.show();
        }
    }

    private static void updateButtons() {
        if (showing == null) return;
        var stages = highlights.getOrDefault(showing, EnumSet.noneOf(ProductionStage.class));
        style(yarn.get(), stages.contains(ProductionStage.YARN_DESPATCHED));
        style(weaving.get(), stages.contains(ProductionStage.WEAVING_PRODUCTION));
        style(material.get(), materials.contains(showing));
    }

    private static void style(Button button, boolean active) {
        if (button != null) button.setStyle(active ? "-fx-background-color: #ef4444; -fx-text-fill: white;" : "");
    }
}
