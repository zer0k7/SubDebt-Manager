# Cloud Backup Setup Guide

This guide explains exactly what to do to make real cloud backup work in SubDebt Manager. Do the steps in order. Everything below is one-time setup.

The app supports four providers:

| Provider | What you need | Difficulty |
| :--- | :--- | :--- |
| Google Drive | A Google Cloud OAuth client ID | Medium |
| Dropbox | A Dropbox app key | Easy |
| OneDrive | An Azure/Microsoft app client ID | Medium |
| WebDAV (Nextcloud, pCloud, self-hosted) | Nothing. User enters server, username, app password in the app | Zero setup |

WebDAV works out of the box with no keys. Do the others if you want those providers to appear as connectable.

---

## Step 1: Google Drive

### 1.1 Create the project

1. Open `https://console.cloud.google.com/` and sign in with any Google account.
2. Click the project dropdown at the top left, then click **New Project**.
3. Name it `SubDebt` and click **Create**.
4. When it finishes, select the `SubDebt` project from the same dropdown.

### 1.2 Enable the Drive API

1. In the left sidebar go to **APIs & Services**, then **Library**.
2. Search for `Google Drive API`.
3. Click it, then click **Enable**.

### 1.3 Configure the OAuth consent screen

1. Go to **APIs & Services**, then **OAuth consent screen**.
2. Choose **External** and click **Create**.
3. Fill in only these fields:
   - App name: `SubDebt`
   - User support email: your email
   - Developer contact email: your email
4. Click **Save and Continue** through the Scopes and Test users pages. You do not need to add scopes or test users here.
5. Leave the app in **Testing** mode. That is fine for your own account. To let any user connect, click **Publish App** later.

### 1.4 Create Android OAuth Clients + Web Client

1. Go to **Google Auth Platform**, then **Clients**.
2. Create **Android** OAuth clients for `com.subdebt.app` with your Upload/GitHub APK SHA-1, Play Store Classical SHA-1, and Play Store Post-Quantum SHA-1.
3. Create **Web application** OAuth client (`SubDebt Web Client`) and copy its **Client ID**.

### 1.5 Add the Web Client ID

Local development: put the Web Client ID in the `.env` file in the project root:

```
EXPO_PUBLIC_GOOGLE_CLIENT_ID=1234567890-abc123xyz.apps.googleusercontent.com
```

CI build: add a GitHub secret `EXPO_PUBLIC_GOOGLE_CLIENT_ID` with the Web Client ID.

---

## Step 2: Dropbox

### 2.1 Create the app

1. Open `https://www.dropbox.com/developers/apps` and sign in.
2. Click **Create app**.
3. Choose:
   - API: **Scoped access**
   - Access type: **App folder** (recommended, private `Apps/SubDebt` folder) or **Full Dropbox**
   - Name: `SubDebt Backup`
4. Click **Create app**.

### 2.2 Set permissions

1. Open the app, go to the **Permissions** tab.
2. Tick these scopes:
   - `files.content.write`
   - `files.content.read`
3. Click **Submit**.

### 2.3 Add the redirect URI

1. Go to the **Settings** tab of the same app.
2. Under **OAuth 2**, in **Redirect URIs**, add exactly:

```
subdebt://oauth2redirect
```

3. Click **Add**.

### 2.4 Add the key

Copy the **App key** from the Settings tab. It looks like `abcd1234efgh5678`.

Local `.env`:

```
EXPO_PUBLIC_DROPBOX_APP_KEY=abcd1234efgh5678
```

GitHub secret:

- Name: `EXPO_PUBLIC_DROPBOX_APP_KEY`
- Value: the app key

---

## Step 3: OneDrive (Microsoft)

### 3.1 Register the app

1. Open `https://portal.azure.com/` and sign in with a Microsoft account.
2. Search for **App registrations** and open it.
3. Click **New registration**.
4. Fill in:
   - Name: `SubDebt Backup`
   - Supported account types: **Personal Microsoft accounts only** (simplest for consumer OneDrive). Use "Personal and work" only if you also want business OneDrive.
   - Redirect URI: select platform **Mobile and desktop applications** and enter `subdebt://oauth2redirect`
5. Click **Register**.

### 3.2 Get the client ID

1. On the app overview page, copy **Application (client) ID**. It looks like a GUID: `11111111-2222-3333-4444-555555555555`.
2. No client secret is needed. This flow uses PKCE, which is secret-less by design.

### 3.3 Set API permissions

1. In the app, go to **API permissions**.
2. Click **Add a permission**, choose **Microsoft Graph**, then **Delegated permissions**.
3. Add:
   - `Files.ReadWrite.AppFolder`
   - `User.Read`
   - `offline_access`
4. Click **Add permissions**. No admin consent is required for these.

### 3.4 Add the key

Local `.env`:

```
EXPO_PUBLIC_ONEDRIVE_CLIENT_ID=11111111-2222-3333-4444-555555555555
```

GitHub secret:

- Name: `EXPO_PUBLIC_ONEDRIVE_CLIENT_ID`
- Value: the client ID

---

## Step 4: Wire the keys into the CI build

The GitHub workflow currently injects only two environment variables. Add the three new ones.

1. Open `.github/workflows/build.yml`.
2. Find the step named **Inject Environment Variables** and make it look like this:

```yaml
      - name: Inject Environment Variables
        run: |
          echo "EXPO_PUBLIC_APTABASE_APP_KEY=${{ secrets.EXPO_PUBLIC_APTABASE_APP_KEY }}" >> .env
          echo "EXPO_PUBLIC_EXCHANGE_RATE_API_KEY=${{ secrets.EXPO_PUBLIC_EXCHANGE_RATE_API_KEY }}" >> .env
          echo "EXPO_PUBLIC_GOOGLE_CLIENT_ID=${{ secrets.EXPO_PUBLIC_GOOGLE_CLIENT_ID }}" >> .env
          echo "EXPO_PUBLIC_DROPBOX_APP_KEY=${{ secrets.EXPO_PUBLIC_DROPBOX_APP_KEY }}" >> .env
          echo "EXPO_PUBLIC_ONEDRIVE_CLIENT_ID=${{ secrets.EXPO_PUBLIC_ONEDRIVE_CLIENT_ID }}" >> .env
```

3. Also do the same addition in the two places in that workflow where `env:` blocks pass variables to the **Prebuild** step and the **Build** step. Add the three new lines to each:

```yaml
          EXPO_PUBLIC_GOOGLE_CLIENT_ID: ${{ secrets.EXPO_PUBLIC_GOOGLE_CLIENT_ID }}
          EXPO_PUBLIC_DROPBOX_APP_KEY: ${{ secrets.EXPO_PUBLIC_DROPBOX_APP_KEY }}
          EXPO_PUBLIC_ONEDRIVE_CLIENT_ID: ${{ secrets.EXPO_PUBLIC_ONEDRIVE_CLIENT_ID }}
```

---

## Step 5: Verify it works

1. Build and install the app (CI release APK or dev run).
2. Open **Settings**, then tap **Cloud Backup & Sync**.
3. Provider cards for Google Drive, Dropbox, and OneDrive should show a **Connect** button now. Missing keys show **Setup Required** instead.
4. Tap **Connect** on one provider, complete the browser sign-in, and you land back in the app as Connected.
5. Tap **Back Up Now**. A file named `SubDebt_CloudBackup_<date>.json` appears in the list.
6. Check the file exists in the provider:
   - Google Drive: settings gear in Drive web, tick "Show hidden app data", open the hidden app data folder.
   - Dropbox: `Apps/SubDebt Backup/SubDebt Backups` (or root `/SubDebt Backups` if you chose Full Dropbox).
   - OneDrive: `Apps/SubDebt Backup` folder.
7. Tap restore on the backup and confirm your data merges correctly.

---

## Step 6: WebDAV (no setup needed)

For Nextcloud, pCloud, or any self-hosted WebDAV:

1. Get the WebDAV base URL of your server. Examples:
   - Nextcloud: `https://your-server.com/remote.php/dav/files/<your-username>/`
   - pCloud: `https://webdav.pcloud.com/`
2. Create an **app password** in the provider (Nextcloud: Settings, Security, Devices and sessions, Create new app password). Never use your main login password.
3. In the app, Cloud Backup screen, WebDAV card, enter server URL, username, app password, then **Connect Server**.

---

## Troubleshooting

| Problem | Fix |
| :--- | :--- |
| Provider card says Setup Required | The env key is missing from `.env` locally or from GitHub secrets for CI builds |
| Google sign-in says redirect mismatch | The OAuth client type must be **Android** with package `com.subdebt.app`. Do not create a Web client |
| Google returns `access_denied` | App is in Testing mode. Add your Google account under OAuth consent screen, Test users |
| Dropbox sign-in fails at start | Redirect URI `subdebt://oauth2redirect` missing or has a typo in app settings |
| OneDrive says invalid client | Redirect platform must be **Mobile and desktop applications**, not Web |
| Restore says encrypted, set master password | The backup was encrypted. Set the same master password in Settings first, then restore |
| WebDAV 401 error | Use the app password, not the account password |
| Tokens stopped working months later | Reconnect the account from the Cloud Backup screen. Sessions refresh automatically until revoked |
