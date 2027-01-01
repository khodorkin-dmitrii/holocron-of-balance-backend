# MongoDB Android/Desktop smoke — 2027-01-01

## Environment and scope

An installed Android client on a physical phone (Android 17), the running Windows Desktop client, and the existing MongoDB 8.0.17 Compose backend. No APK installation, client source change or client rebuild was needed. Server URL was changed through each client's Favorites screen.

The journey first used a separate MongoDB LAN port 18081 while PostgreSQL remained on 8080. Both clients used the Windows host's LAN IPv4; Android's `127.0.0.1` would refer to the phone. Actual LAN addresses and device serials stay outside version control.

The MongoDB and PostgreSQL sets were saved separately in ignored local JSON files. MongoDB initially contained four favorites. The selected test key `film/3` (Return of the Jedi) was absent. Only that newly created test key was removed.

## Results

### Connect both clients to MongoDB — passed

- Android: opened Favorites, edited the focused Server URL field and selected Save server. The current favorites loaded without an error.
- Windows: used the Favorites Server URL field and Save server, then observed the same four records.

### Add on Android — passed

- Opened Return of the Jedi from the Films catalog.
- Tapped Add to favorites using ADB input at the control's observed coordinates.
- Android accessibility state changed to checked / Remove from favorites.
- MongoDB HTTP GET returned five favorites including `film/3`.
- A read-only MongoDB query confirmed exactly one test document with BSON `long` entityId.

### Refresh on Windows — passed

- Selected Refresh in the native Windows client using the observed window screenshot.
- Return of the Jedi appeared in Favorites. This step used the client UI, not an API write or direct database change.

### Delete on Windows and refresh on Android — passed

- Selected Remove on the test film's row in the Windows client.
- MongoDB HTTP GET returned four records and no `film/3`.
- Selected Refresh favorites on Android.
- Android changed the dossier control back to unchecked / Add to favorites.

### Preserve original data — passed

- Compared MongoDB's final identity set with its own pre-test snapshot: the same four original favorites remained.
- Compared PostgreSQL with its separate pre-test snapshot: unchanged.
- Explicit string arrays were used for the PowerShell HashSet set comparison. Counts alone were not used as proof of equality.

## Promotion to the primary endpoint

After the successful journey the user requested MongoDB as the only implementation. The same MongoDB volume was retained and its API moved to the former primary LAN port 8080. The favorite set was compared before/after the port change and remained identical (four records).

Both clients were then saved back to `http://<Windows-IPv4>:8080` and successfully loaded Favorites. The add/refresh/delete/refresh journey above was performed on MongoDB before promotion; the post-promotion checks verified the primary URL and reads in both clients without claiming a second full journey.

The old PostgreSQL containers, network and tagged application/database images were removed. Its named data volume was retained as an offline backup; it is not a running second implementation. Compose now has one stable project name, `holocron-mongodb`, and the default ignored `.env` contains the existing MongoDB credentials.

## Limits

This is a minimal physical-client synchronization smoke, not a complete client regression, offline/conflict test or multi-user authentication test. Both clients remain configured to the primary MongoDB endpoint. No user favorite was removed by the test.
