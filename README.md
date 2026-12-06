# Kapeng Barako

Coffee shop ordering and management system for Java 21, Spring Boot, and PostgreSQL in the public deployment.

## Included

- Owner dashboard with sales totals, seven-day sales overview, payment method totals, recent orders, and activity.
- Public customer storefront at `/` with product search, sizes, cart quantities, and GCash, Maya, or card checkout.
- Owner workspace at `/owner.html`, protected by the existing `/login` sign-in.
- Central order management, history, order processing, customer records, supplies, inventory, reports, and payment monitoring.
- Product CRUD, availability, optional stock tracking, descriptions, prices, and JPEG/PNG image uploads.
- Transaction history. Order items preserve the name and unit price at the time of sale.
- Philippine time zone (Asia/Manila) for dashboard dates and receipts.
- Printable and downloadable PDF receipts.
- PayMongo hosted checkout for GCash, Maya, and card. No cash or simulated customer payments are accepted. Online orders remain pending until a signed PayMongo webhook confirms payment.
- Owner profile, with the Kapeng Barako brand icon as the initial avatar.

Completed orders and payment records are retained for audit history. Products can be deleted without changing past order snapshots; unpaid online orders can be cancelled.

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
| `PUBLIC_BASE_URL` | `http://localhost:8080` | Success/cancel return URL used for checkout |
| `PAYMONGO_SECRET_KEY` | empty | PayMongo test/live secret key |
| `PAYMONGO_WEBHOOK_SECRET` | empty | Signing secret for the registered webhook |
| `OWNER_USERNAME` | `owner` | Owner sign-in name |
| `OWNER_PASSWORD` | local-only default | Owner sign-in password; set a unique value for any shared or deployed instance |

## Free public deployment

The repository includes a Render Docker blueprint and production profile. The app requires an external PostgreSQL database because the Render free web service has an ephemeral filesystem. Neon offers a free PostgreSQL tier; it sleeps when idle and wakes when queried. Render's free web service also sleeps when idle. This is suitable for a public demo or light use, not a shop that needs guaranteed availability or production-grade backups.

1. Create a PostgreSQL project on Neon and copy its pooled connection details. Convert the URL to JDBC form: `jdbc:postgresql://HOST/DB?sslmode=require`. Set the Neon role and password separately as `DB_USERNAME` and `DB_PASSWORD`.
2. Connect the GitHub repository to Render and choose **New → Blueprint**, using this repository's `render.yaml`. Pick the free instance. Set `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `OWNER_PASSWORD` (at least 14 characters), and `PUBLIC_BASE_URL` from the created Render URL. Secrets belong in the Render environment settings, never in GitHub.
3. After deployment, sign in at the Render URL with `OWNER_USERNAME` (default `owner`) and your chosen password.
4. Product and owner image uploads are stored as image bytes in the PostgreSQL database. Image reads require the owner session and responses are not cached. Configure PayMongo secrets and its public webhook before accepting online payments.

The owner area is protected by a session login and CSRF checks. Change the local-only default before sharing the app. The public health endpoint reveals only service status.

## PayMongo setup

Online checkout is deliberately unavailable until real credentials are configured; the app will never show an unconfirmed wallet or card payment as paid.

1. Create a PayMongo account and get the secret API key from its Developer settings. Start with a test key.
2. Add the key to `PAYMONGO_SECRET_KEY`, and add the endpoint signing secret to `PAYMONGO_WEBHOOK_SECRET`. Do not put either secret in JavaScript or commit it to Git.
3. Give PayMongo a public HTTPS webhook URL ending in `/api/webhooks/paymongo`, subscribed to `checkout_session.payment.paid`. For local development, expose the server through a trusted HTTPS tunnel and set `PUBLIC_BASE_URL` to that public base URL.
4. Enable card, GCash, and Maya in the PayMongo account. Availability depends on merchant approval and enabled payment methods.
5. Restart the app. Select GCash, Maya, or Card at checkout. The customer pays on PayMongo's hosted checkout page; the order remains pending until the signed webhook arrives.

PayMongo's current Hosted Checkout v2 flow creates a session on the backend and returns a hosted URL; the integration keeps the secret key server-side and uses the webhook as the payment source of truth. Card details are entered only on the provider's hosted page. [Hosted Checkout guide](https://docs.paymongo.com/docs/payment-channels-hosted-checkout), [quick start](https://docs.paymongo.com/docs/payment-channels-hosted-checkout-quick-start), [webhook signature guide](https://docs.paymongo.com/docs/developer-tools-webhook-setup-management).

## API overview

- `GET /api/dashboard`
- `GET /api/public/products`, `GET /api/public/business`
- `GET /api/products?includeUnavailable=true`
- `POST /api/products`, `PUT /api/products/{id}`, `DELETE /api/products/{id}`
- `POST /api/products/{id}/image`, authenticated `GET /api/media/{id}`
- `GET /api/orders`, `POST /api/orders`, `GET /api/orders/{orderNumber}`
- `DELETE /api/orders/{orderNumber}` cancels pending online orders only
- `GET /api/payments`
- `GET /api/public/orders/{orderNumber}/receipt` downloads the customer PDF after verified payment
- `GET /api/orders/{orderNumber}/receipt` downloads the owner PDF; add `?download=false` to open it for printing
- `GET/PUT /api/profile`, `POST /api/profile/photo`
- `POST /api/webhooks/paymongo`

Payment rows are created with each order and updated only by verified provider webhooks. They are not manually deleted or edited, preserving the transaction record.

## Notes

- The PWA shell can cache its static files after first load, but order and product changes require the Java service and database.
- Product and owner images are stored in PostgreSQL and never included in the public GitHub source tree.
- Render's free service can sleep and has no persistent disk. Neon data quotas, database wake-up delay, backups, and PayMongo production credentials need owner monitoring and setup.

