/**
 * Release history for the Android APK.
 *
 * Add a new entry at the top for every published APK, copy the built file to
 * `public/apk/ledger-<version>.apk`, and copy the same file to
 * `public/ledger.apk` so `/ledger.apk` always serves the latest version.
 * The version must match `versionName` in apps/android/app/build.gradle.
 */
export type ApkRelease = {
  version: string;
  versionCode: number;
  builtAt: string;
  sizeBytes: number;
  sha256: string;
  notes: string[];
  /** Versioned file path under public/. */
  href: string;
};

export const apkReleases: ApkRelease[] = [
  {
    version: "0.5.0",
    versionCode: 5,
    builtAt: "2026-12-24",
    sizeBytes: 8099745,
    sha256: "a1da544ce6028d0f3c0ca13830f35e7c8db81d14cfc19315402502d4a8d9ff39",
    notes: [
      "Screens show saved data when the phone has no network.",
      "Saved data is cleared when you sign out or sign in.",
    ],
    href: "/apk/ledger-0.5.0.apk",
  },
  {
    version: "0.4.0",
    versionCode: 4,
    builtAt: "2026-12-22",
    sizeBytes: 8099681,
    sha256: "594f99ca593f01ee163a53a85a2a21149cd21f0658148e995e0d056cf2bfc8b9",
    notes: [
      "Sign out button in the top bar; it clears the session and returns to sign in.",
      "Top bar now sits below the phone status bar.",
    ],
    href: "/apk/ledger-0.4.0.apk",
  },
  {
    version: "0.3.0",
    versionCode: 3,
    builtAt: "2026-12-22",
    sizeBytes: 8097893,
    sha256: "8404e8e2357d7804784999a92a08394abaca4df7ab861bcb2609a9b630ed78a9",
    notes: [
      "Add, edit, delete, and mark transactions as done from the Transactions screen.",
      "Removed the Documentation tab; the guide stays on the website.",
    ],
    href: "/apk/ledger-0.3.0.apk",
  },
  {
    version: "0.2.0",
    versionCode: 2,
    builtAt: "2026-12-22",
    sizeBytes: 8075105,
    sha256: "5c78c8f170e69278e2c6d6bfac49d4770b99c25147273f1296aa6c30f4951a54",
    notes: [
      "Cash-flow graph on the dashboard with All, In, Out, and Net modes.",
      "Spending pie chart with top categories and percentages.",
    ],
    href: "/apk/ledger-0.2.0.apk",
  },
  {
    version: "0.1.0",
    versionCode: 1,
    builtAt: "2026-12-20",
    sizeBytes: 9171435,
    sha256: "68b13465628b4c220fdc2f80a19bf8efb84ac7ee2f3ae746777ea0fa78a3309e",
    notes: [
      "Phone M-Pesa SMS import and transaction categories.",
      "Dashboard, accounts, transactions, reports, and M-Pesa inbox.",
    ],
    href: "/apk/ledger-0.1.0.apk",
  },
];

export const latestApkRelease = apkReleases[0];

export function formatApkSize(bytes: number): string {
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
}

export function formatApkBuiltAt(isoDate: string): string {
  const date = new Date(`${isoDate}T00:00:00Z`);
  return date.toLocaleDateString("en-KE", {
    day: "numeric",
    month: "short",
    year: "numeric",
    timeZone: "UTC",
  });
}
