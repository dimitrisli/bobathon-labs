package com.aurorabank.ui.views;

import com.aurorabank.ui.client.ApiRecords.Account;
import com.aurorabank.ui.client.ApiRecords.Customer;
import com.aurorabank.ui.client.ApiRecords.Transfer;
import com.aurorabank.ui.client.CoreBankApiClient;
import com.aurorabank.ui.layout.MainLayout;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouteAlias;
import com.vaadin.flow.theme.lumo.LumoUtility;

import java.math.BigDecimal;
import java.util.List;

@Route(value = "dashboard", layout = MainLayout.class)
@RouteAlias(value = "", layout = MainLayout.class)
@PageTitle("Dashboard | Aurora Bank")
public class DashboardView extends VerticalLayout {

    public DashboardView(CoreBankApiClient api) {
        addClassName(LumoUtility.Padding.LARGE);

        add(new H2("KPI Dashboard"));

        List<Customer> customers = safeList(api::listCustomers);
        List<Transfer> transfers = safeList(api::listTransfers);

        long activeCustomers = customers.stream()
                .filter(c -> "ACTIVE".equalsIgnoreCase(c.status()))
                .count();

        BigDecimal totalTransferred = transfers.stream()
                .filter(t -> t.amount() != null)
                .map(Transfer::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        long postedTransfers = transfers.stream()
                .filter(t -> "POSTED".equalsIgnoreCase(t.status()))
                .count();

        // Collect all account balances across all customers
        BigDecimal totalBalance = BigDecimal.ZERO;
        for (Customer c : customers) {
            List<Account> accounts = safeList(() -> api.listAccountsForCustomer(c.id()));
            for (Account a : accounts) {
                if (a.balance() != null) {
                    totalBalance = totalBalance.add(a.balance());
                }
            }
        }

        HorizontalLayout kpiRow = new HorizontalLayout(
                kpiCard("Customers", String.valueOf(customers.size()), "Total registered"),
                kpiCard("Active Customers", String.valueOf(activeCustomers), "Status = ACTIVE"),
                kpiCard("Total Deposits", "€ " + totalBalance.setScale(2, java.math.RoundingMode.HALF_UP), "Sum of all balances"),
                kpiCard("Transfers Posted", String.valueOf(postedTransfers), "Total volume: € " + totalTransferred.setScale(2, java.math.RoundingMode.HALF_UP))
        );
        kpiRow.setWidthFull();
        kpiRow.setFlexGrow(1, kpiRow.getChildren().toArray(com.vaadin.flow.component.Component[]::new));

        add(kpiRow);
    }

    private Div kpiCard(String title, String value, String subtitle) {
        Div card = new Div();
        card.addClassNames(
                LumoUtility.Background.BASE,
                LumoUtility.BorderRadius.LARGE,
                LumoUtility.Padding.LARGE,
                LumoUtility.BoxShadow.SMALL
        );
        card.getStyle().set("flex", "1").set("min-width", "160px");

        H3 titleEl = new H3(title);
        titleEl.addClassNames(LumoUtility.FontSize.SMALL, LumoUtility.TextColor.SECONDARY, LumoUtility.Margin.NONE);

        Span valueEl = new Span(value);
        valueEl.addClassNames(LumoUtility.FontSize.XXXLARGE, LumoUtility.FontWeight.BOLD);

        Paragraph subtitleEl = new Paragraph(subtitle);
        subtitleEl.addClassNames(LumoUtility.FontSize.XSMALL, LumoUtility.TextColor.SECONDARY, LumoUtility.Margin.NONE);

        card.add(titleEl, valueEl, subtitleEl);
        return card;
    }

    @FunctionalInterface
    private interface ApiCall<T> {
        T call() throws Exception;
    }

    private <T> List<T> safeList(ApiCall<List<T>> call) {
        try {
            List<T> result = call.call();
            return result != null ? result : List.of();
        } catch (Exception e) {
            return List.of();
        }
    }
}
