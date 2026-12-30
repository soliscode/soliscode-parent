# Copyright 2025 Evan Bergstrom
# SPDX-License-Identifier: Apache-2.0

"""Runs a command under an exclusive lock of a file, which the operating system releases when the command ends.

Added in #43 for verify.sh, whose check of a tree's record and its write must be one step across the clone's
worktrees (docs/design/reference/categories.md, section 4). The lock is fcntl.flock on the file, taken here and kept
across os.execvp, so that it lasts exactly as long as the command and no lock outlives a killed run: there is no PID
to check and no stale lock to take over.

Usage: python3 -I scripts/lib/with_lock.py [--timeout SECONDS] <lock file> <command> [<argument>...]

Exits 75 (EX_TEMPFAIL) if the lock is not had within the timeout (60 seconds by default), else with the command's
status.
"""

import fcntl
import os
import sys
import time

USAGE = "usage: with_lock.py [--timeout SECONDS] <lock file> <command> [<argument>...]"


def main(argv: list[str]) -> None:
    timeout = 60.0
    if len(argv) >= 2 and argv[0] == "--timeout":
        timeout = float(argv[1])
        argv = argv[2:]
    if len(argv) < 2:
        sys.exit(USAGE)
    path, command = argv[0], argv[1:]
    descriptor = os.open(path, os.O_RDWR | os.O_CREAT, 0o644)
    deadline = time.monotonic() + timeout
    while True:
        try:
            fcntl.flock(descriptor, fcntl.LOCK_EX | fcntl.LOCK_NB)
            break
        except BlockingIOError:
            if time.monotonic() >= deadline:
                print(f"with_lock.py: {path} is held by another process after {timeout:g} seconds", file=sys.stderr)
                sys.exit(75)
            time.sleep(0.1)
    # The locked descriptor stays open in the command, which inherits it, and the lock with it.
    os.set_inheritable(descriptor, True)
    try:
        os.execvp(command[0], command)
    except OSError as error:
        print(f"with_lock.py: cannot run {command[0]}: {error}", file=sys.stderr)
        sys.exit(127)


if __name__ == "__main__":
    main(sys.argv[1:])
