# Google Play

The app is `com.harsh.desicrics` in the `musa_fir` developer account.

## Releasing a build

1. Run **Actions › Deploy Android** on `main`. Besides sending the APK to Firebase testers, it keeps the signed bundle as the `desicrics-play-bundle` artifact, with the same version code.
2. In Play Console, open **Test and release**, choose the track, create a release and upload the `.aab`.

A version code can be used once on Play; the workflow's run number gives each build a new one.

## Signing

CI signs with the upload key (`release.keystore`), then Play re-signs with its own app signing key. So a Play install has a different fingerprint from a Firebase one. After the first upload, copy the **app signing key** SHA-1 and SHA-256 from Play Console and add them:

- to the Android app in Firebase (Project settings › Your apps). Without this, Google sign-in fails in Play installs.
- to the server's `ANDROID_SHA256_FINGERPRINTS`, after the ones already there, so links open the app.

## Pages Play links to

Plain files in `web/public`, served by the proxy (and published with it):

| Page | Used for |
|---|---|
| `/privacy` | Privacy policy on the listing and in the app |
| `/delete-account` | Account deletion link in Data safety |
| `/terms` | Terms, linked from sign-in and settings |

Change the privacy policy and the Data safety form together whenever the app collects something new.

## What the forms say

| Form | Answer |
|---|---|
| Ads, advertising ID | None. The manifest removes the advertising ID permissions Firebase Analytics adds. |
| Target audience | 18 and over |
| Government, financial, health | None |
| Data safety | Name, email, phone, user IDs, photos, other user content, app activity, crash logs, diagnostics, device IDs, approximate location (Analytics, from the IP address). Encrypted in transit; deletion on request. |

## Reports

Play requires apps with user content to act on reports. They're in the `reports` table, and the server logs a `Report` warning for each. Check them regularly:

```sql
SELECT * FROM reports ORDER BY created_at DESC;
```

## Listing graphics

`design/play-store/` has the feature graphic and phone screenshots, made from `app/shared/screenshots`. The icon is `design/icons/play_store_icon_512.png`.
