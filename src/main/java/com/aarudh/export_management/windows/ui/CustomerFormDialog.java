package com.aarudh.export_management.windows.ui;

import com.aarudh.export_management.dto.CreateCustomerRequest;
import com.aarudh.export_management.dto.CustomerResponse;
import com.aarudh.export_management.dto.UpdateCustomerRequest;
import com.aarudh.export_management.windows.client.PurchaseOrderApiClient;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.stage.Window;

import java.util.Optional;

public final class CustomerFormDialog {
    private CustomerFormDialog() {
    }

    public static Optional<CustomerResponse> show(Window owner, CustomerResponse existing) {
        Dialog<CustomerResponse> dialog = new Dialog<>();
        dialog.setTitle(existing == null ? "Add Customer" : "Edit Customer");
        if (owner != null) {
            dialog.initOwner(owner);
        }

        ButtonType save = new ButtonType("Save", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().setAll(save, ButtonType.CANCEL);

        TextField name = new TextField(existing == null ? "" : existing.name());
        TextField email = new TextField(existing == null ? "" : text(existing.email()));
        TextField phone = new TextField(existing == null ? "" : text(existing.phone()));
        TextArea officeAddress = textArea(existing == null ? null : existing.officeAddress());
        TextArea shippingAddress = textArea(existing == null ? null : existing.shippingAddress());
        TextField gstNumber = new TextField(existing == null ? "" : text(existing.gstNumber()));

        GridPane form = new GridPane();
        form.setHgap(12);
        form.setVgap(10);
        form.setPadding(new Insets(12));
        ColumnConstraints labelColumn = new ColumnConstraints();
        labelColumn.setMinWidth(160);
        labelColumn.setPrefWidth(160);
        ColumnConstraints valueColumn = new ColumnConstraints();
        valueColumn.setMinWidth(380);
        valueColumn.setHgrow(Priority.ALWAYS);
        form.getColumnConstraints().setAll(labelColumn, valueColumn);
        form.addRow(0, new Label("Customer name *"), name);
        form.addRow(1, new Label("Email"), email);
        form.addRow(2, new Label("Phone"), phone);
        form.addRow(3, new Label("Office address"), officeAddress);
        form.addRow(4, new Label("Shipping address"), shippingAddress);
        form.addRow(5, new Label("GST number"), gstNumber);
        form.add(new Label("Email or phone is required."), 1, 6);
        dialog.getDialogPane().setContent(form);
        dialog.getDialogPane().setPrefWidth(680);

        CustomerResponse[] savedCustomer = new CustomerResponse[1];
        dialog.setResultConverter(button -> button == save ? savedCustomer[0] : null);
        Node saveButton = dialog.getDialogPane().lookupButton(save);
        saveButton.addEventFilter(ActionEvent.ACTION, event -> {
            if (name.getText().isBlank()) {
                event.consume();
                showError(owner, "Customer name is required.");
                return;
            }
            if (email.getText().isBlank() && phone.getText().isBlank()) {
                event.consume();
                showError(owner, "Provide an email address or phone number.");
                return;
            }
            try {
                if (existing == null) {
                    savedCustomer[0] = new PurchaseOrderApiClient().createCustomer(
                            new CreateCustomerRequest(name.getText().trim(), blankToNull(email.getText()),
                                    blankToNull(phone.getText()), blankToNull(officeAddress.getText()),
                                    blankToNull(shippingAddress.getText()), blankToNull(gstNumber.getText())));
                } else {
                    savedCustomer[0] = new PurchaseOrderApiClient().updateCustomer(existing.id(),
                            new UpdateCustomerRequest(name.getText().trim(), blankToNull(email.getText()),
                                    blankToNull(phone.getText()), blankToNull(officeAddress.getText()),
                                    blankToNull(shippingAddress.getText()), blankToNull(gstNumber.getText())));
                }
            } catch (Exception e) {
                event.consume();
                showError(owner, e.getMessage());
            }
        });

        return dialog.showAndWait();
    }

    private static TextArea textArea(String value) {
        TextArea textArea = new TextArea(text(value));
        textArea.setPrefRowCount(3);
        textArea.setWrapText(true);
        return textArea;
    }

    private static String text(String value) {
        return value == null ? "" : value;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static void showError(Window owner, String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        if (owner != null) {
            alert.initOwner(owner);
        }
        alert.setTitle("Customer could not be saved");
        alert.setHeaderText(null);
        alert.setContentText(message == null || message.isBlank() ? "The request failed." : message);
        alert.showAndWait();
    }
}
