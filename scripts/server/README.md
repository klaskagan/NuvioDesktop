# Linux server units

Unit files for the headless Linux build server (macbook-server). Nothing here is installed by a
build or a script; install by hand.

## Nightly screenshot verify (Roborazzi, NUVIO-WORK-23)

`nuvio-roborazzi-nightly.timer` runs `nuvio-roborazzi-nightly.service` every night at about 03:30.
The service moves a dedicated detached worktree to the server's `nuvio-redesign` and runs
`scripts/tests/roborazzi-linux.sh` there (Xvfb, shared build lock). Each run writes
`~/nuvio-roborazzi/<timestamp>/summary.txt` (PASS/FAIL per screenshot), the Gradle log and, on a
failure, the compare images in `diffs/`; `~/nuvio-roborazzi/latest` points at the newest run.

Install (once):

```sh
git -C ~/code/Nuvio/NuvioDesktop worktree add --detach ~/code/Nuvio/worktrees/roborazzi-nightly nuvio-redesign
cp ~/code/Nuvio/NuvioDesktop/local.properties ~/code/Nuvio/worktrees/roborazzi-nightly/
mkdir -p ~/.config/systemd/user
cp scripts/server/nuvio-roborazzi-nightly.{service,timer} ~/.config/systemd/user/
systemctl --user daemon-reload
systemctl --user enable --now nuvio-roborazzi-nightly.timer
sudo loginctl enable-linger "$USER"   # user timers run without a login session
```

Check: `systemctl --user list-timers nuvio-roborazzi-nightly.timer`, run once now with
`systemctl --user start nuvio-roborazzi-nightly.service`, then
`cat ~/nuvio-roborazzi/latest/summary.txt` and `journalctl --user -u nuvio-roborazzi-nightly`.

Remove: `systemctl --user disable --now nuvio-roborazzi-nightly.timer`, delete the two files from
`~/.config/systemd/user`, then `git worktree remove ~/code/Nuvio/worktrees/roborazzi-nightly`.
The script deletes run folders older than 30 days.
