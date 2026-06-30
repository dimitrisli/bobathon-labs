package com.aurorabank.ui.client;

import com.aurorabank.ui.client.ApiRecords.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;

@Component
public class CoreBankApiClient {

    private final RestClient rest;

    public CoreBankApiClient(
            @Value("${aurora.api.base-url}") String baseUrl,
            @Value("${aurora.api.username}") String username,
            @Value("${aurora.api.password}") String password
    ) {
        String basicAuth = HttpHeaders.encodeBasicAuth(username, password, StandardCharsets.UTF_8);
        this.rest = RestClient.builder()
                .baseUrl(baseUrl)
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Basic " + basicAuth)
                .build();
    }

    // ---- Customers ---------------------------------------------------------

    public List<Customer> listCustomers() {
        return rest.get()
                .uri("/api/customers")
                .retrieve()
                .body(new ParameterizedTypeReference<>() {});
    }

    public Customer getCustomer(Long id) {
        return rest.get()
                .uri("/api/customers/{id}", id)
                .retrieve()
                .body(Customer.class);
    }

    public Customer createCustomer(String fullName, String email) {
        Customer req = new Customer(null, fullName, email, "ACTIVE");
        return rest.post()
                .uri("/api/customers")
                .body(req)
                .retrieve()
                .body(Customer.class);
    }

    // ---- Accounts ----------------------------------------------------------

    public List<Account> listAccountsForCustomer(Long customerId) {
        return rest.get()
                .uri("/api/accounts/customer/{customerId}", customerId)
                .retrieve()
                .body(new ParameterizedTypeReference<>() {});
    }

    public Account openAccount(Long customerId, String type, String currency) {
        return rest.post()
                .uri(u -> u.path("/api/accounts")
                        .queryParam("customerId", customerId)
                        .queryParam("type", type)
                        .queryParam("currency", currency)
                        .build())
                .retrieve()
                .body(Account.class);
    }

    // ---- Transfers ---------------------------------------------------------

    public List<Transfer> listTransfers() {
        return rest.get()
                .uri("/api/transfers")
                .retrieve()
                .body(new ParameterizedTypeReference<>() {});
    }

    public Transfer postTransfer(Long fromAccountId, Long toAccountId, BigDecimal amount, String memo) {
        TransferRequest req = new TransferRequest(fromAccountId, toAccountId, amount, memo);
        return rest.post()
                .uri("/api/transfers")
                .body(req)
                .retrieve()
                .body(Transfer.class);
    }
}
