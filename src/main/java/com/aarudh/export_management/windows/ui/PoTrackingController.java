package com.aarudh.export_management.windows.ui;

import com.aarudh.export_management.dto.DocumentResponse;
import com.aarudh.export_management.dto.PurchaseOrderResponse;
import com.aarudh.export_management.dto.Workflow.*;
import com.aarudh.export_management.model.enums.PendingReason;
import com.aarudh.export_management.model.enums.PoDocumentStatus;
import com.aarudh.export_management.model.enums.PoDocumentType;
import com.aarudh.export_management.windows.client.PurchaseOrderApiClient;
import com.aarudh.export_management.windows.client.SessionClient;
import com.aarudh.export_management.dto.Access.Permission;
import com.aarudh.export_management.windows.dto.PurchaseOrderRow;
import javafx.beans.property.StringProperty;
import javafx.beans.binding.Bindings;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.util.List;

public class PoTrackingController {

    @FXML
    private TableView<PurchaseOrderRow> poTable;

    @FXML
    private TableColumn<PurchaseOrderRow, String> poNumberColumn;

    @FXML
    private TableColumn<PurchaseOrderRow, String> customerNameColumn;

    @FXML
    private TableColumn<PurchaseOrderRow, LocalDate> deliveryDateColumn;

    @FXML
    private TableColumn<PurchaseOrderRow, String> orderTypeColumn;

    @FXML
    private TableColumn<PurchaseOrderRow, String> allocatedAmountColumn;

    @FXML
    private TableColumn<PurchaseOrderRow, String> statusColumn;

    @FXML
    private TableColumn<PurchaseOrderRow, Void> poSheetColumn;

    @FXML
    private TableColumn<PurchaseOrderRow, Void> designSheetColumn;

    @FXML
    private TableColumn<PurchaseOrderRow, Void> labelArtworkColumn;

    @FXML
    private TableColumn<PurchaseOrderRow, Void> packingMaterialArtworkColumn;

    @FXML
    private TableColumn<PurchaseOrderRow, Void> actionColumn;

    @FXML
    private TableColumn<PurchaseOrderRow, Void> productionColumn;
    @FXML private TableColumn<PurchaseOrderRow, Void> checklistColumn;
    @FXML private Button configurationButton;
    @FXML private Button accessButton;
    @FXML private Label signedInUser;

    @FXML
    private void initialize() {
        var session = SessionClient.current();
        signedInUser.setText(session.username());
        configurationButton.setVisible(session.can(Permission.CONFIGURE_WORKFLOW));
        configurationButton.setManaged(configurationButton.isVisible());
        accessButton.setVisible(session.can(Permission.MANAGE_USERS));
        accessButton.setManaged(accessButton.isVisible());
        poNumberColumn.setCellValueFactory(
                cellData -> cellData.getValue().poNumberProperty());
        customerNameColumn.setCellValueFactory(
                cellData -> new ReadOnlyObjectWrapper<>(cellData.getValue().getCustomerName() == null
                        ? "Unassigned" : cellData.getValue().getCustomerName()));
        deliveryDateColumn.setCellValueFactory(
                cellData -> cellData.getValue().deliveryDateProperty());
        statusColumn.setCellValueFactory(
                cellData -> cellData.getValue().statusProperty());
        orderTypeColumn.setCellValueFactory(
                cellData -> new ReadOnlyObjectWrapper<>(cellData.getValue().getOrderType() == null
                        ? "DOMESTIC" : cellData.getValue().getOrderType().name()));
        allocatedAmountColumn.setCellValueFactory(
                cellData -> new ReadOnlyObjectWrapper<>(cellData.getValue().getAllocatedPurchaseAmount() == null
                        ? "0" : cellData.getValue().getAllocatedPurchaseAmount().toPlainString()));
        poSheetColumn.setCellFactory(
                column -> createDocumentCell(PoDocumentType.PO_SHEET));
        designSheetColumn.setCellFactory(
                column -> createDocumentCell(PoDocumentType.DESIGN_SHEET));
        labelArtworkColumn.setCellFactory(
                column -> createDocumentCell(PoDocumentType.LABEL_ARTWORK));
        packingMaterialArtworkColumn.setCellFactory(
                column -> createDocumentCell(PoDocumentType.PACKING_MATERIAL_ARTWORK));
        actionColumn.setCellFactory(column -> createActionCell("Edit", this::openEditPo));
        productionColumn.setCellFactory(column ->
                createActionCell("Production Status", this::openProduction));
        checklistColumn.setCellFactory(column -> new TableCell<>() {
            private final Button info = new Button();
            {
                info.setTooltip(new Tooltip("View document deadlines, reasons and processes"));
                info.setOnAction(event -> openChecklist(getTableRow().getItem()));
            }

            @Override
            protected void updateItem(Void value, boolean empty) {
                super.updateItem(value, empty);
                PurchaseOrderRow row = getTableRow() == null ? null : getTableRow().getItem();
                if (empty || row == null) {
                    setGraphic(null);
                    return;
                }
                Board board = row.getWorkflow();
                long pending = board.tasks().stream().filter(t -> t.rule().required() && !t.satisfied()).count();
                long overdueProcesses = board.processes().stream().filter(p -> p.level() == Level.OVERDUE).count();
                info.setText("\u24d8  " + (board.closed() ? "Closed" : pending + " docs"
                        + (overdueProcesses == 0 ? "" : " / " + overdueProcesses + " processes overdue")
                        + (board.level() == Level.NORMAL ? "" : " / " + board.level())));
                setGraphic(info);
            }
        });
        poTable.setRowFactory(table -> {
            TableRow<PurchaseOrderRow> row = new TableRow<>();
            row.styleProperty().bind(Bindings.createStringBinding(() -> {
                if (row.isEmpty() || row.getItem() == null) return "";
                Board board = row.getItem().getWorkflow();
                boolean complete = board.tasks().stream().filter(t -> t.rule().required()).allMatch(Task::satisfied)
                        && board.processes().stream().noneMatch(p -> p.level() == Level.OVERDUE);
                boolean flashing = board.notifications().flash() && board.level() == Level.OVERDUE
                        && (board.tasks().stream().anyMatch(t -> t.level() == Level.OVERDUE && t.rule().escalation().flash())
                        || board.processes().stream().anyMatch(p -> p.level() == Level.OVERDUE));
                String color = flashing && MorningReminder.pulse.get() ? "#ff9898"
                        : WorkflowChecklist.color(board.level(), complete, board.closed());
                return "-fx-background-color: " + color + ";";
            }, row.itemProperty(), row.emptyProperty(), MorningReminder.pulse));
            return row;
        });
        poTable.sceneProperty().addListener((observable, before, scene) -> {
            if (scene != null) scene.windowProperty().addListener((property, prior, window) ->
                    MorningReminder.onRefresh(window == null ? null : this::display));
        });
        loadPurchaseOrders();
        poNumberColumn.setSortable(true);
        statusColumn.setSortable(true);
        deliveryDateColumn.setSortable(true);
        enableCopy();
    }

    private TableCell<PurchaseOrderRow, Void> createActionCell(
            String buttonText,
            java.util.function.Consumer<PurchaseOrderRow> action) {
        return new TableCell<>() {
            private final Button button = new Button(buttonText);

            {
                button.setOnAction(event -> {
                    PurchaseOrderRow row = getTableRow().getItem();
                    if (row != null) {
                        action.accept(row);
                    }
                });
            }

            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(empty || getTableRow() == null || getTableRow().getItem() == null
                        ? null : button);
            }
        };
    }

    private void openEditPo(PurchaseOrderRow row) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource(
                    "/com/aarudh/export_management/po/edit-po.fxml"));
            Parent root = loader.load();
            EditPoController controller = loader.getController();
            controller.setPurchaseOrder(row);
            Stage stage = (Stage) poTable.getScene().getWindow();
            stage.setScene(new Scene(root));
            stage.setTitle("Aarudh Export - Edit Purchase Order");
        } catch (IOException | RuntimeException e) {
            showError(e.getMessage());
        }
    }

    private void loadPurchaseOrders() {
        if (!SessionClient.signedIn()) return;
        try {
            PurchaseOrderApiClient apiClient = new PurchaseOrderApiClient();
            display(apiClient.getAllPurchaseOrders());
        } catch (Exception e) {
            showError(e.getMessage());
        }
    }

    private void display(List<PurchaseOrderResponse> purchaseOrders) {
        ObservableList<PurchaseOrderRow> rows = FXCollections.observableArrayList();
        for (PurchaseOrderResponse po : purchaseOrders) {
            rows.add(new PurchaseOrderRow(po.id(), po.customerId(), po.customerName(),
                    po.poNumber(), po.deliveryDate(), po.status().toString(), po.documents(),
                    po.orderType(), po.allocatedPurchaseAmount(), po.workflow()));
        }
        poTable.getItems().setAll(rows);
        if (!poTable.getSortOrder().isEmpty()) poTable.sort();
    }

    @FXML
    private void openAccess() {
        new AccessManagement().show(poTable.getScene().getWindow());
    }

    @FXML
    private void signOut() {
        MorningReminder.stop();
        SessionClient.current().logout();
    }

    @FXML
    private void openConfiguration() {
        new WorkflowConfiguration().show(poTable.getScene().getWindow());
        loadPurchaseOrders();
    }

    private void openChecklist(PurchaseOrderRow row) {
        if (row == null) return;
        new WorkflowChecklist().show(poTable.getScene().getWindow(), row.getPoId(), row.getPoNumber(), row.getWorkflow());
        loadPurchaseOrders();
    }

    private void openProduction(PurchaseOrderRow row) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource(
                    "/com/aarudh/export_management/po/production.fxml"));
            Parent root = loader.load();
            ProductionController controller = loader.getController();
            controller.setPurchaseOrder(row);
            Stage stage = (Stage) poTable.getScene().getWindow();
            stage.setScene(new Scene(root));
            stage.setTitle("Aarudh Export - Production Status");
        } catch (IOException | RuntimeException e) {
            showError(e.getMessage());
        }
    }

    private void showError(String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("Purchase order error");
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }

    private TableCell<PurchaseOrderRow, Void> createDocumentCell(
            PoDocumentType documentType) {

        return new TableCell<>() {

            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);

                if (empty || getTableRow() == null ||
                        getTableRow().getItem() == null) {

                    setGraphic(null);
                    setText(null);
                    return;
                }

                PurchaseOrderRow row = getTableRow().getItem();

                DocumentResponse document = row.getDocuments().stream()
                        .filter(doc -> doc.documentType() == documentType)
                        .findFirst()
                        .orElse(null);

                if (document == null) {
                    setText("Pending");
                } else if (document.status() == PoDocumentStatus.UPLOADED) {
                    Button openButton = new Button("✓ Open");
                    openButton.setOnAction(event -> {
                        try {
                            new PurchaseOrderApiClient().openDocument(row.getPoId(), documentType, document.fileName());
                        } catch (Exception e) {
                            showError(e.getMessage());
                        }
                    });
                    setText(null);
                    setGraphic(openButton);
                    return;
                } else if (document.status() == PoDocumentStatus.PENDING) {
                    setText(formatPendingReason(document.pendingReason()));
                } else {
                    setText("Pending");
                }

                setGraphic(null);
            }
        };
    }

    private String formatPendingReason(PendingReason reason) {

        if (reason == null) {
            return "Pending";
        }

        return switch (reason) {
            case CUSTOMER_NOT_ISSUED ->
                    "Customer Not Issued";

            case DESIGNER_NOT_ISSUED ->
                    "Designer Not Issued";

            case CUSTOMER_NOT_YET_APPROVED ->
                    "Customer Not Yet Approved";
        };
    }

    @FXML
    private void openNewPo() throws Exception {
        FXMLLoader loader = new FXMLLoader(
                getClass().getResource("/com/aarudh/export_management/po/new-po.fxml"));
        Parent root = loader.load();
        Stage stage = (Stage) poTable.getScene().getWindow();
        stage.setScene(new Scene(root));
        stage.setTitle("Aarudh Export - Create PO");
    }

    @FXML
    private void openCustomers() throws IOException {
        FXMLLoader loader = new FXMLLoader(getClass().getResource(
                "/com/aarudh/export_management/po/customer-management.fxml"));
        Parent root = loader.load();
        Stage stage = (Stage) poTable.getScene().getWindow();
        stage.setScene(new Scene(root));
        stage.setTitle("Aarudh Export - Customers");
    }

    private void enableCopy() {
        poTable.getSelectionModel().setCellSelectionEnabled(true);
        poTable.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.isControlDown() && event.getCode() == KeyCode.C) {
                TablePosition<?, ?> position = poTable.getFocusModel().getFocusedCell();
                if (position == null) {
                    return;
                }
                TableColumn<?, ?> column = position.getTableColumn();
                if (column == null) {
                    return;
                }
                Object value = column.getCellObservableValue(position.getRow());
                if (value == null) {
                    return;
                }
                String text;
                if (value instanceof StringProperty stringProperty) {
                    text = stringProperty.get();
                } else {
                    text = value.toString();
                }
                ClipboardContent content = new ClipboardContent();
                content.putString(text);
                Clipboard.getSystemClipboard().setContent(content);
                event.consume();
            }
        });
    }
}