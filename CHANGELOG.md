# Changelog

## [Unreleased]

### Fixed

- Preserve mounted model files during startup ([#28](https://github.com/USACE-Cloud-Compute/hms-runner/issues/28)).
  The runner creates a missing model directory and rejects blank names, path components and symbolic link targets.
