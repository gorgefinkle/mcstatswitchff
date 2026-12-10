#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."

SERVER_DIR="runs/server"
CLIENT_DIR="runs/client"
SERVER_LOG="$SERVER_DIR/logs/latest.log"
SERVER_CONSOLE="build/reports/freakyfriday/connected-server-console.log"
CLIENT_CONSOLE="build/reports/freakyfriday/connected-client-console.log"
mkdir -p "$SERVER_DIR" "$CLIENT_DIR" "$(dirname "$SERVER_CONSOLE")"
printf 'eula=true\n' > "$SERVER_DIR/eula.txt"
cat > "$SERVER_DIR/server.properties" <<'EOF'
server-port=25565
online-mode=false
difficulty=normal
spawn-monsters=false
spawn-animals=false
doMobSpawning=false
enable-rcon=true
rcon.password=ff-connected-client
rcon.port=25575
broadcast-console-to-ops=false
view-distance=8
simulation-distance=8
allow-flight=true
pause-when-empty-seconds=0
EOF
rm -f "$SERVER_LOG" "$SERVER_CONSOLE" "$CLIENT_CONSOLE"

JAVA_TOOL_OPTIONS="-Dfreakyfriday.ci.bookInteractionTrace=true" timeout --signal=INT --kill-after=25s 300s ./gradlew runServer --no-daemon --console=plain >"$SERVER_CONSOLE" 2>&1 &
SERVER_PID=$!
CLIENT_PID=""
cleanup() {
  if [[ -n "$CLIENT_PID" ]] && kill -0 "$CLIENT_PID" 2>/dev/null; then
    kill -INT "$CLIENT_PID" 2>/dev/null || true
    sleep 2
    kill -KILL "$CLIENT_PID" 2>/dev/null || true
  fi
  if kill -0 "$SERVER_PID" 2>/dev/null; then
    kill -INT "$SERVER_PID" 2>/dev/null || true
    sleep 2
    kill -KILL "$SERVER_PID" 2>/dev/null || true
  fi
}
trap cleanup EXIT

ready=0
for _ in $(seq 1 180); do
  if [[ -f "$SERVER_LOG" ]] && grep -q 'Done (' "$SERVER_LOG"; then ready=1; break; fi
  if ! kill -0 "$SERVER_PID" 2>/dev/null; then
    echo "Connected-client dedicated server exited before startup completed."
    tail -n 180 "$SERVER_CONSOLE" || true
    exit 1
  fi
  sleep 1
done
if [[ "$ready" -ne 1 ]]; then
  echo "Timed out waiting for connected-client test server."
  tail -n 180 "$SERVER_CONSOLE" || true
  exit 1
fi

python3 - <<'PY'
import socket, struct, time
host, port, password = "127.0.0.1", 25575, "ff-connected-client"

def exact(sock, size):
    data = bytearray()
    while len(data) < size:
        chunk = sock.recv(size - len(data))
        if not chunk: raise RuntimeError("RCON socket closed")
        data.extend(chunk)
    return bytes(data)

def recv(sock):
    length = struct.unpack("<i", exact(sock, 4))[0]
    payload = exact(sock, length)
    rid, kind = struct.unpack("<ii", payload[:8])
    return rid, kind, payload[8:-2].decode("utf-8", "replace")

def send(sock, rid, kind, command):
    body = command.encode() + b"\0\0"
    payload = struct.pack("<ii", rid, kind) + body
    sock.sendall(struct.pack("<i", len(payload)) + payload)

sock = socket.create_connection((host, port), timeout=10)
sock.settimeout(20)
send(sock, 11, 3, password)
auth_id, _, _ = recv(sock)
if auth_id != 11: raise SystemExit("Connected-client RCON authentication failed")
rid = 12
def command(cmd):
    global rid
    current = rid; rid += 1
    send(sock, current, 2, cmd)
    response_id, _, response = recv(sock)
    if response_id != current: raise SystemExit(f"RCON response mismatch for {cmd!r}")
    response = response.strip()
    print(f"RCON {cmd}: {response}")
    return response

# Load a straight northbound lane at the actual block-coordinate extent. The
# previous small-coordinate forceload command only loaded a 1x2-block patch,
# so the far end of the fill was rejected as an unloaded position.
lane_load = command("forceload add -16 -16 16 304")
if "Marked" not in lane_load and "No chunks were marked" not in lane_load:
    raise SystemExit(f"Could not request long-distance client test lane: {lane_load!r}")
def fill_when_loaded(cmd, expected):
    deadline = time.time() + 30.0
    last = ""
    while time.time() < deadline:
        last = command(cmd)
        if "Successfully filled" in last or "No blocks were filled" in last:
            return last
        if "not loaded" not in last.lower():
            raise SystemExit(f"Long-distance lane fill failed for {cmd!r}: {last!r}")
        time.sleep(1.0)
    raise SystemExit(f"Long-distance lane region stayed unloaded for {cmd!r}: {last!r}")

fill_when_loaded("fill -8 79 -8 8 79 296 minecraft:stone", "floor")
fill_when_loaded("fill -8 80 -8 8 84 296 minecraft:air", "clearance")
command("time set midnight")
command("setworldspawn 0 80 0")
# Move old nearby test-world Zombies out of the player fixture lane. The
# client also filters to interaction range, but the lane remains deterministic.
stale_zombies = command('tp @e[type=minecraft:zombie,x=0,y=80,z=0,distance=..32] 1000 80 1000')
if "Teleported" not in stale_zombies and "No entity was found" not in stale_zombies:
    raise SystemExit(f"Could not isolate connected-client Zombie fixture: {stale_zombies!r}")
command('summon minecraft:zombie 2 80 0 {Tags:["ff_player_test"],NoAI:1b}')
command('summon minecraft:cow 2 80 1.4 {Tags:["ff_attack_test_target"],NoAI:1b}')
command('summon minecraft:villager -3 80 0 {Tags:["ff_npc_test_target"],NoAI:1b}')

# Keep the NPC target passive and durable without making it untargetable.
# LivingEntity.canAttack() rejects targets whose canBeSeenAsEnemy() is false,
# and vanilla returns false for Invulnerable entities. The Zombie's native
# NearestAttackableTargetGoal<Villager> must be allowed to acquire this target.
target_state = command('data merge entity @e[tag=ff_npc_test_target,limit=1] {NoAI:1b,Invulnerable:0b,PersistenceRequired:1b}')
if "Modified entity data" not in target_state and "No changes" not in target_state:
    raise SystemExit(f"Could not make the displaced-body NPC target passive: {target_state!r}")
target_no_ai = command('data get entity @e[tag=ff_npc_test_target,limit=1] NoAI')
if "1b" not in target_no_ai:
    raise SystemExit(f"Displaced-body NPC target is not NoAI: {target_no_ai!r}")
target_invulnerable = command('data get entity @e[tag=ff_npc_test_target,limit=1] Invulnerable')
if "0b" not in target_invulnerable:
    raise SystemExit(f"Displaced-body Villager target is not attackable: {target_invulnerable!r}")
target_resistance = command(
    'effect give @e[tag=ff_npc_test_target,limit=1] minecraft:resistance infinite 4 true'
)
if "Applied effect" not in target_resistance:
    raise SystemExit(f"Could not protect the attackable Villager test target with Resistance V: {target_resistance!r}")

# Explicitly enforce and read back the test Zombie's passive state. A spawn
# command response only confirms creation; it does not prove entity NBT was
# applied. This entity must not kill the test account before book selection.
passive = command('data merge entity @e[tag=ff_player_test,limit=1] {NoAI:1b,Invulnerable:1b,PersistenceRequired:1b}')
if "Modified entity data" not in passive and "No changes" not in passive:
    raise SystemExit(f"Could not make the connected-client target passive: {passive!r}")
no_ai = command('data get entity @e[tag=ff_player_test,limit=1] NoAI')
if "1b" not in no_ai:
    raise SystemExit(f"Connected-client target is not NoAI after setup: {no_ai!r}")
invulnerable = command('data get entity @e[tag=ff_player_test,limit=1] Invulnerable')
if "1b" not in invulnerable:
    raise SystemExit(f"Connected-client target is not invulnerable after setup: {invulnerable!r}")

sock.close()
PY

if ! command -v xvfb-run >/dev/null 2>&1; then
  echo "xvfb-run is required for the connected-client integration test."
  exit 1
fi

# Materialize and inspect ModDevGradle's generated program-argument file
# before launching the graphical process. This catches run-model configuration
# drift instead of timing out while the client silently idles at the title screen.
./gradlew -PffConnectedClientTest=true prepareClientRun --no-daemon --console=plain
python3 - <<'PY'
from pathlib import Path

matches = []
for path in Path("build").rglob("*ProgramArgs*"):
    if not path.is_file():
        continue
    content = path.read_text(errors="replace")
    if "--quickPlayMultiplayer" in content or "--server" in content or "--port" in content:
        print(f"Generated program arguments ({path}):")
        print(content)
        matches.append((path, content))
if not any("--quickPlayMultiplayer" in content and "127.0.0.1:25565" in content
           for _, content in matches):
    raise SystemExit("Client run argument file is missing --quickPlayMultiplayer 127.0.0.1:25565")
if any("--server" in content or "--port" in content for _, content in matches):
    raise SystemExit("Client run argument file still contains removed --server/--port arguments")
PY

# The first-run accessibility welcome screen intentionally holds Minecraft's
# Quick Play continuation until the user presses Continue. This is an
# unattended integration client, so seed the exact option that dismisses that
# first-run screen before Minecraft reads options.txt.
python3 - <<'PY'
from pathlib import Path

options = Path("runs/client/options.txt")
existing = options.read_text(errors="replace").splitlines() if options.exists() else []
existing = [line for line in existing if not line.startswith("onboardAccessibility:")]
existing.append("onboardAccessibility:false")
options.parent.mkdir(parents=True, exist_ok=True)
options.write_text(chr(10).join(existing) + chr(10))
saved = options.read_text()
if "onboardAccessibility:false" not in saved.splitlines():
    raise SystemExit("Failed to disable the first-run accessibility onboarding screen.")
print(f"Prepared unattended client options: {options} (onboardAccessibility=false)")
PY

# Start the real NeoForge client before polling the dedicated server for its
# login. The client probe waits for the server-provisioned book and Zombie,
# while this script grants permissions and provisions the account after join.
timeout --signal=INT --kill-after=20s 240s \
  xvfb-run -a env LIBGL_ALWAYS_SOFTWARE=1 ALSOFT_DRIVERS=null ALSOFT_LOGLEVEL=3 \
  JAVA_TOOL_OPTIONS="-Dfreakyfriday.ci.connectedClientTest=true" \
  ./gradlew -PffConnectedClientTest=true runClient --no-daemon --console=plain \
    >"$CLIENT_CONSOLE" 2>&1 &
CLIENT_PID=$!

FF_CLIENT_PID="$CLIENT_PID" FF_CLIENT_CONSOLE="$CLIENT_CONSOLE" python3 - <<'PY'
import os, socket, struct, time
from pathlib import Path
client_pid = int(os.environ['FF_CLIENT_PID'])
client_console = Path(os.environ['FF_CLIENT_CONSOLE'])
def ensure_client_alive():
    try:
        stat = Path(f'/proc/{client_pid}/stat').read_text().split()
    except FileNotFoundError:
        raise SystemExit('NeoForge client launcher exited before FFTestClient joined.\\n' + client_console.read_text(errors='replace')[-12000:])
    if len(stat) > 2 and stat[2] in ('Z', 'X'):
        raise SystemExit('NeoForge client launcher exited before FFTestClient joined.\\n' + client_console.read_text(errors='replace')[-12000:])
host, port, password = "127.0.0.1", 25575, "ff-connected-client"

def exact(sock, size):
    data = bytearray()
    while len(data) < size:
        chunk = sock.recv(size - len(data))
        if not chunk: raise RuntimeError("RCON socket closed")
        data.extend(chunk)
    return bytes(data)

def recv(sock):
    length = struct.unpack("<i", exact(sock, 4))[0]
    payload = exact(sock, length)
    rid, kind = struct.unpack("<ii", payload[:8])
    return rid, kind, payload[8:-2].decode("utf-8", "replace")

def send(sock, rid, kind, command):
    body = command.encode() + b"\0\0"
    payload = struct.pack("<ii", rid, kind) + body
    sock.sendall(struct.pack("<i", len(payload)) + payload)

sock = socket.create_connection((host, port), timeout=10)
sock.settimeout(20)
send(sock, 11, 3, password)
auth_id, _, _ = recv(sock)
if auth_id != 11: raise SystemExit("Connected-client RCON authentication failed")
rid = 12
def command(cmd):
    global rid
    current = rid; rid += 1
    send(sock, current, 2, cmd)
    response_id, _, response = recv(sock)
    if response_id != current: raise SystemExit(f"RCON response mismatch for {cmd!r}")
    response = response.strip()
    print(f"RCON {cmd}: {response}")
    return response

print("Waiting for real offline-mode client FFTestClient...")
deadline = time.time() + 180
while time.time() < deadline:
    ensure_client_alive()
    response = command("list")
    if "FFTestClient" in response:
        break
    time.sleep(1)
else:
    raise SystemExit("FFTestClient did not join the dedicated server.")
# The real interaction and self-selection flow is permission-gated. Grant the
# dedicated test account operator permission after it joins, then let the
# server propagate the updated command tree before the client probe continues.
command("op FFTestClient")
time.sleep(1.0)
command("tp FFTestClient 0 80 0")
command("gamemode survival FFTestClient")
command("item replace entity FFTestClient weapon.mainhand with freakyfriday:book")
sock.close()
PY

# The actual client must self-terminate only after the connected possession
# probe has completed its ordinary book selection, body actions, movement and
# reversal. A launch without the explicit PASS marker is not accepted.
set +e
wait "$CLIENT_PID"
CLIENT_STATUS=$?
set -e

COMBINED_LOG="$(mktemp)"
cat "$CLIENT_CONSOLE" "$CLIENT_DIR/logs/latest.log" 2>/dev/null > "$COMBINED_LOG" || true
if grep -Fq "[FreakyFriday ConnectedClientTest] FAIL " "$COMBINED_LOG"; then
  echo "The connected-client possession probe reported a gameplay failure."
  grep -F "[FreakyFriday ConnectedClientTest]" "$COMBINED_LOG" || true
  tail -n 180 "$CLIENT_CONSOLE" || true
  rm -f "$COMBINED_LOG"
  exit 1
fi
if ! grep -Fq "[FreakyFriday CI] QuickPlay.connect enabled=true" "$COMBINED_LOG"; then
  echo "The real client never entered Minecraft's Quick Play dispatcher; inspect its initial-screen handoff."
  tail -n 180 "$CLIENT_CONSOLE" || true
  rm -f "$COMBINED_LOG"
  exit 1
fi
if ! grep -Fq "[FreakyFriday CI] ConnectScreen.startConnecting address=127.0.0.1:25565 quickPlay=true" "$COMBINED_LOG"; then
  echo "Quick Play ran but did not hand off to the expected dedicated-server connection screen."
  tail -n 180 "$CLIENT_CONSOLE" || true
  rm -f "$COMBINED_LOG"
  exit 1
fi
if ! grep -Fq "[FreakyFriday ConnectedClientTest] PASS real connected-client Player<->Mob test" "$COMBINED_LOG"; then
  echo "The client exited without completing the connected Player/Mob acceptance probe (status=$CLIENT_STATUS)."
  tail -n 180 "$CLIENT_CONSOLE" || true
  tail -n 180 "$CLIENT_DIR/logs/latest.log" || true
  rm -f "$COMBINED_LOG"
  exit 1
fi
if [[ "$CLIENT_STATUS" -ne 0 ]]; then
  echo "Connected client reported PASS but exited with unexpected status $CLIENT_STATUS."
  rm -f "$COMBINED_LOG"
  exit 1
fi
# Verify the actual render interception result, not a Mixin startup log
# string whose wording/verbosity varies across client logging backends. The
# connected probe calls EntityRenderDispatcher.shouldRender(account, null, ...)
# directly; it can report renderHookIntercepted=true only after the registered
# suppression injection returns false before the null frustum is dereferenced.
if ! grep -F "actualAccountRender=false; renderHookIntercepted=true; surrogateCount=1; distinctSurrogateUUID=true; distinctSurrogateEntityId=true." "$COMBINED_LOG" >/dev/null 2>&1; then
  echo "The connected client did not prove the off-camera account render hook intercepted the actual renderer path."
  grep -F "[FreakyFriday ConnectedClientTest] Physical-player representation check:" "$COMBINED_LOG" || true
  tail -n 180 "$CLIENT_CONSOLE" || true
  rm -f "$COMBINED_LOG"
  exit 1
fi
if ! grep -Fq "[FFINV-PERSIST] round-trip ok" "$SERVER_CONSOLE" "$SERVER_LOG" 2>/dev/null; then
  echo "The connected server did not verify Mob inventory ItemStack/selected-slot persistence through entity data."
  tail -n 120 "$SERVER_CONSOLE" || true
  rm -f "$COMBINED_LOG"
  exit 1
fi
if grep -E "MixinTransformerError|Critical injection failure|InvalidInjectionException|Mixin apply failed|NoClassDefFoundError" "$COMBINED_LOG" >/dev/null 2>&1; then
  echo "The connected client log contains a Mixin or class-loading failure."
  grep -E "MixinTransformerError|Critical injection failure|InvalidInjectionException|Mixin apply failed|NoClassDefFoundError" "$COMBINED_LOG" || true
  rm -f "$COMBINED_LOG"
  exit 1
fi
grep -F "[FreakyFriday ConnectedClientTest]" "$COMBINED_LOG" || true
rm -f "$COMBINED_LOG"
echo "PASS real connected-client possession acceptance test."
