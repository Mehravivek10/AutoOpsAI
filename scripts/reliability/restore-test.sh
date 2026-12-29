#!/bin/bash
set -euo pipefail
umask 077
cd "$(dirname "$0")"
root=$(mktemp -d /tmp/ops-restore.XXXXXXXX)
echo "Private drill directory: $root"
archive=$(python3 recovery.py backup "$1" "$root/archives")
python3 recovery.py verify "$archive"
initdb --no-locale --encoding=UTF8 --auth-local=trust --auth-host=reject -D "$root/pg" >"$root/init.log"
pg_ctl -D "$root/pg" -l "$root/server.log" -o "-k $root -c listen_addresses='' -p 55490" -w start
trap 'pg_ctl -D "$root/pg" -m fast -w stop' EXIT
unset PGSERVICE PGHOSTADDR
export PGHOST="$root" PGPORT=55490
python3 recovery.py restore "$archive"
python3 - "$archive" <<'PY'
import json,sys
with open(sys.argv[1]+'/manifest.json') as f:
    data=json.load(f)
print({k:v[0] for k,v in data['tables'].items() if k in ('users','organizations','projects','environments','catalog_services','resources','metrics','monitor_incidents','monitor_runs','incident_events')})
PY
