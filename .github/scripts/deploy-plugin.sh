#!/usr/bin/env bash
# Deploys one plugin jar to the production server over SFTP without ever overwriting a jar the
# server has loaded.
#
#   deploy-plugin.sh <PluginName> <path/to/built.jar>
#
# - Older versioned jars of the plugin (e.g. Name-1.0.12.jar) are removed from plugins/.
# - If plugins/<Name>.jar already exists, the new jar is uploaded to plugins/update/<Name>.jar.
#   Paper swaps it in (deleting the old jar) the next time the server starts.
# - Otherwise (first install) the jar is uploaded straight to plugins/<Name>.jar.
# - The plugin merges new config options into the existing config.yml when it starts.
#
# Required environment: SFTP_URL, SFTP_USERNAME, SFTP_PASSWORD; optional SFTP_PORT (default 22).
set -euo pipefail

name="${1:?plugin name}"
jar="${2:?jar path}"
: "${SFTP_URL:?}" "${SFTP_USERNAME:?}" "${SFTP_PASSWORD:?}"
[ -f "$jar" ] || { echo "::error::$jar not found"; exit 1; }

export LFTP_PASSWORD="$SFTP_PASSWORD"
run_lftp() {
  lftp -u "$SFTP_USERNAME" -p "${SFTP_PORT:-22}" "sftp://${SFTP_URL}" -e \
    "set sftp:auto-confirm yes; set net:max-retries 3; set net:timeout 30; set cmd:fail-exit yes; $1; bye"
}

lower() { printf '%s' "$1" | tr '[:upper:]' '[:lower:]'; }
name_lc="$(lower "$name")"

mapfile -t listing < <(run_lftp "cd plugins; cls -1" | sed 's#/$##; s#.*/##')

exact=""
stale=()
for f in "${listing[@]}"; do
  f_lc="$(lower "$f")"
  if [ "$f_lc" = "${name_lc}.jar" ]; then
    exact="$f"
  elif [[ "$f_lc" =~ ^${name_lc}[-_.]v?[0-9].*\.jar$ ]]; then
    stale+=("$f")
  fi
done

cmds="cd plugins"
for f in "${stale[@]}"; do
  echo "Removing old version: plugins/$f"
  cmds+="; rm -f \"$f\""
done

if [ -n "$exact" ]; then
  echo "Existing plugins/$exact found: staging update in plugins/update/ (applied on next restart)"
  cmds+="; mkdir -p update; put \"$jar\" -o \"update/$exact\""
  verify_dir="plugins/update"; verify_name="$exact"
else
  echo "No existing jar: installing plugins/$name.jar"
  cmds+="; put \"$jar\" -o \"$name.jar\""
  verify_dir="plugins"; verify_name="$name.jar"
fi

run_lftp "$cmds"

if ! run_lftp "cd $verify_dir; cls -1" | sed 's#.*/##' | grep -qx "$verify_name"; then
  echo "::error::$verify_name missing from $verify_dir after upload"
  exit 1
fi
echo "Deployed $jar -> $verify_dir/$verify_name"
