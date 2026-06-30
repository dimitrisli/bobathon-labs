# Aurora Bank UI

A Vaadin 24 / Spring Boot 3.3 dashboard that consumes the AuroraBank Core Banking REST API.

## Prerequisites

- Java 21+
- The Core Banking backend running on **port 8090**
  (see `../README.md` → Part 1 for startup instructions)

## Build

```bash
JAVA_HOME=$(/usr/libexec/java_home -v 21) ./mvnw -q -DskipTests package
```

## Run (development mode)

```bash
JAVA_HOME=$(/usr/libexec/java_home -v 21) ./mvnw spring-boot:run
```

The dashboard is served at **http://localhost:8080**.

## Configuration

All settings are in `src/main/resources/application.properties`:

| Property | Default | Description |
|---|---|---|
| `server.port` | `8080` | Port the UI server listens on |
| `aurora.api.base-url` | `http://localhost:8090` | Base URL of the Core Banking REST API |
| `aurora.api.username` | `apiuser` | HTTP Basic username for POST endpoints |
| `aurora.api.password` | `secret` | HTTP Basic password for POST endpoints |

## Views

| View | Route | Description |
|---|---|---|
| Dashboard | `/` or `/dashboard` | KPI cards: customers, balances, transfers |
| Customers | `/customers` | Customer grid; click a row to see accounts |
| New Transfer | `/transfers` | Fund transfer form between accounts |

## Production build

```bash
JAVA_HOME=$(/usr/libexec/java_home -v 21) ./mvnw -Pproduction package
java -jar target/aurora-bank-ui-1.0.0.jar
```
