# Changelog

## [Unreleased]

### Fixed

- Report runner configuration errors with status 2, input copy failures with
  status 3 and socket timeouts with status 4. Check the output store before upload.
- Validate required simulation, forecast and excess precipitation export strings
  before opening the HMS project. Close the project even if computation fails.

### Added

- Pull requests targeting `main` and pushes to `main` build HMS 4.13 and 4.14,
  run JUnit filesystem and failure-handling tests, and check Docker exit codes
  and fresh DSS output with the offline Muncie fixture.

- Optional payload attributes `mount-dir` and `working-dir` select model and scratch
  directories. Explicitly setting both to the same directory enables in-place
  execution, which can modify source files and produce different results on retry.

### Fixed

- Run each payload in a fresh working copy by default to preserve mounted models and prevent
  retries from publishing previous payload outputs ([#28](https://github.com/USACE-Cloud-Compute/hms-runner/issues/28)).
  Declare output templates as inputs and use separate storage destinations for results.
