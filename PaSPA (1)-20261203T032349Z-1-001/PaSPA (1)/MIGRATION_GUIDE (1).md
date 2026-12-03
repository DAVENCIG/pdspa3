# Moving PaSPA from .txt files to XAMPP MySQL

## What changed
- `Login.java` and `DashboardView.java` no longer use `FileReader`/`FileWriter`
  for parish records. They use MySQL through `DatabaseManager.java`.
- `schema.sql` creates the database and tables, seeds the previous sample
  records, and adds the default services used by Service Configuration.
- `users.txt`, `super_admin_code.txt`, `registration_recovery.txt`,
  `login_log.txt`, `appointments.txt`, `calendar_activities.txt` and
  `marriage_records.txt` are no longer created or read — you can delete them
  once you've confirmed the app works against MySQL.
- The app creates or extends its tables at startup. This includes Book Entity,
  Certificates, Service Configuration, Activity Logs, and backup requests. If
  you already have a working `paspa_db`, see **Updating an existing database**
  below instead of importing `schema.sql` again.
- The app checks the database every 3 seconds and shows changes made from
  other computers (requests, calendar, Book Entity, certificates) without a
  restart.

## 1. Start MySQL in XAMPP
1. Open the **XAMPP Control Panel**.
2. Click **Start** next to **MySQL** (Apache is only needed if you want
   phpMyAdmin's web UI, so start that too).

## 2. Create the database with schema.sql
1. In a browser, go to `http://localhost/phpmyadmin`.
2. Click **Import** in the top menu.
3. Choose the `schema.sql` file, then click **Go**.
   - This creates `paspa_db` with tables `users`, `app_settings`, `login_log`,
     `appointments`, `calendar_activities`, `book_entries`, `certificates`,
     `certificate_log`, `marriage_records`, `service_configs`, `audit_log`,
     and `backup_requests`. It also inserts the old sample records and default
     service settings.
4. Confirm you see `paspa_db` in the left sidebar with those tables inside.

If you'd rather use the command line instead of phpMyAdmin:
```bash
"C:\xampp\mysql\bin\mysql.exe" -u root < schema.sql
```

## 3. Add the MySQL JDBC driver to your project
Java can't talk to MySQL without the **MySQL Connector/J** driver jar.

1. Download it from
   https://dev.mysql.com/downloads/connector/j/ (choose "Platform Independent",
   it gives you a `.zip` with a file like `mysql-connector-j-9.x.x.jar`).
2. Put that `.jar` somewhere in your project, e.g. a new `lib/` folder next to
   your `.java` files.
3. In VS Code:
   - Make sure you have the **Extension Pack for Java** installed.
   - Open the Command Palette (Ctrl+Shift+P) → **Java: Configure Classpath**.
   - Under "Referenced Libraries", click **Add Jar Folder** (or **Add Jar**)
     and select the `lib` folder / jar you just added.
   - VS Code writes this into `.vscode/settings.json` automatically as
     `java.project.referencedLibraries`.

If you run from a plain terminal instead of VS Code's Run button, compile and
run with the jar on the classpath:
```bash
javac -cp .;lib/mysql-connector-j-9.1.0.jar *.java
java  -cp .;lib/mysql-connector-j-9.1.0.jar Login
```
(On macOS/Linux use `:` instead of `;` between classpath entries.)

## 4. Check the connection settings
Open `DatabaseManager.java`. The defaults match a stock XAMPP install:
```java
private static final String DB_HOST = "localhost";
private static final String DB_PORT = "3306";
private static final String DB_NAME = "paspa_db";
private static final String DB_USER = "root";
private static final String DB_PASSWORD = ""; // XAMPP's MySQL has no password by default
```
Only change these if you set a MySQL root password or renamed the database.

## 5. Run the app
Run `Login.java` as before (Run button in VS Code, or `java Login`). It loads
users, requests, calendar activities, Book Entity entries, certificates,
service settings, parish settings, and audit history from MySQL. Changes to
those records are saved back to MySQL.

Run it from the project folder, so the app can find its images:
- `logo.png` is the parish logo. It is used in the sidebar and on every
  certificate.
- `diocese_seal.png` is optional. It is the Diocese of Daet coat of arms,
  shown at the top right of the Baptism certificate. If the file isn't there,
  that spot stays empty.
- `church.jpg` is optional. It is the photo used on the login screen.
- You can choose a custom seal from **System Settings**. PaSPA stores that
  image's file path in MySQL, so keep the image at that path. On another
  computer, choose a local copy of the image there as well.

The app also looks in an `IM/` folder next to the `.java` files.

### Backups and restore requests

- **Create Backup Now** writes a SQL dump under `PaSPA Backups` in the current
  user's home folder (for example, `C:\Users\Name\PaSPA Backups` on Windows).
- PaSPA attempts a nightly backup at **2:00 AM local time while the app is
  running**. If PaSPA is closed at that time, it catches up the next time it is
  open after 2:00 AM. This is an app-run backup, not an operating-system job.
- Backups need XAMPP's `mysqldump` program. PaSPA looks for `mysqldump` on
  `PATH`, and also checks the standard XAMPP paths (`C:\xampp\mysql\bin` on
  Windows and `/Applications/XAMPP/xamppfiles/bin` on macOS). If it cannot find
  the program or connect to MySQL, backup creation fails and reports the error
  in a dialog for a manual backup or in the app console for a nightly backup.
- **Restore from Backup** records the selected SQL file and the required reason
  in `backup_requests`, and writes an audit entry. It does **not** execute the
  SQL file or replace the live database. A restore must be carried out
  separately by an administrator after reviewing the request.
- `audit_log` contains read-only history for key actions such as sign-ins,
  request changes, certificate actions, account changes, calendar changes,
  service/system settings, and backup actions. The Activity Logs page filters
  these records and exports the currently shown rows as CSV.

## 6. Retire the .txt files
Once you've clicked around and confirmed appointments, the calendar, login,
and sign-up all work, you can delete `users.txt`, `super_admin_code.txt`,
`registration_recovery.txt`, `login_log.txt`, `appointments.txt`,
`calendar_activities.txt`, and `marriage_records.txt` — nothing in the code
reads or writes them anymore.

## Updating an existing database
Use this if `paspa_db` already exists, for example on a computer that ran an
older version of the app.

1. **Back it up first.** In phpMyAdmin, select `paspa_db`, click **Export**,
   then **Go**. This saves a `.sql` file you can import to undo everything.
2. **Don't import `schema.sql` again.** It adds the old sample requests and
   the two sample calendar activities back in. The calendar ones would be
   duplicated, because that table has no unique key.
3. Just run the new version of the app. On startup it:
   - creates `book_entries`, `certificates` and `certificate_log` if they're
     missing;
   - adds the new columns to `appointments` (`preferred_schedule`,
     `approved_time`, `receipt_date`, `verified_by`, `status_reason`);
   - adds the new columns to `calendar_activities` (`status`, `start_time`,
     `end_time`, `all_day`, `blocking`, `location`, `priests`, `notes`);
   - adds `issuance_id` to `certificates`.
   - adds the Staff Accounts columns to `users` (`employee_id`,
     `full_name`, `position`, `status`, `must_change_password`), and gives
     existing accounts an Employee ID (PDSPA-EMP-001, …), Super Admin first.
   - creates and seeds `service_configs` if missing;
   - creates `audit_log` and `backup_requests` if missing.

   Existing rows are kept. Nothing is deleted or renamed.

The automatic updates use `ADD COLUMN IF NOT EXISTS`. This works on the
MariaDB server that comes with XAMPP. It does **not** work on Oracle MySQL 8.
If you ever move to MySQL 8, create the tables from `schema.sql` there
instead.

## Records that are never deleted
- **`book_entries`:** a correction changes the entry's `status` to
  `Corrected` and adds a line to `corrections`. There is no delete.
- **`certificates`:** there is one row per certificate number, e.g.
  `PdSPA-BAP-2026-0001`.
  - A reprint keeps the same number and increases `reprints`.
  - Voiding sets `status` to `Voided`.
  - The row itself is never removed.
- **`users`:** accounts are never deleted. Deactivate sets `status` to
  `Inactive`, which blocks sign-in; Activate restores it.
- **`certificate_log`:** one line for every issue, reprint and void, with
  who did it, when and the reason. Certificate Issuance reads its history
  from this table.
- **`audit_log`:** append-only entries for key account and records actions.
- **`backup_requests`:** records restore requests and their reasons; it does
  not apply the backup itself.
- **`service_configs`:** editable service configuration. Changes update the
  service settings; these rows are intentionally editable and are not an
  archival record.

Don't delete rows from these tables in phpMyAdmin. They are the parish's
permanent record.

## Notes on table columns
`appointments.txt` had 12 unlabeled `|`-separated fields, so `schema.sql`
names them by position. The app now uses them as follows:

| Column      | `record[...]` | Used as              |
|-------------|---------------|----------------------|
| `detail_4`  | `record[3]`   | Subject / Recipient  |
| `detail_7`  | `record[6]`   | Purpose              |
| `detail_9`  | `record[8]`   | Email                |
| `detail_12` | `record[11]`  | OR No.               |

You can rename these columns if you like. If you do, update the column
list where the app reads and writes `appointments` in `DashboardView.java`
(`queryAppointments()` and `saveAppointmentsToFile()`), and keep the columns
in the same order.
