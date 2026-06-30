package com.aurorabank.ui.views;

import com.aurorabank.ui.client.ApiRecords.Account;
import com.aurorabank.ui.client.ApiRecords.Customer;
import com.aurorabank.ui.client.CoreBankApiClient;
import com.aurorabank.ui.layout.MainLayout;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.theme.lumo.LumoUtility;

import java.util.List;

@Route(value = "customers", layout = MainLayout.class)
@PageTitle("Customers | Aurora Bank")
public class CustomerListView extends VerticalLayout {

    public CustomerListView(CoreBankApiClient api) {
        addClassName(LumoUtility.Padding.LARGE);
        add(new H2("Customers"));

        List<Customer> customers;
        try {
            customers = api.listCustomers();
        } catch (Exception e) {
            customers = List.of();
        }

        Grid<Customer> grid = new Grid<>(Customer.class, false);
        grid.addColumn(Customer::id).setHeader("ID").setWidth("80px").setFlexGrow(0);
        grid.addColumn(Customer::fullName).setHeader("Full Name").setAutoWidth(true);
        grid.addColumn(Customer::email).setHeader("Email").setAutoWidth(true);
        grid.addColumn(Customer::status).setHeader("Status").setWidth("110px").setFlexGrow(0);
        grid.setItems(customers);
        grid.setWidthFull();

        add(grid);

        // Accounts sub-panel — shown when a customer row is selected
        VerticalLayout accountsPanel = new VerticalLayout();
        accountsPanel.setVisible(false);
        accountsPanel.setWidthFull();
        accountsPanel.addClassName(LumoUtility.Padding.NONE);
        H3 accountsTitle = new H3("Accounts");

        Grid<Account> accountGrid = new Grid<>(Account.class, false);
        accountGrid.addColumn(Account::accountNumber).setHeader("Account Number").setAutoWidth(true);
        accountGrid.addColumn(Account::accountType).setHeader("Type").setWidth("110px").setFlexGrow(0);
        accountGrid.addColumn(Account::currency).setHeader("Currency").setWidth("90px").setFlexGrow(0);
        accountGrid.addColumn(Account::balance).setHeader("Balance").setAutoWidth(true);
        accountGrid.addColumn(Account::status).setHeader("Status").setWidth("100px").setFlexGrow(0);
        accountGrid.setWidthFull();

        accountsPanel.add(accountsTitle, accountGrid);
        add(accountsPanel);

        grid.addSelectionListener(event -> event.getFirstSelectedItem().ifPresentOrElse(c -> {
            try {
                List<Account> accounts = api.listAccountsForCustomer(c.id());
                accountGrid.setItems(accounts != null ? accounts : List.of());
            } catch (Exception e) {
                accountGrid.setItems(List.of());
            }
            accountsTitle.setText("Accounts for " + c.fullName());
            accountsPanel.setVisible(true);
        }, () -> accountsPanel.setVisible(false)));
    }
}
