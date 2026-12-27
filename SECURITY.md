# Security policy

## Supported versions

GitDive is at 1.0.0. Fixes go into the latest version on `main`; older builds are not supported.

## Reporting a vulnerability

Please do not open a public issue for a security problem.

Use GitHub's private reporting: open the repository's **Security** tab and choose **Report a vulnerability**. That creates a private advisory that only the maintainers can see.

If private reporting is not available to you, open an issue that says only that you would like a private channel for a security report, with no technical details, and a maintainer will follow up.

Include what you can: the affected version, your Android version, steps to reproduce, and what an attacker could do. A proof of concept helps but is not required.

## Scope

Worth reporting:

- Anything that lets a downloaded file be installed or opened without the user's confirmation.
- A download URL or asset that GitDive treats as safe when it is not, including redirects.
- Leakage of the saved personal access token, or of favourites, recent searches and download records.
- A crash or code path reachable from repository data, release assets or README content controlled by a third party.

## What to expect

This is a single-maintainer project, so a reply may take a few days. You will get an acknowledgement, an assessment, and credit in the release notes if you want it.
