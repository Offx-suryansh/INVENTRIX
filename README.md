# INVENTRIX
**Inventory Management System** — Java 21, Spring Boot, MySQL 8, HTML/CSS/JavaScript.

## Included modules
- Products: create, edit, archive, SKU, category, supplier, pricing, reorder levels.
- Categories, suppliers and customers: full CRUD.
- Purchases: record supplier purchases; stock increases and stock ledger entry is written atomically.
- Sales: record customer sales; stock decreases only when sufficient stock exists.
- Stock adjustments: set a verified physical count with reason and audit record.
- Returns: sales return adds stock; purchase return removes stock after stock validation.
- Stock ledger and stock valuation / sales reports.
- Dashboard metrics are calculated from MySQL, not hardcoded sample data.

## Requirements
- Java 21
- Maven 3.9+
- MySQL 8.0+ (or Docker Desktop)

## Fastest setup (Docker MySQL)
1. Extract this ZIP.
2. Open the `INVENTRIX` folder in VS Code.
3. Start MySQL:
   ```powershell
   docker compose up -d
   ```
4. Start the application:
   ```powershell
   mvn spring-boot:run
   ```
5. Open http://localhost:8080

Default local database connection: `root` / `root`, database `inventrix`.
For an existing local MySQL server, create database `inventrix` and change `DB_USERNAME` / `DB_PASSWORD` in your environment or `application.properties`.

## Windows PowerShell (without Docker)
```powershell
# Create the database in MySQL first:
# CREATE DATABASE inventrix;
$env:DB_USERNAME="root"
$env:DB_PASSWORD="YOUR_MYSQL_PASSWORD"
mvn spring-boot:run
```

## Build executable JAR
```powershell
mvn clean package
java -jar target/inventrix-1.0.0.jar
```

## Configuration
Environment variables: `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `PORT`.
The app serves its UI and REST API from the same origin. `Dockerfile` is included for future deployment. Deployment is not required for local use.

## API overview
- `GET/POST /api/products`, `PUT/DELETE /api/products/{id}`
- `GET/POST/PUT/DELETE /api/categories`
- `GET/POST/PUT/DELETE /api/suppliers`
- `GET/POST/PUT/DELETE /api/customers`
- `GET/POST /api/purchases`
- `GET/POST /api/sales`
- `GET /api/movements`, `POST /api/adjustments`, `POST /api/returns`
- `GET /api/dashboard`, `/api/reports/stock`, `/api/reports/sales`

## Notes
- No login/signup, as requested.
- This starter is a single-warehouse operational inventory system. The schema can be extended with warehouse-level stock balances before enabling multiple warehouses.
- No fake demo records are inserted. Start by adding categories, suppliers and products.
- For a production deployment, set strong database credentials and use a managed MySQL service; do not use the local root password.
