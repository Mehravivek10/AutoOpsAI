#!/usr/bin/env python3
"""Issue a single-use invitation using the operator's psql connection settings."""

import argparse
import base64
import hashlib
import secrets
import subprocess
import sys


def issue():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("username", help="Exact username the recipient must use")
    parser.add_argument("--hours", type=int, default=24, choices=range(1, 169), metavar="1–168")
    args = parser.parse_args()
    if not args.username.strip() or len(args.username) > 150:
        parser.error("username must contain between 1 and 150 characters")
    if not sys.stdout.isatty():
        parser.error("run in an interactive terminal to receive the invitation code")

    code = secrets.token_hex(32)
    digest = base64.urlsafe_b64encode(hashlib.sha256(code.encode()).digest()).decode().rstrip("=")
    subprocess.run(
        [
            "psql", "-Xq", "-v", "ON_ERROR_STOP=1",
            "-v", f"username={args.username}", "-v", f"digest={digest}", "-v", f"hours={args.hours}",
        ],
        input="""INSERT INTO beta_invitations (token_digest, username, expires_at)
                  VALUES (:'digest', :'username', CURRENT_TIMESTAMP + make_interval(hours => :'hours'::int));
              """,
        text=True, check=True,
    )
    print(f"Invitation code for {args.username!r}, valid for {args.hours} hours:")
    print(code)


if __name__ == "__main__":
    issue()
