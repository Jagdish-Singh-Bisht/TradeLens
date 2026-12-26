# TradeLens - Trading Journal & Performance Analytics

TradeLens rebuilds completed trades from broker executions and helps you review your performance, strategies and trading plans across your accounts.

## The Problem

A profit/loss figure tells you what happened to your money, but not how well you traded. Trading history can also be spread across several accounts, making it difficult to understand which strategies work, whether you followed your plan, and what the price did after you exited.

## The Solution

TradeLens imports your executions from CSV files and reconstructs completed trades using FIFO (First In, First Out).

You can add your strategy, planned entry, target and stop-loss to a completed trade and compare them with what actually happened. You can also analyze performance for one account or all of them together.

With market candle data, you can also see how the price moved during and after a trade.

> **Note:** CSV import supports TradeLens's own format and the Zerodha tradebook format. Zerodha support has not yet been verified with a real export.

## How It Works

1. **Import:** Select a broker account and upload a CSV file. Each symbol must already exist in TradeLens.
2. **Validate:** Invalid rows are rejected and reported, while valid rows are processed. Duplicates are skipped within each account, using the trade ID for Zerodha files and the order ID for TradeLens files.
3. **Reconstruct:** For each account and instrument, SELL executions are matched against the earliest open BUY quantity (FIFO). Each SELL execution creates one trade, and unsold quantity stays open. The earlier BUY must already be imported, or be included in the new file, for the same broker account. If a SELL exceeds the open BUY quantity, the whole import is cancelled.
4. **Update history:** Importing older executions recalculates the affected trades.
5. **Journal:** Add your strategy, price levels and reasons to a completed trade.
6. **Analyze:** Review performance, strategy results and, where candle data exists, price movement.

> In TradeLens CSV files, only one execution per order ID is imported. Additional partial fills with the same order ID are skipped.

## Features

### Implemented Features

- **CSV Import:** Import Zerodha tradebook or TradeLens CSV files.
- **FIFO Reconstruction:** Build completed trades and recalculate them when older executions are imported.
- **Multiple Accounts:** Review each account separately or all together.
- **Trade Journal:** Record strategy, price levels, confidence and reasons for completed trades.
- **Planned vs Actual:** Compare entry, target and stop-loss with the result.
- **Performance Analytics:** Track P&L, win rate, profit factor, expectancy, drawdown, recovery factor and win/loss streaks.
- **Strategy Analysis:** Compare results across strategies.
- **Behaviour Counts:** See early exits, late entries, stop-loss hits and target hits.
- **Market Context:** View candlestick charts, MFE (Maximum Favorable Excursion), MAE (Maximum Adverse Excursion) and post-exit movement.
- **Authentication:** Session login, CSRF protection and user roles.

### Limitations

- Only long trades are supported.
- P&L excludes brokerage, taxes and other trading charges.
- Each SELL execution counts as a separate trade, which affects trade counts, win rate, expectancy and win/loss streaks.
- "Early exit" means any exit below target, including stop-loss exits.
- TradeLens CSV files keep only one execution per order ID.
- Zerodha import has not been verified with a real export.
- Instruments must be added to the database manually.
- Market context needs candle data, which only an admin can upload.

### Future Scope

- Support for more broker formats.
- Short-trade support.
- Instrument-wise performance analysis.
- Brokerage and tax calculations.

## Tech Stack

| Layer | Technology |
|---|---|
| Backend | Java 21, Spring Boot 4, REST APIs |
| Security | Spring Security |
| Data Access | Spring Data JPA, Hibernate |
| Database | PostgreSQL |
| Frontend | React 19, JavaScript, Vite |
| Charts | Recharts, Lightweight Charts |
| Build Tools | Maven (backend), Vite (frontend) |

## Project Structure

```text
TradeLens/
├── src/
│   ├── main/
│   │   ├── java/com/example/tradelens/
│   │   │   ├── controller/
│   │   │   ├── csv/
│   │   │   ├── dto/
│   │   │   ├── entity/
│   │   │   ├── exception/
│   │   │   ├── repository/
│   │   │   ├── security/
│   │   │   └── service/
│   │   └── resources/application.properties
│   └── test/
├── frontend/
│   └── src/
│       ├── components/
│       ├── context/
│       ├── App.jsx
│       └── main.jsx
├── pom.xml
├── mvnw
└── mvnw.cmd
```

## Run Locally

### Prerequisites

- Git
- JDK 21
- PostgreSQL
- Node.js 20.19+ (20.x), 22.12+ (22.x) or 24+, with npm

Maven does not need to be installed separately. The included Maven Wrapper downloads the required Maven version.

### 1. Clone the Repository

```bash
git clone https://github.com/Jagdish-Singh-Bisht/TradeLens.git
cd TradeLens
```

### 2. Create the Database

Create a PostgreSQL database named `tradelens` using `psql` or pgAdmin:

```sql
CREATE DATABASE tradelens;
```

The backend connects to PostgreSQL at `localhost:5432`. Tables are created or updated automatically when the application starts.

### 3. Start the Backend

Set your PostgreSQL credentials before starting the application.

**Windows PowerShell:**

```powershell
$env:DB_USERNAME="your_username"
$env:DB_PASSWORD="your_password"
.\mvnw.cmd spring-boot:run
```

**Linux/macOS:**

```bash
export DB_USERNAME="your_username"
export DB_PASSWORD="your_password"
sh mvnw spring-boot:run
```

The backend runs on:

```text
http://localhost:8080
```

### 4. Start the Frontend

Open a second terminal from the project folder:

```bash
cd frontend
npm ci
npm run dev
```

Open the frontend at:

```text
http://localhost:5173
```

The backend is configured to accept frontend requests from this local development address.

### 5. Create an Account

1. Open the frontend.
2. Sign up with your account details. Passwords must contain at least 8 characters.
3. Log in.
4. Create a broker account from the Dashboard.

### 6. Add Instruments

Every instrument must exist in the database before its executions can be imported.

For example, to add RELIANCE on NSE, run this against the `tradelens` database:

```sql
INSERT INTO instruments (symbol, exchange, type)
VALUES ('RELIANCE', 'NSE', 'EQUITY');
```

Supported instrument types:

- `EQUITY`
- `FUTURE`
- `OPTION`

Add the instruments that appear in your execution files before importing them.

### 7. Import Executions

1. Open the Trades page.
2. Select the broker account.
3. Upload a supported CSV file.

TradeLens CSV format:

```csv
order_id,symbol,exchange,side,quantity,price,executed_at
1001,RELIANCE,NSE,BUY,10,100.00,2026-11-27T09:15:00
1002,RELIANCE,NSE,SELL,10,105.00,2026-11-27T10:30:00
```

The `executed_at` value uses the ISO date-time format shown above. The `side` field accepts `BUY` or `SELL`, including lowercase values.

A sample Zerodha tradebook CSV is available at:

```text
src/test/resources/csv/zerodha-tradebook-sample.csv
```

Zerodha CSV compatibility has not yet been verified against a real broker export.

### 8. Upload Market Candles (Optional)

Market context requires historical candle data. Only users with the `ADMIN` role can upload it.

For local development, you can grant your own user the admin role by running:

```sql
UPDATE users
SET role = 'ADMIN'
WHERE username = 'your_username';
```

Log out and log in again so the updated role is loaded.

Upload candle data from the Trades page using this CSV format:

```csv
symbol,exchange,candle_time,open,high,low,close,volume
RELIANCE,NSE,2026-11-27T09:15:00,100,101,99,100.5,1000
```

Replace the example data with the corresponding historical market candles for your instruments.

---

## Current Project Status

TradeLens currently supports execution imports through its Zerodha-specific and custom CSV adapters, FIFO trade reconstruction, journaling and performance analytics.

Additional broker formats, short-trade support and more advanced cost calculations remain future improvements.
