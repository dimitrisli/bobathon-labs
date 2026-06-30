package com.aurorabank.ui.views;

import com.aurorabank.ui.client.ApiRecords.Account;
import com.aurorabank.ui.client.ApiRecords.Customer;
import com.aurorabank.ui.client.ApiRecords.Transfer;
import com.aurorabank.ui.client.CoreBankApiClient;
import com.aurorabank.ui.layout.MainLayout;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.BigDecimalField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.theme.lumo.LumoUtility;

import java.math.BigDecimal;
import java.util.List;

@Route(value = "transfers", layout = MainLayout.class)
@PageTitle("New Transfer | Aurora Bank")
public class TransferFormView extends VerticalLayout {

    private final CoreBankApiClient api;

    private final ComboBox<Customer> fromCustomer = new ComboBox<>("From Customer");
    private final ComboBox<Account> fromAccount = new ComboBox<>("From Account");
    private final ComboBox<Customer> toCustomer = new ComboBox<>("To Customer");
    private final ComboBox<Account> toAccount = new ComboBox<>("To Account");
    private final BigDecimalField amount = new BigDecimalField("Amount (€)");
    private final TextField memo = new TextField("Memo");

    public TransferFormView(CoreBankApiClient api) {
        this.api = api;
        addClassName(LumoUtility.Padding.LARGE);
        add(new H2("New Transfer"));

        List<Customer> customers;
        try {
            customers = api.listCustomers();
        } catch (Exception e) {
            customers = List.of();
        }

        // From side
        fromCustomer.setItems(customers);
        fromCustomer.setItemLabelGenerator(Customer::fullName);
        fromCustomer.setWidthFull();
        fromAccount.setWidthFull();
        fromAccount.setItemLabelGenerator(a -> a.accountNumber() + " (" + a.accountType() + " · " + a.currency() + ")");
        fromCustomer.addValueChangeListener(e -> {
            fromAccount.clear();
            if (e.getValue() != null) {
                fromAccount.setItems(safeAccounts(e.getValue().id()));
            } else {
                fromAccount.setItems(List.of());
            }
        });

        // To side
        toCustomer.setItems(customers);
        toCustomer.setItemLabelGenerator(Customer::fullName);
        toCustomer.setWidthFull();
        toAccount.setWidthFull();
        toAccount.setItemLabelGenerator(a -> a.accountNumber() + " (" + a.accountType() + " · " + a.currency() + ")");
        toCustomer.addValueChangeListener(e -> {
            toAccount.clear();
            if (e.getValue() != null) {
                toAccount.setItems(safeAccounts(e.getValue().id()));
            } else {
                toAccount.setItems(List.of());
            }
        });

        FormLayout form = new FormLayout();
        form.setWidthFull();
        form.setResponsiveSteps(
                new FormLayout.ResponsiveStep("0", 1),
                new FormLayout.ResponsiveStep("600px", 2)
        );

        H3 fromTitle = new H3("Source");
        fromTitle.addClassName(LumoUtility.Margin.Bottom.NONE);
        H3 toTitle = new H3("Destination");
        toTitle.addClassName(LumoUtility.Margin.Bottom.NONE);

        form.add(fromTitle, toTitle);
        form.add(fromCustomer, toCustomer);
        form.add(fromAccount, toAccount);

        amount.setWidthFull();
        memo.setWidthFull();
        form.add(amount, memo);

        Button submit = new Button("Submit Transfer");
        submit.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        submit.addClickListener(e -> submitTransfer());

        add(form, new HorizontalLayout(submit));
    }

    private void submitTransfer() {
        Account from = fromAccount.getValue();
        Account to = toAccount.getValue();
        BigDecimal amt = amount.getValue();

        if (from == null || to == null || amt == null || amt.compareTo(BigDecimal.ZERO) <= 0) {
            showError("Please fill in all fields with a positive amount.");
            return;
        }

        try {
            Transfer result = api.postTransfer(from.id(), to.id(), amt, memo.getValue());
            showSuccess("Transfer posted: " + result.reference());
            fromCustomer.clear();
            fromAccount.clear();
            toCustomer.clear();
            toAccount.clear();
            amount.clear();
            memo.clear();
        } catch (Exception e) {
            showError("Transfer failed: " + e.getMessage());
        }
    }

    private List<Account> safeAccounts(Long customerId) {
        try {
            List<Account> list = api.listAccountsForCustomer(customerId);
            return list != null ? list : List.of();
        } catch (Exception e) {
            return List.of();
        }
    }

    private void showSuccess(String msg) {
        Notification n = Notification.show(msg, 4000, Notification.Position.MIDDLE);
        n.addThemeVariants(NotificationVariant.LUMO_SUCCESS);
    }

    private void showError(String msg) {
        Notification n = Notification.show(msg, 4000, Notification.Position.MIDDLE);
        n.addThemeVariants(NotificationVariant.LUMO_ERROR);
    }
}
