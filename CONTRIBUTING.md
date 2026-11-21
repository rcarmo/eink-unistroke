# Contributing

Bug reports from real devices are the most useful contribution: most of this keyboard's behaviour depends on tablet firmware that cannot be tested locally. Use the device report issue template and include the app version from the bottom of Setup.

For code changes:

1. Run `make check` and make sure it passes.
2. Add a regression test for a bug fix where Robolectric or the Bun resource tests can express it.
3. Follow the rules in [development](docs/development.md#rules-for-changes).
4. Describe what was tested on a device, if anything, in the pull request.

Contributions are accepted under the GNU General Public License version 3.
