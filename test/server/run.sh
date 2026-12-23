#!/usr/bin/env bash
# Performs rites on real Paper servers. See README.md in this folder.
set -euo pipefail

if [[ "${MINECRAFT_EULA:-}" != "true" ]]; then
  echo "Set MINECRAFT_EULA=true to accept the Minecraft EULA (https://aka.ms/MinecraftEULA)." >&2
  exit 1
fi

here="$(cd "$(dirname "$0")" && pwd)"
root="$(cd "$here/../.." && pwd)"
versions=("$@")
[[ ${#versions[@]} -gt 0 ]] || versions=(26.3 26.4.1)

"$root/gradlew" -p "$root" --quiet clean jar
plugin="$(ls "$root"/build/libs/rites-*.jar)"

# Tests one version. Prints its results, and fails if any scenario did.
test_version() {
  local version="$1" port="$2" failed=0 work build libraries boot
  work="$here/work/$version"
  mkdir -p "$work"
  if [[ ! -f "$work/paper.jar" ]]; then
    build="$(curl -fsS "https://fill.papermc.io/v3/projects/paper/versions/$version/builds/latest")"
    curl -fsS -o "$work/paper.jar.part" "$(jq -r '.downloads["server:default"].url' <<<"$build")"
    echo "$(jq -r '.downloads["server:default"].checksums.sha256' <<<"$build")  $work/paper.jar.part" | sha256sum --check --quiet
    mv "$work/paper.jar.part" "$work/paper.jar"
  fi
  (cd "$work" && java -Dpaperclip.patchonly=true -jar paper.jar >/dev/null)

  rm -rf "${work:?}/world" "${work:?}/plugins" "${work:?}/classes"
  rm -f "${work:?}/second-boot" "${work:?}/console.log"
  mkdir -p "$work/plugins" "$work/classes"
  libraries="$(find "$work/libraries" "$work/versions" -name '*.jar' | tr '\n' ':')"
  javac -nowarn -d "$work/classes" -cp "$libraries$plugin" "$here"/src/ritestest/*.java
  cp "$here/src/paper-plugin.yml" "$work/classes/"
  jar --create --file "$work/plugins/ritestest.jar" -C "$work/classes" .
  cp "$plugin" "$work/plugins/"

  echo "eula=true" > "$work/eula.txt"
  cat > "$work/server.properties" <<PROPERTIES
server-ip=127.0.0.1
server-port=$port
level-type=minecraft\:flat
generator-settings={"biome"\:"minecraft\:plains","layers"\:[{"block"\:"minecraft\:bedrock","height"\:1},{"block"\:"minecraft\:dirt","height"\:2},{"block"\:"minecraft\:grass_block","height"\:1}]}
generate-structures=false
spawn-monsters=false
spawn-protection=0
difficulty=easy
view-distance=4
simulation-distance=4
PROPERTIES

  # The second boot checks what a restart leaves behind.
  for boot in 1 2; do
    rm -f "${work:?}/results.txt"
    # Input that never ends: at end of file the console prints prompts forever.
    (cd "$work" && timeout 600 java -Xmx2G -jar paper.jar --nogui 0<> <(:) >>console.log 2>&1) || true
    if [[ ! -f "$work/results.txt" ]]; then
      echo "$version boot $boot: no results, see $work/console.log"
      return 1
    fi
    sed "s/^/$version /" "$work/results.txt"
    ! grep -q '^FAIL' "$work/results.txt" || failed=1
  done
  if grep -E 'ERROR|Exception' "$work/console.log"; then
    echo "$version: errors in the console"
    failed=1
  fi
  return "$failed"
}

# The versions run side by side, each on its own port. Results are printed in order once they are in.
mkdir -p "$here/work"
pids=()
for i in "${!versions[@]}"; do
  test_version "${versions[$i]}" "$((${PORT:-25597} + i))" >"$here/work/${versions[$i]}.log" 2>&1 &
  pids+=("$!")
done
failed=0
for i in "${!versions[@]}"; do
  wait "${pids[$i]}" || failed=1
  cat "$here/work/${versions[$i]}.log"
done
exit "$failed"
