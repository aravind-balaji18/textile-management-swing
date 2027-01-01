package com.aarudh.export_management.windows.ui;

import com.aarudh.export_management.dto.CustomerResponse;
import com.aarudh.export_management.windows.client.PurchaseOrderApiClient;
import com.aarudh.export_management.windows.client.SessionClient;
import com.aarudh.export_management.dto.Access.Permission;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.stage.Stage;

import java.io.IOException;
import java.util.List;

public class CustomerManagementController {
    @FXML private Button addButton;
    @FXML private Button editButton;
    @FXML private TableView<CustomerResponse> customerTable;
    @FXML private TableColumn<CustomerResponse, String> nameColumn;
    @FXML private TableColumn<CustomerResponse, String> emailColumn;
    @FXML private TableColumn<CustomerResponse, String> phoneColumn;
    @FXML private TableColumn<CustomerResponse, String> gstColumn;

    @FXML
    private void initialize() {
        addButton.setDisable(!SessionClient.current().can(Permission.CREATE_CUSTOMER));
        editButton.setDisable(!SessionClient.current().can(Permission.EDIT_CUSTOMER));
        nameColumn.setCellValueFactory(cell -> value(cell.getValue().name()));
        emailColumn.setCellValueFactory(cell -> value(cell.getValue().email()));
        phoneColumn.setCellValueFactory(cell -> value(cell.getValue().phone()));
        gstColumn.setCellValueFactory(cell -> value(cell.getValue().gstNumber()));
        reload();
    }

    @FXML
    private void addCustomer() {
        CustomerFormDialog.show(customerTable.getScene().getWindow(), null)
                .ifPresent(ignored -> reload());
    }

    @FXML
    private void editCustomer() {
        CustomerResponse selected = customerTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            showError("Select a customer to edit.");
            return;
        }
        CustomerFormDialog.show(customerTable.getScene().getWindow(), selected)
                .ifPresent(ignored -> reload());
    }

    @FXML
    private void backToTracking() {
        try {
            Parent root = FXMLLoader.load(getClass().getResource(
                    "/com/aarudh/export_management/po/po-tracking.fxml"));
            Stage stage = (Stage) customerTable.getScene().getWindow();
            stage.setScene(new Scene(root));
            stage.setTitle("Aarudh Export - PO Tracking");
        } catch (IOException e) {
            showError(e.getMessage());
        }
    }

    private void reload() {
        try {
            List<CustomerResponse> customers = new PurchaseOrderApiClient().getCustomers();
            customerTable.getItems().setAll(customers);
        } catch (Exception e) {
            showError(e.getMessage());
        }
    }

    private ReadOnlyStringWrapper value(String value) {
        return new ReadOnlyStringWrapper(value == null ? "" : value);
    }

    private void showError(String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("Customer operation failed");
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }
}
