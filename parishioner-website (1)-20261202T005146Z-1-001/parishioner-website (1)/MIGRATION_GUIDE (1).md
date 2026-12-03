# Connecting the parishioner website to the SARMS database

Today this website runs on its own. Nothing it does reaches the parish office:

- **Requests** are saved in the visitor's own browser (`localStorage`, in
  `src/App.tsx`). Staff never see them in SARMS, and "Track my request" only
  works in the same browser that submitted it.
- **Services, fees, office hours and the parish calendar** are typed into
  `src/data.ts`. They don't change when staff change the calendar in SARMS.

This guide moves the website onto the same XAMPP database as SARMS
(`paspa_db`). When it's done:

- a request submitted online appears in SARMS → Requests as **Pending**;
- "Track my request" shows the status, schedule and OR that staff record in
  SARMS;
- the website's calendar and available times come from SARMS → Calendar.

The browser can't talk to MySQL directly. A small PHP program (the "API")
runs on XAMPP's Apache, next to the website. It reads and writes `paspa_db`
for the website:

```
Parishioner's browser ──► website (built React files) ──► api/*.php ──► paspa_db ◄── SARMS (Java)
```

## SARMS changes already completed

The two SARMS safeguards that had to be in place before this website could
write requests have already been completed:

- SARMS saves or deletes one appointment row at a time, so saving a request
  cannot erase another row that SARMS has not loaded.
- SARMS and the website use the same MySQL advisory lock while allocating
  request IDs, so simultaneous submissions cannot receive the same ID.

Do not repeat the one-time sort_order SQL migration or the old
DashboardView.java edits from earlier versions of this guide. If installing
a fresh copy of SARMS, make sure these completed changes are included.

## Service-name mapping

The API must translate between the website service names and the values
stored in appointments.sacrament_type:

| Website                  | Stored value                 |
|--------------------------|------------------------------|
| Baptism                  | Baptismal                    |
| Confirmation             | Confirmation                 |
| First Holy Communion     | First Holy Communion         |
| Marriage                 | Matrimony                    |
| Death Certificate        | Burial/Death                 |
| Funeral Mass             | confirm the SARMS value      |
| No Record                | No Record                    |
| Good Standing/Membership | Good Standing/Membership     |

The API must translate names in both directions. Confirm which SARMS value is
used for Funeral Mass before enabling that service online. If SARMS still has
no distinct Funeral Mass value, either add one in SARMS or map it to
Burial/Death, understanding that this makes Funeral Mass and Death
Certificate requests indistinguishable in SARMS.

---

## How to run it

### One-time setup
1. Install **Node.js 22 LTS** from https://nodejs.org. Check it in a terminal
   with `node -v`; it should print `v22.…`.
   - Node 24 LTS also works on newer computers (on a Mac, macOS 13.5 or later).
     Older Macs, such as macOS 12, need Node 22.
   - Don't use Node 20 or older: Node 20 no longer gets security updates, and
     Tailwind 4 needs Node 20 or newer.
2. Install **pnpm**, the package manager this project uses:
   ```bash
   npm install -g pnpm
   ```
   On macOS, if this fails with a permission error, use
   `sudo npm install -g pnpm`, or run `corepack enable pnpm` instead
   (Corepack comes with Node.js). Check it worked with `pnpm -v`.
3. Open a terminal **in the `parishioner-website` folder** and install the
   project's packages. This creates `node_modules/`:
   ```bash
   pnpm install
   ```
   Run it again whenever `package.json` changes.

   If `pnpm` isn't recognized as a command, put `corepack` in front of every
   command in this guide, e.g. `corepack pnpm install`, `corepack pnpm dev`.

   Notes on `pnpm install`:
   - pnpm refuses packages released less than a day ago. If it stops with
     "within the minimumReleaseAge cutoff", run `pnpm clean --lockfile`, then
     `pnpm install` again. pnpm then picks slightly older versions.
   - pnpm blocks packages' install scripts unless they are approved.
     `pnpm-workspace.yaml` already approves the two this project needs
     (`esbuild` and `@tailwindcss/oxide`), under `allowBuilds`. Keep that
     file when you copy the project.

### Which computers need Node.js?
Only computers that **edit or build** the website need Node.js.

| The computer will…                               | Needs Node.js? | What to copy to it |
|--------------------------------------------------|----------------|--------------------|
| edit the code, run `pnpm dev` or `pnpm build`    | Yes            | the whole `parishioner-website` folder **except `node_modules/` and `dist/`** |
| only host the finished site (XAMPP)              | No             | the contents of `dist/` (plus `api/`), as in section 1 |
| only open the site in a browser                  | No             | nothing; open the site's address |

### Setting it up on another computer (for editing)
1. Install Node.js 22 LTS (step 1 above).
2. Copy the project folder **without `node_modules/`**. That folder is large
   and only works on the computer that created it; `pnpm install` makes a new
   one. Do copy `package.json`, `pnpm-lock.yaml` and `pnpm-workspace.yaml`,
   so the other computer installs the same versions.
3. Open a terminal in the copied folder and run:
   ```bash
   pnpm install
   pnpm dev
   ```
   On Windows, if `corepack pnpm` doesn't work, run `npm install -g pnpm` once.

### Why not just open `index.html` (or use Live Server)?
The code in `src/` is written in TypeScript + JSX (`.tsx` files) and uses
Tailwind, which browsers can't run as-is. `pnpm dev` and `pnpm build`
translate it into plain HTML, CSS and JavaScript. Opening `index.html`
directly, or with VS Code's Live Server, shows a blank page.

The finished files in `dist/` (after `pnpm build`) **can** be served by Live
Server or any web server. Double-clicking `dist/index.html` still doesn't
work, because the browser blocks the page's scripts when they aren't served
by a web server. Live Server can't run PHP, though, so the API in `api/` only
works from XAMPP (section 1).

### Running it while you work on it (development mode)
```bash
pnpm dev
```
- Open the address it prints, normally `http://localhost:5173`.
- The page reloads by itself every time you save a file in `src/`.
- `pnpm dev` also prints a `Network:` address, e.g. `http://192.168.1.20:5173`.
  Phones and computers on the same Wi-Fi can open that address to test the
  site.
- Press **Ctrl+C** in the terminal to stop it.

**Before the website is connected:** this is all you need. Requests stay in
the browser you're testing with.

**After the website is connected:** development mode runs on port 5173, but
the PHP API runs on XAMPP's Apache (port 80). Do two things:
- Start **Apache** and **MySQL** in the XAMPP Control Panel, with the API
  files already in `htdocs/parish/api/`.
- Tell the development server to pass API calls on to Apache. In
  `vite.config.ts`, add a `server` section:
  ```ts
  export default defineConfig({
    base: "./",
    plugins: [react(), tailwindcss()],
    server: {
      proxy: {
        // http://localhost:5173/api/... → http://localhost/parish/api/...
        "/api": { target: "http://localhost", rewrite: path => "/parish" + path },
      },
    },
  });
  ```
- In the React code, call the API with relative addresses such as
  `api/submit.php` (no leading `/`). The same code then works in development
  mode and on XAMPP.

### Running the finished site (what parishioners use)
1. Start **Apache** and **MySQL** in the XAMPP Control Panel.
2. Build the site and copy it into XAMPP. Section 1 has the steps; only
   needed after the code changes.
3. Open `http://localhost/parish/`. Nothing needs to stay running in a
   terminal.

To check a build before copying it into XAMPP, run
`pnpm build`, then `pnpm preview`, then open the address it prints (usually
`http://localhost:4173`). The API calls only work in this preview if you also
add the same `proxy` under a `preview:` section in `vite.config.ts`.

### Every day at the parish office
1. XAMPP Control Panel → start **Apache** and **MySQL**.
2. Start SARMS (`Login.java`) for staff.
3. The website is live at `http://localhost/parish/`, or at the parish's
   internet address once section 11 is done.

If the website loads but shows no calendar or can't submit, Apache or MySQL
isn't running. If the page itself doesn't load, Apache isn't running.

---

## 1. Put the website on XAMPP

1. In the XAMPP Control Panel, start **Apache** and **MySQL**.
2. XAMPP's web folder is:
   - macOS: `/Applications/XAMPP/xamppfiles/htdocs/`
   - Windows: `C:\xampp\htdocs\`
3. Make a folder there called `parish`. The website will be at
   `http://localhost/parish/`.
4. Build the website. In a terminal opened in `parishioner-website`, run:
   ```bash
   pnpm install
   pnpm build
   ```
   This creates `dist/`. Copy everything **inside** `dist/` into `htdocs/parish/`.
   (`vite.config.ts` already uses `base: "./"`, so the site works from a
   sub-folder.)
5. Put the API's `.php` files (sections 3 and 4) in `htdocs/parish/api/`. The website
   and the API are then on the same address, so no extra browser (CORS)
   settings are needed.

Repeat step 4 every time the website's code changes. The `api/` folder stays.

## 2. Give the website its own database account

Don't let the website use `root`. If someone finds a hole in the website,
this account limits what they can reach. In phpMyAdmin → **SQL**, run the
following (choose your own password):

```sql
CREATE USER 'parish_web'@'localhost' IDENTIFIED BY 'choose-a-long-password';
GRANT SELECT, INSERT ON paspa_db.appointments        TO 'parish_web'@'localhost';
GRANT SELECT         ON paspa_db.calendar_activities TO 'parish_web'@'localhost';
FLUSH PRIVILEGES;
```

The website never needs to change or delete rows, or to read users, Book
Entity or certificates.

Keep the password in `api/config.php` (section 3). Never put it in the React
code: everything in `dist/` can be read by anyone who visits the site.

## 3. How the website connects to your XAMPP

The website itself never connects to MySQL. Here is how a request travels:

```
Browser                          Apache (XAMPP, port 80)                        MySQL (XAMPP, port 3306)
http://localhost/parish/  ──►   htdocs/parish/index.html + assets/
fetch("api/submit.php")   ──►   htdocs/parish/api/submit.php  ── PDO ──►      paspa_db  ◄── SARMS (JDBC, root)
```

- **SARMS:** connects to `paspa_db` as `root` (see its `DatabaseManager.java`).
- **Website:** its PHP files connect to the **same** `paspa_db` on the **same**
  MySQL server, as `parish_web`.
- **No new database:** nothing is copied or synced. Both programs read and
  write the same tables, which is why a request submitted online appears in
  SARMS.

Your XAMPP, as checked on this Mac:

| Part                     | Setting                                              |
|--------------------------|------------------------------------------------------|
| MySQL (MariaDB) port     | `3306`                                               |
| Apache port              | `80`, so the site is `http://localhost/parish/`      |
| Web folder               | `/Applications/XAMPP/xamppfiles/htdocs/`             |
| PHP version              | 8.0, with `pdo_mysql` already enabled                |

### The three connection files
The PHP endpoints are in this project's `public/api/` folder and are copied
into `dist/api/` by `pnpm build`. Copy the build output into
`htdocs/parish/`. Every endpoint starts with `require __DIR__ . '/db.php';`
and uses `db()`.

Create **`htdocs/parish/api/config.php`** on the XAMPP computer. This is the
only file with the password and is intentionally not part of the website
source/build:
```php
<?php
return [
    'host' => '127.0.0.1',   // MySQL on this same computer (XAMPP)
    'port' => 3306,          // XAMPP's MySQL port
    'name' => 'paspa_db',    // the same database SARMS uses
    'user' => 'parish_web',  // the account from section 2
    'pass' => 'choose-a-long-password',
];
```
Use `127.0.0.1`, not `localhost`. On macOS, `localhost` makes PHP look for
MySQL's socket file, and XAMPP's `php.ini` doesn't say where that is.
`127.0.0.1` always works.

**`api/db.php`** (already provided in `public/api/`): opens the connection. It
is shared by every endpoint:
```php
<?php
function db(): PDO
{
    static $pdo = null;
    if ($pdo === null) {
        $c = require __DIR__ . '/config.php';
        $pdo = new PDO(
            "mysql:host={$c['host']};port={$c['port']};dbname={$c['name']};charset=utf8mb4",
            $c['user'],
            $c['pass'],
            [
                PDO::ATTR_ERRMODE => PDO::ERRMODE_EXCEPTION,       // errors become exceptions
                PDO::ATTR_DEFAULT_FETCH_MODE => PDO::FETCH_ASSOC,  // rows as ['column' => value]
                PDO::ATTR_EMULATE_PREPARES => false,               // real prepared statements
            ]
        );
    }
    return $pdo;
}

function send_json($data, int $status = 200): void
{
    http_response_code($status);
    header('Content-Type: application/json; charset=utf-8');
    echo json_encode($data);
    exit;
}
```

**`api/health.php`** (already provided in `public/api/`): a connection test:
```php
<?php
require __DIR__ . '/db.php';

try {
    $count = (int) db()->query('SELECT COUNT(*) FROM calendar_activities')->fetchColumn();
    send_json(['ok' => true, 'database' => 'paspa_db', 'calendarActivities' => $count]);
} catch (PDOException $e) {
    error_log('Parish API: ' . $e->getMessage());   // details go to Apache's error log, not the browser
    send_json(['ok' => false, 'error' => 'The parish database is unavailable.'], 503);
}
```

### Check the connection
1. Start **Apache** and **MySQL** in the XAMPP Control Panel.
2. Open `http://localhost/parish/api/health.php` in a browser. You should see:
   ```json
   {"ok":true,"database":"paspa_db","calendarActivities":1}
   ```
   The number is however many calendar activities SARMS has.
3. If you see `"ok":false`, the reason is in Apache's error log at
   `/Applications/XAMPP/xamppfiles/logs/error_log`. Look for the line
   starting `Parish API:`.

| Error in the log / what you see                         | Cause and fix                                                              |
|---------------------------------------------------------|----------------------------------------------------------------------------|
| `[2002] Connection refused`                             | MySQL isn't running → start it in XAMPP                                     |
| `[1045] Access denied for user 'parish_web'`            | Wrong password in `config.php`, or section 2 wasn't run                     |
| `[1142] SELECT command denied`                          | The `GRANT` lines in section 2 weren't run                                  |
| `[1049] Unknown database 'paspa_db'`                    | Run SARMS once, or import SARMS's `schema.sql`                              |
| The browser shows the PHP code, or offers to download it | You opened the file directly → use the `http://localhost/...` address; check Apache is running |
| `404 Not Found`                                         | The files aren't in `htdocs/parish/api/`                                    |
| Apache won't start                                      | Another program uses port 80 → in XAMPP, change Apache's port to 8080 and use `http://localhost:8080/parish/` (and `target: "http://localhost:8080"` in the `vite.config.ts` proxy) |

### Calling it from the website
In the React code, call the API with an address relative to the page, so it
works both on XAMPP and in `pnpm dev` (through the proxy in "How to run it"):

```ts
const res = await fetch("api/health.php");
const data = await res.json();   // { ok: true, ... }
```

Sending a request works the same way:
```ts
fetch("api/submit.php", {
  method: "POST",
  headers: { "Content-Type": "application/json" },
  body: JSON.stringify(submission),
});
```

### Keep the password safe
- **Recommended:** move `config.php` **outside** `htdocs`, for example
  `/Applications/XAMPP/xamppfiles/parish-config.php`, and change the line
  in `db.php` to
  `$c = require '/Applications/XAMPP/xamppfiles/parish-config.php';`. Then
  even a broken Apache setting can never show it to a visitor.
- **If the website folder is ever put in Git:** add `api/config.php` to
  `.gitignore`.

## 4. The API: what it has to do

Five small PHP endpoints. Use PDO with prepared statements for every query;
never build SQL by joining strings together.

| Endpoint                    | Method | Does                                                                 |
|-----------------------------|--------|----------------------------------------------------------------------|
| `api/activities.php`        | GET    | Calendar items for the next 6 months (see section 7)                 |
| `api/busy.php?date=YYYY-MM-DD` | GET | Times already taken that day: approved appointments and blocking activities, **without names** |
| `api/submit.php`            | POST   | Validates and saves a new request, returns its ID                    |
| `api/track.php`             | POST   | Takes `id` + `contact` (mobile or email), returns that one request if both match |
| `api/services.php`          | GET    | Optional for now (see "Still typed into the code" below)             |

Rules the API must enforce. It can't trust the browser for any of these:
- **`submit.php`**
  - Check the required fields and the phone/email format again (same rules as
    `validPhone` / `validEmail` in `publicLogic.ts`).
  - Check that the preferred date is still free.
  - Refuse an exact duplicate: same contact, same service, same subject, and
    still Pending or Verified. This check moves from `RequestWizard.tsx` to
    the server.
  - Status is always `Pending`.
- **`track.php`**
  - Return the request only when the ID **and** the contact both match.
    `contactMatches()` in `publicLogic.ts` has the matching rules.
  - Limit failed attempts per IP address, e.g. 5 per 10 minutes. The
    countdown in the browser is easy to get around.
  - Never return `verified_by` or `notes` (internal notes).
- **Privacy:** no endpoint returns the list of all requests. Today the whole
  list is loaded into the browser. That's harmless with `localStorage`, but
  with the real database it would show every parishioner's name and phone
  number to anyone.

## 5. How a submitted request is stored

`OnlineSubmission` (from `RequestWizard.tsx`) → one row in `appointments`:

| Column              | Value                                                                          |
|---------------------|--------------------------------------------------------------------------------|
| `reference_id`      | next `SARMS-YYYY-NNN`, allocated under the shared MySQL advisory lock |
| `full_name`         | `parishioner`                                                                  |
| `sacrament_type`    | service name translated with the mapping above                |
| `detail_4`          | `subjectName` (shown in SARMS as Subject / Recipient)                          |
| `scheduled_date`    | empty (SARMS fills this when staff approve the schedule)                       |
| `status`            | `Pending`                                                                      |
| `detail_7`          | `purposeOf` (Purpose)                                                          |
| `contact_number`    | `contact`, saved as `09XXXXXXXXX` (use `normPhone`)                            |
| `detail_9`          | `email`                                                                        |
| `notes`             | `Submitted online. Address: … Date of sacrament: …` (see note below)           |
| `created_at`        | now, as `YYYY-MM-DD HH:mm`                                                     |
| `detail_12`         | empty (OR No., filled by staff when they Verify)                               |
| `preferred_schedule`| `prefDate` + `prefTime` as `YYYY-MM-DD h:mm AM`, e.g. `2026-11-20 9:00 AM`; date only if no time |
| `approved_time`, `receipt_date`, `verified_by`, `status_reason` | empty                              |
| `sort_order`        | next unused negative position, so new requests appear first                    |

**Note:** SARMS has no columns for the parishioner's **address** or the
**date of the sacrament**, so they go in `notes`, which staff can see. If
staff need them as separate fields, add `address` and `sacrament_date`
columns to `appointments` and show them in SARMS's request page. Do that
in SARMS first.

## 6. How "Track my request" reads it back

`appointments` row → `PubRequest` (the shape `PublicSite.tsx` already uses):

| `PubRequest` field | From                                                                    |
|--------------------|-------------------------------------------------------------------------|
| `id`               | `reference_id`                                                          |
| `submittedAt`      | `created_at`                                                            |
| `parishioner`, `contact`, `email`, `subjectName` | `full_name`, `contact_number`, `detail_9`, `detail_4` |
| `sacramentType`    | `sacrament_type` translated back to the website's name                  |
| `status`           | `status` in lower case: `Pending` → `pending`, … `Cancelled` → `cancelled` |
| `prefDate`, `prefTime` | split `preferred_schedule`; convert the time to `HH:mm`            |
| `apprDate`         | `scheduled_date` (only when status is Scheduled or Completed)           |
| `apprStart`        | `approved_time` converted from `8:00 AM` to `08:00`                     |
| `apprEnd`          | `apprStart` + the service's duration (SARMS doesn't store an end time)  |
| `orNo`, `orDate`   | `detail_12`, `receipt_date`                                             |
| `staffNotes`       | `status_reason`: the reason staff typed when rejecting or cancelling. The site shows it only for Rejected |

## 7. The calendar: what the public may see

`calendar_activities` columns: `activity_date`, `activity_type` (category),
`description` (title), `status` (`Active`/`Cancelled`), `start_time`/`end_time`
(as `8:00 AM`), `all_day` and `blocking` (`1`/`0`), `location`, `notes`.

- **`activities.php`** returns only **active** items in the public categories:
  Holy Mass, Barangay Mass, Fiesta Mass, Parish Activity, Holiday and Closed
  Office Day. That is the same list as `PUBLIC_CATEGORIES` in
  `publicLogic.ts`.
- **Private events:** Wedding Masses and Funeral Masses name families, so
  their titles must **not** leave the server. `busy.php` reports them only as
  "this time is taken".
- **Times:** convert them to `HH:mm`, which the website uses.
- **IDs:** don't rely on the `id` column. SARMS rewrites the calendar table
  when it saves, so the ids change.

## 8. Changes in the website's code

These API integrations are implemented in the website source:

1. **`App.tsx`:** loads public activities and anonymous busy times through
   `api/activities.php` and `api/busy.php`, and posts submissions to
   `api/submit.php`.
2. **`PublicSite.tsx` → `Track`:** looks up one request through
   `api/track.php`, requiring both the ID and contact detail.
3. **`RequestWizard.tsx`:** delegates duplicate detection and final availability
   validation to the server and displays API errors.
4. The local request list and standalone-mode notices have been removed.

Requests saved in a browser's `localStorage` during testing are **not**
moved to the database. They were test data only.

## 9. Still typed into the code (until SARMS Step 5)

- **Services and fees** (`SERVICES`) and **parish details and office hours**
  (`SETTINGS`) stay in `src/data.ts` for now. SARMS's Service Configuration
  and System Settings pages aren't built yet, so there are no tables to read
  them from.
- When those pages exist, add `api/services.php` and `api/settings.php`. Then
  a fee or office-hours change in SARMS shows on the website without a
  rebuild.
- **Until then:** whenever a fee, office hours or the phone number changes,
  edit `src/data.ts` and rebuild (section 1, step 4).

## 10. Test before announcing it

Use one browser for the website and SARMS on the same computer:

1. **Submit a Baptism request online.**
   - Within 3 seconds it appears in SARMS → Requests as Pending, with the
     right client, subject, purpose, contact and preferred schedule.
2. **Check request IDs and concurrent saves.**
   - Submit two requests close together, one from the website and one from
     SARMS. Confirm they receive different IDs and both appear in SARMS.
   - While a SARMS window is open (e.g. Verify on another request), submit a
     website request. After closing the window and saving, confirm both
     requests remain in SARMS.
3. **Track the first website request.**
   - It works with the right ID and phone number.
   - It fails with the wrong phone number.
   - After several wrong tries, it is refused for a while.
4. **In SARMS, Verify it** (enter an OR No.).
   - Tracking shows Verified and the OR.
5. **Approve a schedule.**
   - Tracking shows the date and time.
   - That time is no longer offered to a new online request.
6. **Calendar changes:**
   - Add a Closed Office Day in SARMS: that date can't be chosen online.
   - Add a Wedding Mass: the time is unavailable online, but the couple's
     names don't appear anywhere on the website.
7. **Reject a request with a reason.**
   - Tracking shows the reason.
   - Staff notes and "Verified by" never appear.

## 11. Putting it on the internet (later)

`http://localhost/parish/` only works on the parish computer. Before
parishioners can use it from home, you need one of these:

- **Host it online:** web hosting with PHP and MySQL/MariaDB, holding both
  the website and the database. SARMS then connects to that database over
  the internet: change `DB_HOST` in SARMS's `DatabaseManager.java`, and use
  an account with a strong password.
- **Expose the parish computer:** make the computer running XAMPP reachable
  from the internet (a fixed IP or a tunnel service). This is simpler, but
  the site goes down whenever that computer is off.

Either way, before going public:
- give MySQL `root` a password (XAMPP's has none) and update
  `DatabaseManager.java` to match;
- use **HTTPS**, because the forms send names and phone numbers;
- turn off phpMyAdmin access from outside the parish.
- delete XAMPP's built-in anonymous MySQL account (user name left blank,
  host `localhost`): in phpMyAdmin → **SQL**, run `DROP USER ''@'localhost';`.
