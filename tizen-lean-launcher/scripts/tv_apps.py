#!/usr/bin/env python3
"""List the apps installed on a Samsung TV over the local network.

Useful for checking what the TV ships with, and for finding the IDs of
apps you want to pin or hide.

    pip install samsungtvws
    python3 scripts/tv_apps.py 192.168.1.50            # list apps
    python3 scripts/tv_apps.py 192.168.1.50 --launch ID # launch one

The first run makes the TV ask you to allow the connection: accept it on
screen with the remote. A token is saved next to this script so the TV
asks only once.
"""
import argparse
import os
import sys

try:
    from samsungtvws import SamsungTVWS
except ImportError:
    sys.exit("Missing dependency: pip install samsungtvws")


def main() -> None:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("host", help="TV IP address (TV: Settings > General > Network > Network Status)")
    ap.add_argument("--launch", metavar="APP_ID", help="launch this app instead of listing")
    args = ap.parse_args()

    token_file = os.path.join(os.path.dirname(os.path.abspath(__file__)), ".tv-token")
    tv = SamsungTVWS(host=args.host, port=8002, token_file=token_file, name="LeanLauncher")

    if args.launch:
        tv.run_app(args.launch)
        print(f"Launched {args.launch}")
        return

    apps = tv.app_list() or []
    apps.sort(key=lambda a: a.get("name", "").lower())
    width = max((len(a.get("name", "")) for a in apps), default=10)
    for a in apps:
        print(f"{a.get('name', ''):<{width}}  {a.get('appId', '')}")
    print(f"\n{len(apps)} apps")


if __name__ == "__main__":
    main()
