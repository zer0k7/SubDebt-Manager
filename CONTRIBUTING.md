# Contributing to SubDebt

Choose the affected app first. Stable Android lives in the Expo tree. The native preview lives under native/android and core. Include the channel in issues and pull requests.

1. Search existing issues. For a larger change, describe the user problem and a short example before writing code.
2. Work on a focused branch. Preserve unrelated local edits. Keep private device files, local paths, keys, screenshots with real records and database exports out of the change.
3. Keep financial calculations in the existing domain layer. Use integer minor units and the project's date and currency rules. Give a failing example and the expected total for any accounting fix.
4. For a UI change, show the affected screen using synthetic data, including narrow width and larger text. Describe behavior with a keyboard, TalkBack and reduced effects where relevant.
5. For storage changes document migration, interruption and recovery behavior. For new dependencies include their license and build impact.
6. Open a pull request with the reason, implementation, verification and remaining gaps. Mark checks you could not run. The main CI workflow starts after a main-branch push. Never publish a release to test a contribution.

See [development](docs/DEVELOPMENT.md), [community standards](CODE_OF_CONDUCT.md) and [security reporting](SECURITY.md). Contributions follow the existing [MIT license](LICENSE).
