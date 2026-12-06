# Kapeng Barako

Coffee shop ordering and management system for Java 21, Spring Boot, and PostgreSQL in the public deployment.

## Included

- Owner dashboard with sales totals, seven-day sales overview, payment method totals, recent orders, and activity.
- Public customer storefront at `/` with product search, sizes, cart quantities, and GCash, Maya, card, or cash checkout.
- Owner workspace at `/owner.html`, protected by the existing `/login` sign-in.
- Central order management, history, order processing, customer records, supplies, inventory, reports, and payment monitoring.
- Product CRUD, availability, optional stock tracking, descriptions, prices, and JPEG/PNG image uploads.
- Transaction history. Order items preserve the name and unit price at the time of sale.
- Philippine time zone (Asia/Manila) for dashboard dates and receipts.
- Printable and downloadable PDF receipts.
- Server-side simulated GCash, Maya, and card results that need no gateway credentials. Cash orders remain Pending Payment until the owner confirms receipt.
- Owner profile, with the Kapeng Barako brand icon as the initial avatar.

Orders and payment records are retained for audit history. Online results are explicitly simulated and never charge or transfer money. The server chooses the saved result; customer requests cannot set a payment status. Cash orders remain Pending Payment until an authenticated owner confirms receipt.

## Requirements

- Java 21
- Maven 3.6.3+
- PostgreSQL for deployment, or MySQL/MariaDB for local XAMPP use

The app is compiled with Java 21 language/API compatibility. The old terminal Java files remain in `src/`; the Spring Boot app is in `src/main/java/`.

## Set up the database

1. Open XAMPP Control Panel and start **MySQL**.
2. Open phpMyAdmin at `http://localhost/phpmyadmin`.
3. Import `database/setup.sql`. It creates the `kapeng_barako` database. Spring Boot creates the tables on first launch.
4. The default local XAMPP connection is `root` with an empty password. If yours differs, set `DB_USERNAME` and `DB_PASSWORD`.

## Run in IntelliJ IDEA Community Edition

1. Set the Project SDK to **Java 21** in **File → Project Structure → Project**.
2. Open the project folder containing `pom.xml` and let IntelliJ import the Maven project.
3. Start MySQL in XAMPP and create the database as above.
4. Run `ph.kapengbarako.KapengBarakoApplication`, or in the project terminal run:

   ```powershell
   mvn spring-boot:run
   ```

5. Open [http://localhost:8080](http://localhost:8080). The first launch seeds the menu and owner profile.

Configuration can be supplied through environment variables:

| Variable | Default | Purpose |
| --- | --- | --- |
| `DB_URL` | `jdbc:mysql://localhost:3306/kapeng_barako...` | XAMPP database URL |
| `DB_USERNAME` | `root` | Database user |
| `DB_PASSWORD` | empty | Database password |
| `SERVER_PORT` | `8080` | App port |
| `SIMULATED_PAYMENT_FAILURE_RATE` | `0.0` | Optional server-side failure probability from 0 to 1 for payment-flow checks |
| `OWNER_USERNAME` | `owner` | Owner sign-in name |
| `OWNER_PASSWORD` | local-only default | Owner sign-in password; set a unique value for any shared or deployed instance |

## Free public deployment

The repository includes a Render Docker blueprint and production profile. The app requires an external PostgreSQL database because the Render free web service has an ephemeral filesystem. Neon offers a free PostgreSQL tier; it sleeps when idle and wakes when queried. Render's free web service also sleeps when idle. This is suitable for a public demo or light use, not a shop that needs guaranteed availability or production-grade backups.

1. Create a PostgreSQL project on Neon and copy its pooled connection details. Convert the URL to JDBC form: `jdbc:postgresql://HOST/DB?sslmode=require`. Set the Neon role and password separately as `DB_USERNAME` and `DB_PASSWORD`.
2. Connect the GitHub repository to Render and choose **New → Blueprint**, using this repository's `render.yaml`. Pick the free instance. Set `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `OWNER_PASSWORD` (at least 14 characters), and `PUBLIC_BASE_URL` from the created Render URL. Secrets belong in the Render environment settings, never in GitHub.
3. After deployment, sign in at the Render URL with `OWNER_USERNAME` (default `owner`) and your chosen password.
4. Product and owner image uploads are stored as image bytes in the PostgreSQL database. Image reads require the owner session and responses are not cached. No payment gateway account or API key is needed for this presentation flow.

The owner area is protected by a session login and CSRF checks. Change the local-only default before sharing the app. The public health endpoint reveals only service status.

## API overview

- `GET /api/dashboard`
- `GET /api/public/products`, `GET /api/public/business`
- `GET /api/products?includeUnavailable=true`
- `POST /api/products`, `PUT /api/products/{id}`, `DELETE /api/products/{id}`
- `POST /api/products/{id}/image`, authenticated `GET /api/media/{id}`
- `GET /api/orders`, `POST /api/orders`, `GET /api/orders/{orderNumber}`
- `DELETE /api/orders/{orderNumber}` cancels unpaid orders
- `POST /api/orders/{orderNumber}/payment/confirm` confirms cash received; owner login and CSRF are required
- `GET /api/payments`
- `GET /api/public/orders/{orderNumber}/receipt` downloads the saved order receipt PDF
- `GET /api/orders/{orderNumber}/receipt` downloads the owner PDF; add `?download=false` to open it for printing
- `GET/PUT /api/profile`, `POST /api/profile/photo`
Payment rows are created with each order. Simulated online statuses are selected on the server; cash status changes only through the authenticated owner confirmation endpoint.

## Notes

- The PWA shell can cache its static files after first load, but order and product changes require the Java service and database.
- Product and owner images are stored in PostgreSQL and never included in the public GitHub source tree.
- Render's free service can sleep and has no persistent disk. Neon data quotas, database wake-up delay, and backups need owner monitoring.



## Homepage coffee video credit

The homepage's second hero slide uses Mixkit stock video clip 43941, `Pouring coffee in a cup`, downloaded in 720p. The clip is used as an integrated website hero asset under the Mixkit Stock Video Free License: https://mixkit.co/free-stock-video/pouring-coffee-in-a-cup-43941/ (license: https://mixkit.co/license/).

## Homepage coffee commercial credits

The 60-second third hero slide is an edited video using Mixkit stock video `Video sequence related to coffee` (4980), `Latte art` (810), and `Woman drinking coffee in a cafe` (223), plus the Mixkit music track `Our Journey` by Michael Ramir C. Footage is under the [Mixkit Stock Video Free License](https://mixkit.co/license/modal/videoFree/) and the music is under the [Mixkit Stock Music Free License](https://mixkit.co/license/modal/musicFree/). The edit includes warm color grading, crossfades, custom captions, and a manually typeset Kapeng Barako end card. It is an assembled stock-footage commercial, not AI-generated footage.
