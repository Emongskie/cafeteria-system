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
- GCash, Maya, card, and cash order methods. New orders wait for the owner to approve them; online payment records remain pending until the owner verifies receipt, and cash remains Pending Payment until received.
- Owner profile, with the Kapeng Barako brand icon as the initial avatar.

Orders and payment records are retained for audit history. The website does not process or simulate a payment. Customers complete any external payment separately; an authenticated owner records payment as Paid only after verifying receipt. Customers receive a final receipt only after the order is approved and the required payment condition is met. Cash orders may be approved with payment still pending; the owner records payment after receiving cash.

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
| `OWNER_USERNAME` | `owner` | Owner sign-in name |
| `OWNER_PASSWORD` | local-only default | Owner sign-in password; set a unique value for any shared or deployed instance |

## Free public deployment

The repository includes a Render Docker blueprint and production profile. The app requires an external PostgreSQL database because the Render free web service has an ephemeral filesystem. Neon offers a free PostgreSQL tier; it sleeps when idle and wakes when queried. Render's free web service also sleeps when idle. This is suitable for a public demo or light use, not a shop that needs guaranteed availability or production-grade backups.

1. Create a PostgreSQL project on Neon and copy its pooled connection details. Convert the URL to JDBC form: `jdbc:postgresql://HOST/DB?sslmode=require`. Set the Neon role and password separately as `DB_USERNAME` and `DB_PASSWORD`.
2. Connect the GitHub repository to Render and choose **New → Blueprint**, using this repository's `render.yaml`. Pick the free instance. Set `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, the existing `OWNER_PASSWORD`, and `PUBLIC_BASE_URL` from the created Render URL. Secrets belong in the Render environment settings, never in GitHub.
3. After deployment, sign in at the Render URL with `OWNER_USERNAME` (default `owner`) and your chosen password.
4. Product and owner image uploads are stored as image bytes in the PostgreSQL database. Image reads require the owner session and responses are not cached. No payment gateway account or API key is needed for this presentation flow.

## Vercel deployment

This Java 21 Spring Boot application deploys as a Docker container using the repository's existing `Dockerfile`; it is not a static-only Vercel project. Import this repository, select the **Container** framework, and use the `sin1` (Singapore) function region. The container listens on Vercel's `PORT` value and defaults to port 80.

Set these runtime environment variables in Vercel's private project settings:

| Variable | Purpose |
| --- | --- |
| `SPRING_PROFILES_ACTIVE` | Set to `prod` |
| `DB_URL` | Existing Neon PostgreSQL JDBC URL |
| `DB_USERNAME` | Existing Neon database role |
| `DB_PASSWORD` | Existing Neon role password |

Keep the existing Neon database. Spring Session JDBC adds its session tables to that database so customer, Owner, and Staff sessions survive container restarts and scaling. Product and owner images are already stored in PostgreSQL, so Vercel does not need persistent disk uploads. The image upload limit is 4 MB to stay below the container request-size limit after multipart overhead. Do not put database credentials in this repository.

The workspace uses database-backed accounts with BCrypt password hashes. On first startup, the existing `OWNER_USERNAME` and `OWNER_PASSWORD` environment values are copied into the database once; later deployments do not overwrite the owner's saved credentials. The Owner creates staff accounts in Settings and assigns page permissions. Staff cannot create owners, and page access is checked by the server as well as the interface. Every user can update their own username and password in Account Security after verifying their current password. Password changes sign out active sessions.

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
Payment rows are created with each order. Online payment verification and cash receipt confirmation require an authenticated owner session. Stock is reduced when the owner approves an order, and an order cannot be confirmed if its tracked stock is no longer sufficient.

## Notes

- The website no longer includes PWA or APK installation features; a cleanup script unregisters previously installed service workers in visitors' browsers.
- Product and owner images are stored in PostgreSQL and never included in the public GitHub source tree.
- Render's free service can sleep and has no persistent disk. Neon data quotas, database wake-up delay, and backups need owner monitoring.



## Homepage coffee video credit

The homepage's second hero slide uses Mixkit stock video clip 43941, `Pouring coffee in a cup`, downloaded in 720p. The clip is used as an integrated website hero asset under the Mixkit Stock Video Free License: https://mixkit.co/free-stock-video/pouring-coffee-in-a-cup-43941/ (license: https://mixkit.co/license/).

## Homepage coffee commercial credits

The 60-second third hero slide is an edited video using Mixkit stock video `Video sequence related to coffee` (4980), `Latte art` (810), and `Woman drinking coffee in a cafe` (223), plus the Mixkit music track `Our Journey` by Michael Ramir C. Footage is under the [Mixkit Stock Video Free License](https://mixkit.co/license/modal/videoFree/) and the music is under the [Mixkit Stock Music Free License](https://mixkit.co/license/modal/musicFree/). The edit includes warm color grading, crossfades, custom captions, and a manually typeset Kapeng Barako end card. It is an assembled stock-footage commercial, not AI-generated footage.
