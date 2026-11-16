# MySQL connection

The backend reads its connection settings from `DB_URL`, `DB_USERNAME`, and
`DB_PASSWORD`. The default URL targets the local `ajliin_management` database.
Use a MySQL account that is permitted to connect to that database from
`localhost`.

In PowerShell, set the variables in the same terminal session used to start
Maven. Enter the password at the prompt; do not put credentials in source files
or commit them:

```powershell
$env:DB_URL = "jdbc:mysql://127.0.0.1:3306/ajliin_management?useSSL=false&serverTimezone=UTC&allowPublicKeyRetrieval=true&characterEncoding=utf8"
$env:DB_USERNAME = Read-Host "MySQL username"
$securePassword = Read-Host "MySQL password" -AsSecureString
$env:DB_PASSWORD = [System.Net.NetworkCredential]::new("", $securePassword).Password
.\mvnw.cmd spring-boot:run
```

If MySQL reports `Access denied`, verify the username, password, and the
account's host permissions. If the database does not exist, create it and grant
the application account access using a MySQL administrator account.

For a new empty database, start the application and let Flyway apply V14 onward;
do not also import `schema.sql`. Existing complete legacy installations without
Flyway history are baselined at version 14 and receive newer migrations on startup. Access tokens last 15
minutes and refresh tokens last 7 days by default; override with
`JWT_ACCESS_TTL_MS` and `JWT_REFRESH_TTL_MS` when needed.
