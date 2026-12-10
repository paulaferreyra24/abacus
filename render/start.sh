#!/bin/sh
# Runs the API and Caddy side by side. If either stops, the container exits and Render starts
# it again.
set -eu

# DATABASE_URL is a libpq address, postgresql://user:password@host[:port]/database?options,
# as Neon shows it. The API wants a JDBC URL and the credentials apart.
: "${DATABASE_URL:?set DATABASE_URL to the PostgreSQL connection string}"
url=$(printf '%s' "$DATABASE_URL" | sed 's/-pooler\././')
rest=${url#*://}
credentials=${rest%%@*}
address=${rest#*@}
case "$url" in
*sslmode=disable*) ssl=disable ;;
*) ssl=require ;;
esac
export ABACUS_DB_USER="${credentials%%:*}"
export ABACUS_DB_PASSWORD="${credentials#*:}"
export ABACUS_DB_URL="jdbc:postgresql://${address%%\?*}?sslmode=$ssl"

# 512 MB in all: about half for the heap, the rest for the JVM itself and Caddy. The serial
# collector and the C1 compiler start faster on a fraction of a CPU.
java -XX:MaxRAMPercentage=50 -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -Xss512k \
	-Dserver.address=127.0.0.1 -Dserver.port=8080 -jar app.jar &
api=$!
caddy run --config /etc/caddy/Caddyfile --adapter caddyfile &
caddy=$!

trap 'kill "$api" "$caddy" 2>/dev/null; exit 0' TERM INT
while kill -0 "$api" 2>/dev/null && kill -0 "$caddy" 2>/dev/null; do
	sleep 2
done
echo "start.sh: a process stopped, exiting" >&2
kill "$api" "$caddy" 2>/dev/null || true
exit 1
