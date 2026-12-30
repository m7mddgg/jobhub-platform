# Security and private data

Please report security issues privately to the maintainer. Use GitHub private vulnerability reporting if enabled. Include synthetic reproduction steps, the affected component and the expected access boundary. Keep real accounts, session headers, passwords, JWTs, CSRF tokens and CVs out of reports.

## Before sharing a change

- Review the exact file list and diff. Keep local databases, exports, PDFs, environment files, logs, build outputs, dependency folders and credentials out of source control.
- Use only reserved examples or blank values in example configuration. Populate secrets at the Java host. Treat every value in a browser bundle as public.
- Run isolated checks before publishing. The manual GitHub workflow needs only read access to repository contents.
- If an exposed credential is discovered, revoke it, rotate any related secrets and review access logs. Removing a file from the latest commit does not remove its history.
- When moving beyond a private preview, review rate limits, abuse controls, PDF scanning, retention, backup encryption and account recovery with the operator. Do not use production data for previews.
