# PdSPA Parishioner Website

This folder contains the public website for Parroquia de San Pedro Apostol.
The website's PHP API reads and writes the same XAMPP `paspa_db` database used
by the SARMS staff application.

## Run it

Install Node.js 22 LTS, open a terminal in this folder, and run:

```bash
npm install -g pnpm
pnpm install
pnpm dev
```

Keep XAMPP Apache and MySQL running while using the development site. Vite
proxies `/api` requests to `http://localhost/parish/api`. Open the local
address shown in the terminal, normally `http://localhost:5173`.

## Build it

```bash
pnpm build
```

The deployable website and PHP endpoints are created in `dist/`. Copy the
contents of `dist/` into `/Applications/XAMPP/xamppfiles/htdocs/parish/`.
Create `api/config.php` in that XAMPP folder; do not put database credentials
in the React source:

```php
<?php
return [
    'host' => '127.0.0.1',
    'port' => 3306,
    'name' => 'paspa_db',
    'user' => 'parish_web',
    'pass' => 'the password you chose in phpMyAdmin',
];
```

Test the connection at `http://localhost/parish/api/health.php`.

## Where to edit

- `src/data.ts` — parish information, services, and fees
- `src/public/PublicSite.tsx` — home, services, schedule, tracking, and contact pages
- `src/public/RequestWizard.tsx` — online request form
- `public/api/` — PHP database, calendar, request-submission, and tracking endpoints
- `src/tokens.ts` — colors and typography
- `src/assets/` — parish logo and banner

## Data connection

Requests are inserted into `paspa_db.appointments`; tracking looks up a
request only when its ID and phone number or email both match. Calendar
activities and private busy times are read from the database. Service
descriptions, fees, parish contact details, and office hours are still in
`src/data.ts`.

The database password belongs only in the XAMPP `htdocs/parish/api/config.php`.
`public/api/config.php` is ignored and is not included in the website build.
See [MIGRATION_GUIDE.md](./MIGRATION_GUIDE.md) for the database/API details and
deployment checks.
