package com.aarudh.export_management.windows.ui;

import com.aarudh.export_management.dto.CustomerResponse;
import com.aarudh.export_management.dto.Workflow.TemplateName;
import com.aarudh.export_management.dto.Access.Permission;
import com.aarudh.export_management.windows.client.SessionClient;
import com.aarudh.export_management.windows.client.PurchaseOrderApiClient;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.DatePicker;
import javafx.scene.control.TextField;
import javafx.scene.control.ComboBox;
import javafx.stage.Stage;
import javafx.util.StringConverter;
import com.aarudh.export_management.model.enums.OrderType;

import java.math.BigDecimal;
import java.util.UUID;

public class NewPoController {

    @FXML
    private TextField poNumberField;

    @FXML
    private DatePicker deliveryDatePicker;

    @FXML
    private ComboBox<CustomerResponse> customerComboBox;

    @FXML
    private ComboBox<OrderType> orderTypeComboBox;

    @FXML private ComboBox<String> workflowTemplate;
    @FXML private Button newCustomerButton;

    @FXML
    private TextField allocatedAmountField;

    private final PurchaseOrderApiClient apiClient =
            new PurchaseOrderApiClient();

    @FXML
    private void initialize() {
        newCustomerButton.setDisable(!SessionClient.current().can(Permission.CREATE_CUSTOMER));
        orderTypeComboBox.getItems().setAll(OrderType.values());
        orderTypeComboBox.setValue(OrderType.DOMESTIC);
        try {
            var templates = apiClient.templateNames();
            orderTypeComboBox.valueProperty().addListener((property, prior, type) -> {
                workflowTemplate.getItems().setAll(templates.stream()
                        .filter(c -> c.type() == type).map(TemplateName::name).toList());
                workflowTemplate.setValue("Standard");
            });
            workflowTemplate.getItems().setAll(templates.stream()
                    .filter(c -> c.type() == orderTypeComboBox.getValue()).map(TemplateName::name).toList());
            workflowTemplate.setValue("Standard");
        } catch (Exception e) {
            showError("Cannot load workflow templates. " + e.getMessage());
        }
        allocatedAmountField.setText("0");
        customerComboBox.setConverter(new StringConverter<>() {
            @Override
            public String toString(CustomerResponse customer) {
                if (customer == null) return "";
                String contacts = java.util.stream.Stream.of(customer.email(), customer.phone())
                        .filter(value -> value != null && !value.isBlank())
                        .collect(java.util.stream.Collectors.joining(" / "));
                return customer.name() + (contacts.isEmpty() ? "" : " — " + contacts);
            }

            @Override
            public CustomerResponse fromString(String value) {
                return customerComboBox.getItems().stream()
                        .filter(customer -> customer.name().equals(value))
                        .findFirst().orElse(null);
            }
        });
        reloadCustomers(null);
    }

    @FXML
    private void cancel() throws Exception {

        FXMLLoader loader = new FXMLLoader(
                getClass().getResource("/com/aarudh/export_management/po/po-tracking.fxml"));
        Parent root = loader.load();
        Stage stage = (Stage) poNumberField.getScene().getWindow();
        stage.setScene(new Scene(root));
        stage.setTitle("Aarudh Export - PO Tracking");
    }

    @FXML
    private void createPo() {
        String poNumber = poNumberField.getText().trim();
        var deliveryDate = deliveryDatePicker.getValue();
        if (poNumber.isEmpty() || deliveryDate == null || workflowTemplate.getValue() == null) {
            showError("PO number, delivery date and workflow template are required.");
            return;
        }
        CustomerResponse customer = customerComboBox.getValue();
        if (customer == null) {
            showError("Select a customer or create a new one before creating the PO.");
            return;
        }
        try {
            apiClient.createPurchaseOrder(customer.id(), poNumber,
                    deliveryDate.toString(),
                    orderTypeComboBox.getValue(),
                    new BigDecimal(allocatedAmountField.getText().trim()), workflowTemplate.getValue());

            Alert alert = new Alert(Alert.AlertType.INFORMATION);
            alert.setTitle("PO: "+ poNumber +"is created.");
            alert.setHeaderText(null);
            alert.setContentText("Purchase Order created successfully.");
            alert.showAndWait();
            showPoTrackingScreen();
        } catch (Exception e) {
            showError(e.getMessage());
        }
    }

    @FXML
    private void addCustomer() {
        CustomerFormDialog.show(customerComboBox.getScene().getWindow(), null)
                .ifPresent(customer -> reloadCustomers(customer.id()));
    }

    private void reloadCustomers(UUID selectedCustomerId) {
        try {
            var customers = apiClient.getCustomers();
            customerComboBox.getItems().setAll(customers);
            if (selectedCustomerId != null) {
                customers.stream().filter(customer -> customer.id().equals(selectedCustomerId))
                        .findFirst().ifPresent(customerComboBox::setValue);
            }
        } catch (Exception e) {
            showError("Unable to load customers. " + e.getMessage());
        }
    }

    private void showError(String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("Unable to create PO");
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }

    private void showPoTrackingScreen() throws Exception {
        FXMLLoader loader = new FXMLLoader(
                getClass().getResource("/com/aarudh/export_management/po/po-tracking.fxml"));
        Parent root = loader.load();
        Stage stage = (Stage) poNumberField.getScene().getWindow();
        stage.setScene(new Scene(root));
        stage.setTitle("Aarudh Export - PO Tracking");
    }
}