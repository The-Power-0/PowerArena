import argparse
import os
from .config import create_config, load_config
from .server import serve

def main():
    p = argparse.ArgumentParser(prog="powerarena")
    sub = p.add_subparsers(dest="command", required=True)
    init = sub.add_parser("init", help="Create independent configuration and GSI files")
    init.add_argument("--directory", default="config")
    init.add_argument("--server-url", required=True)
    init.add_argument("--names", nargs=2, default=["Player One", "Player Two"])
    init.add_argument("--steamids", nargs=2, required=True)
    init.add_argument("--shared-match", action="store_true",
                      help="Opt in to matching completed-round stats from both players")
    run = sub.add_parser("serve")
    run.add_argument("--config", default=os.getenv("POWERARENA_CONFIG", "config/arena.json"))
    run.add_argument("--host", default=os.getenv("POWERARENA_HOST", "127.0.0.1"))
    run.add_argument("--port", type=int, default=int(os.getenv("POWERARENA_PORT", "8787")))
    args = p.parse_args()
    try:
        if args.command == "init":
            for path in create_config(args.directory, args.server_url, args.names,
                                      args.steamids, args.shared_match):
                print(f"Created {path}")
        else:
            serve(load_config(args.config), args.host, args.port)
    except (OSError, ValueError) as exc:
        p.exit(1, f"PowerArena: {exc}\n")

if __name__ == "__main__":
    main()
