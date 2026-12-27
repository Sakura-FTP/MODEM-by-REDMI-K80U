# USB Modem Manager — Redmi K80 Ultra

A root-assisted, **read-only first** diagnostic app for the Redmi K80 Ultra (dali / MT6991).

## Current scope
- Detect root availability and basic device identity.
- Inspect USB gadget state, available ConfigFS functions, ACM device nodes, USB rawbulk nodes and PPP kernel configuration.
- Export a diagnostic report.
- No USB gadget switching, property writes, rawbulk writes, module loading, or PPP dialing is performed in this first version.

## Build
GitHub Actions builds a debug APK on pushes to `main`. Download it from the workflow run's **Artifacts** section.

## Safety
USB composition changes can disconnect ADB or leave the device in an unexpected state. Do not enable modem mode until the exact vendor init sequence, rawbulk data path and asynchronous PPP support have been verified on-device.
