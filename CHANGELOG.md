# Changelog

## [Unreleased]

### Added

- Pull requests to main build HMS 4.13 and 4.14, run the filesystem tests and
  verify a fresh DSS output from an offline Muncie simulation for each image.

- Optional payload attributes `mount-dir` and `working-dir` select model and scratch
  directories. Explicitly setting both to the same directory enables in-place
  execution, which can modify source files and produce different results on retry.

### Fixed

- Run each payload in a fresh working copy by default to preserve mounted models and prevent
  retries from publishing previous payload outputs ([#28](https://github.com/USACE-Cloud-Compute/hms-runner/issues/28)).
  Declare output templates as inputs and use separate storage destinations for results.
