#!/bin/sh
set -eu

SCRIPT_DIR=$(CDPATH= cd "$(dirname "$0")" && pwd)
ROOT_DIR=$(CDPATH= cd "$SCRIPT_DIR/.." && pwd)
BUILD_DIR=${BUILD_DIR:-"$ROOT_DIR/out"}
JAVA=${JAVA:-java}
JAVAC=${JAVAC:-javac}

usage() {
    cat <<'EOF'
Usage:
  scripts/run.sh server [port]
  scripts/run.sh client <server_ip> <port> <function_id> <arg> [arg...]

The server defaults to port 5000. Set JAVA, JAVAC, or BUILD_DIR to override
the Java commands or compiled class directory.
EOF
}

if [ "$#" -eq 0 ]; then
    usage >&2
    exit 2
fi

mode=$1
shift

case "$mode" in
    server)
        if [ "$#" -gt 1 ]; then
            usage >&2
            exit 2
        fi
        port=${1:-5000}
        ;;
    client)
        if [ "$#" -lt 4 ]; then
            usage >&2
            exit 2
        fi
        ;;
    *)
        usage >&2
        exit 2
        ;;
esac

mkdir -p "$BUILD_DIR"
"$JAVAC" -d "$BUILD_DIR" "$ROOT_DIR"/src/*.java

case "$mode" in
    server)
        exec "$JAVA" -cp "$BUILD_DIR" Server "$port"
        ;;
    client)
        exec "$JAVA" -cp "$BUILD_DIR" Client "$@"
        ;;
esac
