#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/.."

RUN_DIR="runs/server"
LOG_FILE="$RUN_DIR/logs/latest.log"
CONSOLE_LOG="build/reports/freakyfriday/server-mixin-smoke-console.log"
# Never let a prior run-directory mod jar or generated run config shadow the
# freshly compiled sourceSet selected by this Gradle run configuration.
rm -rf "$RUN_DIR"
mkdir -p "$RUN_DIR" "$(dirname "$CONSOLE_LOG")"

# This harness intentionally probes the newly compiled dispatch diagnostics.
# Verify the class file Gradle just produced contains the current command
# implementation before starting runServer; otherwise the run may silently
# execute a stale mod class from a previous development output.
COMMANDS_CLASS="$(find build/classes -path '*/dev/freakyfriday/FFCommands.class' -print -quit)"
if [[ -z "$COMMANDS_CLASS" || ! -f "$COMMANDS_CLASS" ]]; then
  echo "Could not locate compiled FFCommands.class after Gradle build."
  exit 1
fi
for marker in creeperDispatchProbe=0.14.42 controllerDispatches assignedBodyTicks lastDispatchResult; do
  if ! grep -aFq "$marker" "$COMMANDS_CLASS"; then
    echo "Compiled FFCommands.class is stale or missing native dispatch marker: $marker"
    javap -classpath "$(dirname "$(dirname "$(dirname "$(dirname "$COMMANDS_CLASS")")")")" -p -c dev.freakyfriday.FFCommands || true
    exit 1
  fi
done
echo "Verified current FFCommands class contains controller/body dispatch diagnostics: $COMMANDS_CLASS"

printf 'eula=true\n' > "$RUN_DIR/eula.txt"
cat > "$RUN_DIR/server.properties" <<'EOF'
online-mode=false
difficulty=normal
spawn-monsters=false
spawn-animals=false
doMobSpawning=false
enable-rcon=true
rcon.password=ff-ci-mixin-smoke
rcon.port=25575
broadcast-console-to-ops=false
EOF
rm -f "$LOG_FILE" "$CONSOLE_LOG"

# Launch the real 26.2 dedicated server. RCON is used rather than Gradle stdin:
# JavaExec does not reliably forward the workflow shell's pipe to runServer.
JAVA_TOOL_OPTIONS="-Dfreakyfriday.ci.bookInteractionTrace=true -Dfreakyfriday.ci.brainNavigationTrace=true" timeout --signal=INT --kill-after=20s 180s ./gradlew runServer --no-daemon --console=plain >"$CONSOLE_LOG" 2>&1 &
SERVER_PID=$!
cleanup() {
  if kill -0 "$SERVER_PID" 2>/dev/null; then
    kill -INT "$SERVER_PID" 2>/dev/null || true
    sleep 2
    kill -KILL "$SERVER_PID" 2>/dev/null || true
  fi
}
trap cleanup EXIT

ready=0
for _ in $(seq 1 150); do
  if [[ -f "$LOG_FILE" ]] && grep -q 'Done (' "$LOG_FILE"; then
    ready=1
    break
  fi
  if ! kill -0 "$SERVER_PID" 2>/dev/null; then
    echo "runServer exited before startup completed."
    tail -n 120 "$CONSOLE_LOG" || true
    exit 1
  fi
  sleep 1
done
if [[ "$ready" -ne 1 ]]; then
  echo "Timed out waiting for the 26.2 dedicated server to become ready."
  tail -n 160 "$CONSOLE_LOG" || true
  exit 1
fi

echo "Dedicated server run directory: $RUN_DIR"
find "$RUN_DIR/mods" -maxdepth 1 -type f -name '*.jar' -printf '%f %s bytes\n' 2>/dev/null || true
grep -E "Freaky Friday|Loading mod|Mod file" "$LOG_FILE" | tail -n 25 || true

python3 - <<'PY'
import socket
import struct
import time

HOST, PORT, PASSWORD = "127.0.0.1", 25575, "ff-ci-mixin-smoke"

def exact(sock, size):
    chunks = []
    remaining = size
    while remaining:
        part = sock.recv(remaining)
        if not part:
            raise RuntimeError("RCON socket closed unexpectedly")
        chunks.append(part)
        remaining -= len(part)
    return b"".join(chunks)

def read_packet(sock):
    size = struct.unpack("<i", exact(sock, 4))[0]
    payload = exact(sock, size)
    request_id, packet_type = struct.unpack("<ii", payload[:8])
    return request_id, packet_type, payload[8:-2].decode("utf-8", "replace")

def send_packet(sock, request_id, packet_type, body):
    encoded = body.encode("utf-8") + b"\0\0"
    payload = struct.pack("<ii", request_id, packet_type) + encoded
    sock.sendall(struct.pack("<i", len(payload)) + payload)

# The command channel runs alongside a full modded dedicated server. Give
# synchronous command handling enough room for occasional slow CI scheduling;
# a four-second socket timeout caused false negatives even when the same
# possession smoke passed on immediate rerun.
sock = socket.create_connection((HOST, PORT), timeout=10)
sock.settimeout(15)
send_packet(sock, 41, 3, PASSWORD)
auth_id, _, _ = read_packet(sock)
if auth_id != 41:
    raise SystemExit("RCON authentication failed")

next_request_id = 42

def command(value):
    global next_request_id
    request_id = next_request_id
    next_request_id += 1
    send_packet(sock, request_id, 2, value)
    response_id, _, response = read_packet(sock)
    if response_id != request_id:
        raise SystemExit(f"RCON response mismatch for {value!r}: {response_id}")
    response = response.strip()
    print(f"RCON {value}: {response}")
    return response

def command_until(value, predicate, attempts=40, interval=0.25):
    last = ""
    for _ in range(attempts):
        last = command(value)
        if predicate(last):
            return last
        time.sleep(interval)
    raise SystemExit(
        f"Timed out waiting for RCON command to succeed: {value!r}; last response={last!r}"
    )

command("forceload add -16 -16 64 32")
command("fill -16 79 -16 64 79 32 minecraft:stone")
# Clear five full blocks of headroom so this fixture never inherits random
# terrain/building collision from the generated spawn chunks.
command("fill -16 80 -16 64 84 32 minecraft:air")
command("time set midnight")
command('summon minecraft:zombie 0 80 0 {Tags:["ff_creeper_probe_zombie"]}')
command('summon minecraft:creeper 3 80 0 {Tags:["ff_creeper_probe_creeper"]}')
bat_spawn_response = command(
    'summon minecraft:bat 24 80 0 '
    + '{Tags:["ff_bat_possession_test"],NoAI:1b,PersistenceRequired:1b}'
)
if "Summoned new Bat" not in bat_spawn_response:
    raise SystemExit(f"Could not spawn the isolated Bat possession fixture: {bat_spawn_response!r}")
# Keep this no-player server fixture alive across all intervening Mob tests.
# NoAI keeps it stationary until the dedicated Bat flight test enables its AI.
time.sleep(0.25)
bat_no_ai = command(
    'data get entity @e[type=minecraft:bat,tag=ff_bat_possession_test,limit=1] NoAI'
)
bat_persistent = command(
    'data get entity @e[type=minecraft:bat,tag=ff_bat_possession_test,limit=1] PersistenceRequired'
)
if "1b" not in bat_no_ai or "1b" not in bat_persistent:
    raise SystemExit(
        f"Isolated Bat fixture was not pinned before reciprocal tests: "
        f"NoAI={bat_no_ai!r}, PersistenceRequired={bat_persistent!r}"
    )
command('summon minecraft:zombie 12 80 8 {Tags:["ff_ai_test_zombie"],NoAI:1b,Invulnerable:1b}')
command('summon minecraft:villager 12 80 12 {Tags:["ff_ai_test_villager"],NoAI:1b,Invulnerable:1b}')
time.sleep(0.5)  # allow the chunk/entity manager to begin its first tick

zombie_selector = "@e[type=minecraft:zombie,tag=ff_creeper_probe_zombie,limit=1]"
creeper_selector = "@e[type=minecraft:creeper,tag=ff_creeper_probe_creeper,limit=1]"
bat_selector = "@e[type=minecraft:bat,tag=ff_bat_possession_test,limit=1]"
ai_test_zombie_selector = "@e[type=minecraft:zombie,tag=ff_ai_test_zombie,limit=1]"
ai_test_villager_selector = "@e[type=minecraft:villager,tag=ff_ai_test_villager,limit=1]"
brain_target_x, brain_target_z = 12.0, 15.0

# The reciprocal test pair must not attack or kill one another during the
# Creeper baseline period. Clear only their native GoalSelectors immediately;
# the Zombie gets the controlled test Goal below, and the Villager Brain still
# runs from customServerAiStep during the real reciprocal-body phase. Its
# The physical composter fixture is at z=17, but this deterministic Brain test
# places JOB_SITE and WALK_TARGET at the clear approach cell z=15. The native
# Work behavior otherwise rewrites WALK_TARGET to the occupied composter block,
# which the exchanged Zombie's GroundPathNavigation cannot occupy or path to.
for test_selector in (ai_test_zombie_selector, ai_test_villager_selector):
    response = command(f"freakyfriday debug-clear-ai-goals {test_selector}")
    if "DEBUG cleared both native goal selectors" not in response:
        raise SystemExit(f"Could not isolate reciprocal Mob test pair: {response!r}")

# Keep this first pair frozen through the Creeper probe and direct path
# control. PathNavigation.createPath does not require AI ticks; the native
# Villager Brain is enabled only after its deterministic WORK target is seeded.

# The freshly summoned mobs can take a server tick to become selector-visible.
# Retry only discovery/registration responses; any other command failure stays
# visible and eventually fails the smoke instead of being silently ignored.
# Extend the diagnostic fuse well beyond the observation window. The test
# measures native tick/dispatch continuity, not explosion timing; leaving the
# vanilla 30-tick fuse would let a busy CI runner explode the probe between
# RCON samples before the reversal assertion can run.
fuse_response = command(f"data merge entity {creeper_selector} {{Fuse:1200s}}")
if "Modified entity data" not in fuse_response and "No changes" not in fuse_response:
    raise SystemExit(f"Could not extend Creeper diagnostic fuse: {fuse_response!r}")
prime_command = f"freakyfriday debug-prime-creeper {creeper_selector}"
command_until(prime_command, lambda response: "DEBUG primed Creeper mind " in response)

progress_command = f"freakyfriday debug-creeper-progress {creeper_selector}"
import re

def sample(response):
    progress_match = re.search(r"DEBUG creeperDispatchProbe=0\.14\.42 progress=([0-9.eE+-]+)", response)
    mind_match = re.search(r"mind=([0-9a-f-]+)", response)
    entity_match = re.search(r"entityTicks=([0-9]+)", response)
    native_match = re.search(r"nativeTicks=([0-9]+)", response)
    world_match = re.search(r"worldTick=([0-9]+)", response)
    dispatch_match = re.search(r"controllerDispatches=([0-9]+)", response)
    body_tick_match = re.search(r"assignedBodyTicks=(-?[0-9]+)", response)
    body_match = re.search(r"assignedBody=([0-9a-f-]+)", response)
    body_type_match = re.search(r"assignedBodyType=([^ ]+)", response)
    result_match = re.search(r"lastDispatchResult=([^ ]+)", response)
    if not all((progress_match, mind_match, entity_match, native_match, world_match,
                dispatch_match, body_tick_match, body_match, body_type_match, result_match)):
        raise SystemExit(f"Missing Creeper controller-dispatch diagnostics in RCON response: {response!r}")
    return (
        float(progress_match.group(1)), mind_match.group(1),
        int(entity_match.group(1)), int(native_match.group(1)), int(world_match.group(1)),
        int(dispatch_match.group(1)), int(body_tick_match.group(1)),
        body_match.group(1), body_type_match.group(1), result_match.group(1)
    )

def assert_move_target_sink_cooldowns_zero(response, label):
    match = re.search(r"moveTargetSinkCooldowns=\[([0-9,]*)\]", response)
    if not match:
        raise SystemExit(f"{label}: missing MoveToTargetSink cooldown diagnostic: {response!r}")
    values = [int(value) for value in match.group(1).split(",") if value]
    if not values or any(value != 0 for value in values):
        raise SystemExit(f"{label}: old-body MoveToTargetSink cooldown was not reset: {values!r}")

def assert_one_concrete_mob_tick_per_entity_tick(before, after, label):
    world_ticks = after[4] - before[4]
    entity_ticks = after[2] - before[2]
    native_ticks = after[3] - before[3]
    dispatch_ticks = after[5] - before[5]
    assigned_body_ticks = after[6] - before[6]
    if world_ticks <= 0:
        raise SystemExit(f"{label}: no world time elapsed between samples")
    if entity_ticks <= 0:
        raise SystemExit(f"{label}: selected Creeper entity did not receive entity ticks")
    if after[1] != before[1]:
        raise SystemExit(f"{label}: selected Creeper mind UUID changed between samples")

    # Before and after the exchange, the Creeper is still its own physical
    # body, so its manager turn invokes Creeper.tick directly and there is no
    # controller dispatch. While exchanged, its original body ticks normally
    # as the receiver and the Creeper controller is dispatched on the other
    # body's entity-manager turn.
    self_owned_body = after[7] == after[1]
    if self_owned_body:
        if dispatch_ticks != 0:
            raise SystemExit(
                f"{label}: self-owned Creeper unexpectedly entered redirected dispatch path: "
                f"dispatchTicks={dispatch_ticks}; before={before!r}; after={after!r}"
            )
        # Entity.tickCount advances immediately before its tick dispatch.
        # An RCON snapshot can land between that increment and the Mob.tick
        # counter, so permit at most one boundary tick of difference.
        if abs(native_ticks - entity_ticks) > 1:
            raise SystemExit(
                f"{label}: self-owned Creeper Mob.tick entered {native_ticks} times for "
                f"{entity_ticks} entity ticks (outside one-tick sample-boundary tolerance); "
                f"before={before!r}; after={after!r}"
            )
    else:
        # The assigned body's tickCount is incremented just before its
        # controller dispatch. An RCON query can observe that one operation
        # before the dispatch counter increments; larger gaps still indicate
        # missing/duplicate controller work.
        if abs(dispatch_ticks - assigned_body_ticks) > 1:
            raise SystemExit(
                f"{label}: controller dispatch count {dispatch_ticks} differed from its assigned "
                f"{after[8]} body entity ticks {assigned_body_ticks} by more than the one-tick "
                f"sample-boundary tolerance; body={after[7]} lastResult={after[9]}; "
                f"before={before!r}; after={after!r}"
            )
        if native_ticks != dispatch_ticks:
            raise SystemExit(
                f"{label}: original Creeper Mob.tick entered {native_ticks} times but its "
                f"controller was dispatched {dispatch_ticks} times; entityTicksOnOriginalBody={entity_ticks}; "
                f"assignedBody={after[7]} type={after[8]} bodyTickDelta={assigned_body_ticks} "
                f"lastResult={after[9]}; before={before!r}; after={after!r}"
            )

    if after[0] <= before[0]:
        raise SystemExit(
            f"{label}: Creeper fuse did not continue progressing; "
            f"progress={before[0]}->{after[0]}, entityTicks={entity_ticks}, worldTicks={world_ticks}, "
            f"nativeMobTicks={native_ticks}, dispatchTicks={dispatch_ticks}, "
            f"assignedBody={after[7]} result={after[9]}; before={before!r}; after={after!r}"
        )

def sample_after_world_ticks(before, label, minimum_ticks=5, attempts=80):
    """Poll until the server itself has advanced; do not assume wall-clock sleeps
    correspond to a fixed number of entity ticks on a loaded CI runner."""
    last = before
    for _ in range(attempts):
        last = sample(command(progress_command))
        world_delta = last[4] - before[4]
        entity_delta = last[2] - before[2]
        if world_delta >= minimum_ticks and entity_delta >= minimum_ticks:
            return last
        time.sleep(0.25)
    raise SystemExit(
        f"{label}: timed out waiting for {minimum_ticks} world and entity ticks; "
        f"before={before!r}, after={last!r}"
    )

# Establish a live, unswapped baseline first. This guards against comparing two
# samples that were both taken before the newly summoned entity entered its
# entity-ticking state, which previously produced a misleading 0-vs-0 result.
baseline_before = sample(command_until(
    progress_command, lambda response: "DEBUG creeperDispatchProbe=0.14.42 progress=" in response))
baseline = sample_after_world_ticks(baseline_before, "Unswapped Creeper baseline")
assert_one_concrete_mob_tick_per_entity_tick(
    baseline_before, baseline, "Unswapped Creeper baseline")

exchange_command = f"freakyfriday debug-exchange {zombie_selector} {creeper_selector}"
exchange_response = command(exchange_command)
if "DEBUG controller/body assignment exchanged." not in exchange_response:
    raise SystemExit(f"Initial Zombie/Creeper exchange failed: {exchange_response!r}")
# The exchange command is processed on the server thread at a tick boundary.
# Take a fresh counter snapshot only after its response so the next comparison
# cannot include a final self-owned Creeper tick from before the mapping commit.
during_swap_baseline = sample(command(progress_command))
during_swap = sample_after_world_ticks(
    during_swap_baseline, "Creeper mind on Zombie body")
assert_one_concrete_mob_tick_per_entity_tick(
    during_swap_baseline, during_swap, "Creeper mind on Zombie body")

reverse_response = command(exchange_command)
if "DEBUG controller/body assignment exchanged." not in reverse_response:
    raise SystemExit(f"Zombie/Creeper reverse exchange failed: {reverse_response!r}")
# Likewise, exclude swapped-body dispatches that occurred before reversal.
after_reverse_baseline = sample(command(progress_command))
after_reverse = sample_after_world_ticks(
    after_reverse_baseline, "Creeper mind after reversal")
assert_one_concrete_mob_tick_per_entity_tick(
    after_reverse_baseline, after_reverse, "Creeper mind after reversal")

print("PASS Creeper native controller tick follows its assigned physical body through exchange and reversal: "
      f"fuse={baseline_before[0]:.3f}->{baseline[0]:.3f}->{during_swap[0]:.3f}->{after_reverse[0]:.3f}; "
      f"nativeTicks={baseline_before[3]}->{baseline[3]}->{during_swap[3]}->{after_reverse[3]}, "
      f"controllerDispatches={baseline_before[5]}->{baseline[5]}->{during_swap[5]}->{after_reverse[5]}, "
      f"assignedBodyTicks={baseline_before[6]}->{baseline[6]}->{during_swap[6]}->{after_reverse[6]}")
# The Creeper fuse probe is complete. Remove its two baseline hostiles before
# the Villager Brain test so panic sensing can only be triggered by the
# Villager's own assigned Zombie body, which is excluded by mind context.
command(f"kill {zombie_selector}")
command(f"kill {creeper_selector}")

# Establish an unswapped native Brain/path baseline with clean GoalSelectors.
# The synthetic forward Goal is installed only on the fresh reciprocal-swap
# pair below, never on this baseline pair.
for selector in (ai_test_zombie_selector, ai_test_villager_selector):
    command_until(
        f"freakyfriday debug-clear-ai-goals {selector}",
        lambda response: "DEBUG cleared both native goal selectors" in response
    )
    command_until(
        f"freakyfriday debug-watch-ai-test {selector}",
        lambda response: "DEBUG AI/body phase counters armed" in response
    )
command("time set 5000")
command("setblock 12 80 17 minecraft:composter")
farmer_data = command(
    'data merge entity @e[tag=ff_ai_test_villager,limit=1] '
    '{VillagerData:{profession:"minecraft:farmer",level:1,type:"minecraft:plains"}}'
)
if "Modified entity data" not in farmer_data and "No changes" not in farmer_data:
    raise SystemExit(f"Could not configure the Villager's Farmer profession: {farmer_data!r}")


import re

def parse_ai_sample(response, include_traces=True):
    fields = {}
    for name in ("entityTicks", "worldTick", "controllerMobTicks", "physicalAiSteps", "aiPhases", "forwardGoalTicks"):
        match = re.search(rf"\b{name}=(-?[0-9]+)", response)
        if not match:
            raise SystemExit(f"Missing {name} in AI/body diagnostic: {response!r}")
        fields[name] = int(match.group(1))
    for name in ("x", "y", "z", "yaw", "headYaw", "bodyYaw", "vx", "vy", "vz", "health"):
        match = re.search(rf"\b{name}=(-?[0-9]+(?:\.[0-9]+)?)", response)
        if not match:
            raise SystemExit(f"Missing {name} in AI/body diagnostic: {response!r}")
        fields[name] = float(match.group(1))
    for name in ("noGravity", "onGround", "horizontalCollision", "verticalCollision",
                 "alive", "removed", "moveControlFacingValid", "bodyFacingValid",
                 "brainWalkTargetPresent", "brainNearestHostileIsAssignedBody"):
        match = re.search(rf"\b{name}=(true|false)", response)
        if not match:
            raise SystemExit(f"Missing {name} in AI/body diagnostic: {response!r}")
        fields[name] = (match.group(1) == "true")

    for name in ("brainWalkTargetBlock", "brainActiveActivities",
                 "nativeTargetUuid", "nativeTargetType", "assignedBody"):
        match = re.search(rf"\b{name}=([^ ]+)", response)
        if not match:
            raise SystemExit(f"Missing {name} in AI/body diagnostic: {response!r}")
        fields[name] = match.group(1)

    for name in ("nativeTargetX", "nativeTargetY", "nativeTargetZ",
                 "nativeTargetHealth", "assignedTargetDistance",
                 "assignedBodyX", "assignedBodyY", "assignedBodyZ", "assignedBodyYaw"):
        match = re.search(rf"\b{name}=(-?[0-9]+(?:\.[0-9]+)?)", response)
        if not match:
            raise SystemExit(f"Missing {name} in AI/body diagnostic: {response!r}")
        fields[name] = float(match.group(1))

    match = re.search(r"\bassignedNavigation=([^ ]+)", response)
    if match:
        fields["assignedNavigation"] = match.group(1)
    else:
        raise SystemExit(f"Missing assignedBody navigation state in AI/body diagnostic: {response!r}")

    # Traces are diagnostic strings and may contain embedded '=' characters.
    # Atomic pair snapshots omit the long trace strings to keep the RCON packet
    # compact; fetch a full single-body snapshot only when a facing check fails.
    if include_traces:
        trace_fields = (
            ("moveFacingFirstInvalid", "aiPipeline"),
            ("aiPipeline", "moveControlTrace"),
            ("moveControlTrace", "moveFacingTrace"),
            ("moveFacingTrace", "lookControlTrace"),
            ("lookControlTrace", "bodyFacingTrace"),
            ("bodyFacingTrace", "entityMoveTrace"),
            ("entityMoveTrace", None),
        )
        for name, next_name in trace_fields:
            marker = f" {name}="
            trace_start = response.find(marker)
            if trace_start < 0:
                raise SystemExit(f"Missing {name} trace in AI/body diagnostic: {response!r}")
            trace_start += len(marker)
            trace_end = len(response) if next_name is None else response.find(f" {next_name}=", trace_start)
            if trace_end < 0:
                raise SystemExit(f"Missing trace terminator {next_name} after {name}: {response!r}")
            fields[name] = response[trace_start:trace_end].strip()
    else:
        match = re.search(r"\bmoveFacingFirstInvalid=([^ ]+)", response)
        if not match:
            raise SystemExit(f"Missing moveFacingFirstInvalid in paired AI/body diagnostic: {response!r}")
        fields["moveFacingFirstInvalid"] = match.group(1)
    return fields

def ai_sample(selector):
    return parse_ai_sample(command(f"freakyfriday debug-ai-test-status {selector}"))

def ai_pair_sample(first_selector=ai_test_villager_selector, second_selector=ai_test_zombie_selector):
    response = command(
        f"freakyfriday debug-ai-test-pair-status {first_selector} {second_selector}"
    )
    parts = response.split(" || ")
    if len(parts) != 2:
        raise SystemExit(f"Expected one atomic paired AI/body snapshot, got: {response!r}")
    pair = (parse_ai_sample(parts[0], include_traces=False),
            parse_ai_sample(parts[1], include_traces=False))
    if pair[0]["worldTick"] != pair[1]["worldTick"]:
        raise SystemExit(
            "Paired AI/body diagnostics were not captured in one world tick: "
            f"Villager={pair[0]['worldTick']} Zombie={pair[1]['worldTick']}"
        )
    return pair

def wait_for_grounded_pair(label, attempts=100,
                            first_selector=ai_test_villager_selector,
                            second_selector=ai_test_zombie_selector,
                            stable_samples=4):
    # A single onGround sample can be the boundary between an entity's old
    # collision state and its next gravity integration. Require several
    # consecutive server-thread samples with both bodies grounded and their
    # positions unchanged before seeding a Brain WALK_TARGET.
    last = ai_pair_sample(first_selector, second_selector)
    grounded_streak = 0
    previous_positions = None
    for _ in range(attempts):
        positions = (
            (last[0]["x"], last[0]["y"], last[0]["z"]),
            (last[1]["x"], last[1]["y"], last[1]["z"])
        )
        if last[0]["onGround"] and last[1]["onGround"]:
            if previous_positions is not None:
                drift = max(
                    max(abs(a - b) for a, b in zip(positions[index], previous_positions[index]))
                    for index in (0, 1)
                )
                grounded_streak = grounded_streak + 1 if drift < 0.01 else 1
            else:
                grounded_streak = 1
        else:
            grounded_streak = 0
        if grounded_streak >= stable_samples:
            return last
        previous_positions = positions
        time.sleep(0.1)
        last = ai_pair_sample(first_selector, second_selector)
    raise SystemExit(
        f"{label}: paired bodies did not remain grounded and stationary for "
        f"{stable_samples} consecutive samples before path seeding; before={last!r}"
    )

def ai_pair_after_ticks(
        before, label, minimum_ticks=24, attempts=180,
        first_selector=ai_test_villager_selector, second_selector=ai_test_zombie_selector):
    last = before
    for _ in range(attempts):
        last = ai_pair_sample(first_selector, second_selector)
        world_delta = min(
            last[0]["worldTick"] - before[0]["worldTick"],
            last[1]["worldTick"] - before[1]["worldTick"]
        )
        entity_deltas = (
            last[0]["entityTicks"] - before[0]["entityTicks"],
            last[1]["entityTicks"] - before[1]["entityTicks"]
        )
        # A world clock advance is not proof that a particular entity was
        # ticked. Wait until both watched Mob bodies have really advanced.
        if world_delta >= minimum_ticks and min(entity_deltas) >= minimum_ticks:
            return last
        time.sleep(0.2)
    raise SystemExit(
        f"{label}: insufficient world/entity ticks; required>={minimum_ticks}, "
        f"worldDelta={world_delta}, entityDeltas={entity_deltas}; "
        f"before={before!r}, after={last!r}"
    )

def assert_ai_phase_counts(before, after, label, reciprocal_swap, require_forward_goal=True):
    entity_delta = [
        after[index]["entityTicks"] - before[index]["entityTicks"]
        for index in (0, 1)
    ]
    physical_delta = [
        after[index]["physicalAiSteps"] - before[index]["physicalAiSteps"]
        for index in (0, 1)
    ]
    controller_delta = [
        after[index]["controllerMobTicks"] - before[index]["controllerMobTicks"]
        for index in (0, 1)
    ]
    mind_delta = [
        after[index]["aiPhases"] - before[index]["aiPhases"]
        for index in (0, 1)
    ]

    for index, name in ((0, "Villager body"), (1, "Zombie body")):
        if entity_delta[index] <= 0:
            raise SystemExit(f"{label}: {name} received no entity ticks")
        expected_physical = entity_delta[index] if reciprocal_swap else 0
        if physical_delta[index] != expected_physical:
            expectation = "one recipient aiStep per body tick" if reciprocal_swap else "no recipient-scope aiStep after native ownership restoration"
            raise SystemExit(
                f"{label}: {name} physical recipient-scope aiStep count {physical_delta[index]} "
                f"did not match expected {expected_physical} ({expectation}); "
                f"entityDelta={entity_delta[index]}"
            )

    if reciprocal_swap:
        # During a reciprocal exchange each controller's concrete Mob.tick
        # and serverAiStep execute while the OTHER body is dispatched.
        controller_pairs = (
            (0, 1, "Villager mind on Zombie body"),
            (1, 0, "Zombie mind on Villager body")
        )
    else:
        # After reversal each native controller has returned to its own body.
        controller_pairs = (
            (0, 0, "Villager mind restored to Villager body"),
            (1, 1, "Zombie mind restored to Zombie body")
        )

    for controller_index, body_index, name in controller_pairs:
        if controller_delta[controller_index] != entity_delta[body_index]:
            raise SystemExit(
                f"{label}: {name} concrete Mob.tick count {controller_delta[controller_index]} "
                f"did not match receiving body entity ticks {entity_delta[body_index]}"
            )
        if mind_delta[controller_index] != controller_delta[controller_index]:
            raise SystemExit(
                f"{label}: {name} serverAiStep count {mind_delta[controller_index]} "
                f"did not match its native controller tick count {controller_delta[controller_index]}"
            )

    if require_forward_goal and after[1]["forwardGoalTicks"] <= before[1]["forwardGoalTicks"]:
        owner = "Villager body" if reciprocal_swap else "restored Zombie body"
        raise SystemExit(f"Zombie mind's native GoalSelector did not tick its Goal on the {owner}")
def assert_no_upward_impulse(before, after, label):
    for index, name in ((0, "Villager body"), (1, "Zombie body")):
        dy = after[index]["y"] - before[index]["y"]
        vy = after[index]["vy"]
        if abs(dy) > 0.12 or abs(vy) > 0.12:
            raise SystemExit(f"{label}: unexplained vertical movement on {name}: dy={dy:.3f}, vy={vy:.3f}")
        if after[index]["noGravity"] or not after[index]["onGround"]:
            raise SystemExit(f"{label}: {name} was not grounded under normal gravity")
    
def assert_facing_east(sample, label):
    yaw = sample["yaw"]
    difference = abs(((yaw + 90.0 + 180.0) % 360.0) - 180.0)
    if difference > 35.0:
        raise SystemExit(f"{label}: receiving body did not turn toward its eastward movement target; yaw={yaw:.1f}")

def assert_native_control_facing(controller_sample, label, selector):
    if controller_sample["moveControlFacingValid"] and controller_sample["bodyFacingValid"]:
        return
    # Only fetch the verbose trace when the compact atomic snapshot finds a
    # real failure. This leaves successful pair snapshots small and tick-atomic.
    detail = ai_sample(selector)
    if not controller_sample["moveControlFacingValid"]:
        raise SystemExit(
            f"{label}: MoveControl body yaw did not face its native MOVE_TO waypoint; "
            f"firstInvalid={controller_sample['moveFacingFirstInvalid']} "
            f"trace={detail['moveFacingTrace']}"
        )
    raise SystemExit(
        f"{label}: resolved physical-body yaw did not face its movement; "
        f"bodyTrace={detail['bodyFacingTrace']} "
        f"moveTrace={detail['entityMoveTrace']}"
    )

def exchange_and_assert_controls_cleared(
        label, first_selector=ai_test_villager_selector, second_selector=ai_test_zombie_selector,
        require_brain_cleanup=False):
    # Exchanges mutate the controller/body ledger. Never retry this command:
    # a delayed response must not accidentally reverse the just-completed swap.
    response = command(
        f"freakyfriday debug-exchange-with-control-probe {first_selector} {second_selector}"
    )
    if "DEBUG control-probe exchange complete;" not in response:
        raise SystemExit(f"{label}: exchange command failed: {response!r}")
    required = (
        "firstMoveWanted=false", "firstJumping=false", "firstLookTarget=false",
        "firstVelocityPreserved=true", "firstSelfTargetCleared=true",
        "secondMoveWanted=false", "secondJumping=false", "secondLookTarget=false",
        "secondVelocityPreserved=true", "secondSelfTargetCleared=true",
        "firstNormalSeesSecond=true", "firstNormalTypedSeesSecond=true",
        "firstMindHidesSecond=true", "firstMindTypedHidesSecond=true",
        "secondNormalSeesFirst=true", "secondNormalTypedSeesFirst=true",
        "secondMindHidesFirst=true", "secondMindTypedHidesFirst=true"
    )
    if require_brain_cleanup:
        required += (
            "firstBrainHostileSeeded=true",
            "firstBrainSelfHostileCleared=true"
        )
    for marker in required:
        if marker not in response:
            raise SystemExit(f"{label}: exchange body-state/perception assertion failed: {marker}: {response!r}")
    return response

# Control: prove the same Farmer Brain can reach its WORK job site on
# its own native Villager body before testing it on a Zombie and after reversal.
# This distinguishes a swap regression from a bad/invalid vanilla Brain fixture.
command(f"tp {ai_test_zombie_selector} 30 80 8")
command(f"tp {ai_test_villager_selector} 30 80 8")
# Prove the physical Zombie navigator can solve the exact same floor route
# from the same start position without any MindBodyContext binding. Keep the
# Villager outside the lane and wait for both entities to settle: probing a
# freshly teleported, airborne Zombie can legitimately return a null path.
command(f"tp {ai_test_zombie_selector} 12 80 8")
wait_for_grounded_pair("native Zombie path control before exchange")
direct_zombie_path_response = command(
    f"freakyfriday debug-probe-mob-path {ai_test_zombie_selector}"
)
if "type=entity.minecraft.zombie" not in direct_zombie_path_response or "path=" not in direct_zombie_path_response:
    raise SystemExit(f"Could not run direct Zombie path control: {direct_zombie_path_response!r}")
direct_path_match = re.search(r"path=(null|canReach=true,nodes=[0-9]+)", direct_zombie_path_response)
if not direct_path_match:
    raise SystemExit(f"Direct Zombie path control returned malformed path detail: {direct_zombie_path_response!r}")
if direct_path_match.group(1) == "null":
    raise SystemExit(
        "Vanilla Zombie navigator cannot reach the same empty-floor target before the swap: "
        f"{direct_zombie_path_response!r}"
    )
command(f"tp {ai_test_zombie_selector} 30 80 8")
command(f"tp {ai_test_villager_selector} 12 80 8")
wait_for_grounded_pair("native Villager Brain baseline before path seed")
villager_enable_response = command(
    f"data merge entity @e[tag=ff_ai_test_villager,limit=1] {{NoAI:0b,Invulnerable:1b}}"
)
if "Modified entity data" not in villager_enable_response and "No changes" not in villager_enable_response:
    raise SystemExit(f"Could not enable native baseline Villager Brain: {villager_enable_response!r}")
# Leave the Zombie frozen and outside the Villager's hostile-sensor radius so
# the baseline measures WORK navigation rather than panic/target acquisition.
native_brain_seed_response = command(
    f"freakyfriday debug-seed-villager-brain-walk-target {ai_test_villager_selector}"
)
assert_move_target_sink_cooldowns_zero(native_brain_seed_response, "native Brain baseline")
if ("DEBUG seeded native Villager WORK Brain WALK_TARGET" not in native_brain_seed_response
        or "workActive=true" not in native_brain_seed_response):
    raise SystemExit(f"Could not activate native baseline Villager WORK Brain: {native_brain_seed_response!r}")
native_brain_before = ai_pair_sample()
native_brain_after = ai_pair_after_ticks(
    native_brain_before, "native Villager WORK Brain baseline")
native_brain_distance_before = (
    (native_brain_before[0]["x"] - brain_target_x) ** 2
    + (native_brain_before[0]["z"] - brain_target_z) ** 2
) ** 0.5
native_brain_distance_after = (
    (native_brain_after[0]["x"] - brain_target_x) ** 2
    + (native_brain_after[0]["z"] - brain_target_z) ** 2
) ** 0.5
if (native_brain_distance_after > native_brain_distance_before - 0.15
        or "work" not in native_brain_after[0]["brainActiveActivities"]):
    raise SystemExit(
        "Native Villager Brain fixture did not move its own body toward WORK job site: "
        f"{native_brain_distance_before:.3f} -> {native_brain_distance_after:.3f}; "
        f"before={native_brain_before[0]!r}; after={native_brain_after[0]!r}"
    )
print(
    "PASS native Villager WORK Brain control: original body moved toward job site by "
    f"{native_brain_distance_before - native_brain_distance_after:.3f} blocks."
)
# Discard the baseline pair entirely. The baseline Farmer Brain has now
# completed a real WORK trip and legitimately cleared WALK_TARGET; reusing that
# same live Brain would carry post-job state into the swap test. A fresh pair
# keeps the exchange test's native behavior state pristine.
command(f"kill {ai_test_zombie_selector}")
command(f"kill {ai_test_villager_selector}")
command('summon minecraft:zombie 12 80 8 {Tags:["ff_ai_test_zombie"],NoAI:1b,Invulnerable:1b}')
command('summon minecraft:villager 12 80 12 {Tags:["ff_ai_test_villager"],NoAI:1b}')
time.sleep(0.25)
for selector in (ai_test_zombie_selector, ai_test_villager_selector):
    command_until(
        f"freakyfriday debug-clear-ai-goals {selector}",
        lambda response: "DEBUG cleared both native goal selectors" in response
    )
    command_until(
        f"freakyfriday debug-watch-ai-test {selector}",
        lambda response: "DEBUG AI/body phase counters armed" in response
    )
farmer_data = command(
    'data merge entity @e[tag=ff_ai_test_villager,limit=1] '
    '{VillagerData:{profession:"minecraft:farmer",level:1,type:"minecraft:plains"}}'
)
if "Modified entity data" not in farmer_data and "No changes" not in farmer_data:
    raise SystemExit(f"Could not configure fresh swap-test Farmer: {farmer_data!r}")
command_until(
    f"freakyfriday debug-add-forward-goal {ai_test_zombie_selector}",
    lambda response: "DEBUG forward movement goal installed" in response
)

exchange_and_assert_controls_cleared(
    "Initial Villager/Zombie exchange", require_brain_cleanup=True)
# The Villager physical body is now driven by the Zombie mind. Move it out
# of the Zombie body's direct path to the WORK target so two reciprocal bodies
# do not occupy the same narrow navigation corridor during path creation.
command(f"tp {ai_test_villager_selector} 18 80 12")
# Pause the verified Zombie Goal while both bodies settle. Its continued
# eastward movement would make a stationary-ground sample impossible and
# could push the Villager body into the Farmer Brain's path lane.
pause_zombie_goal = command(
    f"freakyfriday debug-remove-forward-goal {ai_test_zombie_selector}"
)
if "DEBUG forward movement goal removed" not in pause_zombie_goal:
    raise SystemExit(f"Could not pause Zombie movement probe before Brain path setup: {pause_zombie_goal!r}")
# Both physical entities were summoned with NoAI=true and their native
# GoalSelectors were cleared before exchange. Keep both body-level AI gates
# closed through grounding and direct path validation; enabling the Zombie
# body here would also enable the Villager Brain now assigned to it, allowing
# that Brain to move the body before the path-seeding phase is complete.
# The bodies were frozen with NoAI during the exchange, so the Zombie's
# onGround flag can remain stale even though its feet are over the solid test
# floor. Reconcile only that fixture flag, with a command-side support-block
# check, then require several stationary grounded samples before pathfinding.
for selector in (ai_test_villager_selector, ai_test_zombie_selector):
    command_until(
        f"freakyfriday debug-ground-ai-test {selector}",
        lambda response: "DEBUG grounded stationary AI test body" in response
    )
wait_for_grounded_pair("Villager/Zombie exchange before Brain path seed")
direct_swapped_zombie_path_response = command(
    f"freakyfriday debug-probe-mob-path {ai_test_zombie_selector}"
)
if "path=canReach=true" not in direct_swapped_zombie_path_response:
    raise SystemExit(
        "Swapped Zombie physical body cannot directly path to the Farmer job site: "
        f"{direct_swapped_zombie_path_response!r}"
    )
command_until(
    f"freakyfriday debug-add-forward-goal {ai_test_zombie_selector}",
    lambda response: "DEBUG forward movement goal installed" in response
)
# Seed the restored controller's native WORK Brain while both controller
# entities are still paused. This prevents an RCON/server-tick race where
# enabling AI can advance a falling/settling body before WALK_TARGET exists,
# causing MoveToTargetSink to try an invalid first path and erase the memory.
brain_seed_response = command(
    f"freakyfriday debug-seed-villager-brain-walk-target {ai_test_villager_selector}"
)
assert_move_target_sink_cooldowns_zero(brain_seed_response, "initial exchange Brain")
if ("DEBUG seeded native Villager WORK Brain WALK_TARGET" not in brain_seed_response
        or "workActive=true" not in brain_seed_response):
    raise SystemExit(f"Villager native WORK Brain could not be activated after exchange: {brain_seed_response!r}")
villager_enable_response = command(
    f"data merge entity @e[tag=ff_ai_test_villager,limit=1] {{NoAI:0b}}"
)
if "Modified entity data" not in villager_enable_response and "No changes" not in villager_enable_response:
    raise SystemExit(f"Could not enable exchanged Villager physical body: {villager_enable_response!r}")
zombie_enable_response = command(
    f"data merge entity @e[tag=ff_ai_test_zombie,limit=1] {{NoAI:0b}}"
)
if ("Modified entity data" not in zombie_enable_response
        and "No changes" not in zombie_enable_response
        and "Nothing changed" not in zombie_enable_response):
    raise SystemExit(f"Could not enable exchanged Zombie physical body: {zombie_enable_response!r}")
swapped_before = ai_pair_sample()
swapped_after = ai_pair_after_ticks(swapped_before, "Zombie mind controlling Villager body")
assert_ai_phase_counts(swapped_before, swapped_after, "Zombie mind controlling Villager body", reciprocal_swap=True)
assert_no_upward_impulse(swapped_before, swapped_after, "Zombie mind controlling Villager body")
villager_body_delta = swapped_after[0]["x"] - swapped_before[0]["x"]
zombie_body_delta = swapped_after[1]["x"] - swapped_before[1]["x"]
if villager_body_delta < 0.25:
    raise SystemExit(f"Zombie mind failed to move the receiving Villager body east: {villager_body_delta:.3f}")
assert_facing_east(swapped_after[0], "Villager body under Zombie mind")
assert_native_control_facing(swapped_after[1], "Zombie mind controlling Villager body", ai_test_zombie_selector)
# The Zombie mind's forward test Goal has already proved the reciprocal
# movement half. Remove it before the native Farmer Brain path test so its
# ongoing motion does not prevent the physical pair from settling.
command(f"freakyfriday debug-remove-forward-goal {ai_test_zombie_selector}")
# The reciprocal side is not a synthetic Goal. The Villager mind's actual
# Brain WALK_TARGET memory must drive the physical Zombie body toward the
# target, while the Zombie mind independently drives the Villager body.

brain_distance_before = ((swapped_before[1]["x"] - brain_target_x) ** 2
                         + (swapped_before[1]["z"] - brain_target_z) ** 2) ** 0.5
brain_distance_after = ((swapped_after[1]["x"] - brain_target_x) ** 2
                        + (swapped_after[1]["z"] - brain_target_z) ** 2) ** 0.5
expected_brain_target = "BlockPos{x=12,y=80,z=15}"
brain_target_after = swapped_after[0]["brainWalkTargetBlock"]
if brain_target_after not in (expected_brain_target, "empty"):
    raise SystemExit(
        "Villager WORK Brain selected an unexpected target while exchanged: "
        f"expected={expected_brain_target} or a completed target; "
        f"beforeTarget={swapped_before[0]['brainWalkTargetBlock']}; "
        f"afterTarget={brain_target_after}; "
        f"activities={swapped_after[0]['brainActiveActivities']}"
    )
# The native Brain may legitimately change its scheduled active Activity
# after the WORK target is installed. Acceptance is based on the retained
# WALK_TARGET plus real recipient-body displacement below, not on forcing the
# Brain to keep the WORK Activity label active for the entire observation window.
# A completed MoveToTargetSink legitimately erases WALK_TARGET once the
# receiving Zombie body reaches its Farmer job-site completion radius. Do not
# treat that normal completion as stale-memory loss; require the physical body
# to be demonstrably at the job site if the transient memory has cleared.
if (brain_target_after == "empty" and brain_distance_after > 1.5):
    raise SystemExit(
        "Villager Brain cleared WALK_TARGET before the receiving Zombie body "
        f"reached its job-site completion radius: distance={brain_distance_after:.3f}; "
        f"after={swapped_after[0]!r}; zombieBody={swapped_after[1]!r}"
    )
if (brain_target_after == expected_brain_target
        and not swapped_after[0]["brainWalkTargetPresent"]):
    raise SystemExit(
        "Villager Brain target text indicated a job site but memory presence was false: "
        f"after={swapped_after[0]!r}"
    )
if swapped_after[0]["brainNearestHostileIsAssignedBody"]:
    raise SystemExit(
        "Villager Brain re-acquired its own receiving Zombie body as NEAREST_HOSTILE: "
        f"after={swapped_after[0]!r}"
    )
if brain_distance_after > brain_distance_before - 0.15:
    raise SystemExit(
        "Villager mind's native Brain WALK_TARGET did not move the receiving Zombie body "
        f"toward its target: {brain_distance_before:.3f} -> {brain_distance_after:.3f}; "
        f"assignedNavigationBefore={swapped_before[0]['assignedNavigation']}; "
        f"assignedNavigationAfter={swapped_after[0]['assignedNavigation']}; "
        f"before={swapped_before[0]!r}; after={swapped_after[0]!r}"
    )
# The Zombie body now belongs to the Villager's native Brain. Its natural
# movement is valid; it must be judged by the Villager controller counters,
# not incorrectly required to remain stationary.

exchange_and_assert_controls_cleared(
    "Villager/Zombie reversal", require_brain_cleanup=True)
# Freeze both controllers immediately after reversal. The restored Villager
# Brain is re-seeded only after the physical bodies are positioned and grounded.
reverse_villager_pause_response = command(
    f"data merge entity @e[tag=ff_ai_test_villager,limit=1] {{NoAI:1b}}"
)
if ("Modified entity data" not in reverse_villager_pause_response
        and "No changes" not in reverse_villager_pause_response
        and "Nothing changed" not in reverse_villager_pause_response):
    raise SystemExit(f"Could not pause restored Villager Brain during body settling: {reverse_villager_pause_response!r}")
reverse_zombie_pause_response = command(
    f"data merge entity @e[tag=ff_ai_test_zombie,limit=1] {{NoAI:1b}}"
)
if ("Modified entity data" not in reverse_zombie_pause_response
        and "No changes" not in reverse_zombie_pause_response
        and "Nothing changed" not in reverse_zombie_pause_response):
    raise SystemExit(f"Could not pause restored Zombie mind during body settling: {reverse_zombie_pause_response!r}")
# After reversal the Zombie is once again a separate hostile near the
# restored Villager body. Move it beyond the Villager sensor radius so this
# WORK-activity assertion tests the restored Brain, not legitimate panic.
command(f"tp {ai_test_zombie_selector} 30 80 8")
# The other mind legitimately moved the Villager body during the swapped
# phase. Return the restored Brain body to the isolated lane start so its
# original WORK job-site path is reachable and the movement test is directional.
command(f"tp {ai_test_villager_selector} 12 80 8")
for selector in (ai_test_villager_selector, ai_test_zombie_selector):
    command_until(
        f"freakyfriday debug-ground-ai-test {selector}",
        lambda response: "DEBUG grounded stationary AI test body" in response
    )
wait_for_grounded_pair("Villager/Zombie reversal before Brain path seed")
direct_reversed_villager_path_response = command(
    f"freakyfriday debug-probe-mob-path {ai_test_villager_selector}"
)
if "path=canReach=true" not in direct_reversed_villager_path_response:
    raise SystemExit(
        "Restored Villager physical body cannot directly path to its Farmer job site: "
        f"{direct_reversed_villager_path_response!r}"
    )
# Restore the WORK target while the Villager's AI is paused. If the first
# post-reversal tick runs before this memory exists, MoveToTargetSink may see
# a body still settling from teleport/grounding, fail its initial path request,
# and erase WALK_TARGET. Seeding first makes its first active Brain tick
# deterministic without bypassing the native Work activity or path sink.
reverse_brain_seed_response = command(
    f"freakyfriday debug-seed-villager-brain-walk-target {ai_test_villager_selector}"
)
assert_move_target_sink_cooldowns_zero(reverse_brain_seed_response, "reversed Brain")
if ("DEBUG seeded native Villager WORK Brain WALK_TARGET" not in reverse_brain_seed_response
        or "workActive=true" not in reverse_brain_seed_response):
    raise SystemExit(f"Villager WORK Brain could not be restored after reversal: {reverse_brain_seed_response!r}")
# Reinstall the previously verified Zombie Goal only while the Zombie remains
# paused, then enable both native controllers for their first post-reversal tick.
command_until(
    f"freakyfriday debug-add-forward-goal {ai_test_zombie_selector}",
    lambda response: "DEBUG forward movement goal installed" in response
)
reverse_villager_enable_response = command(
    f"data merge entity @e[tag=ff_ai_test_villager,limit=1] {{NoAI:0b}}"
)
if "Modified entity data" not in reverse_villager_enable_response and "No changes" not in reverse_villager_enable_response:
    raise SystemExit(f"Could not enable restored Villager Brain controller: {reverse_villager_enable_response!r}")
reverse_zombie_enable_response = command(
    f"data merge entity @e[tag=ff_ai_test_zombie,limit=1] {{NoAI:0b}}"
)
if "Modified entity data" not in reverse_zombie_enable_response and "No changes" not in reverse_zombie_enable_response:
    raise SystemExit(f"Could not enable reversed Zombie Goal controller: {reverse_zombie_enable_response!r}")
reverse_before = ai_pair_sample()
# Capture the restored controllers while both bodies are still actively
# navigating. The WORK target is intentionally close, so a full 24-tick
# window can complete the path and erase the movement-facing vector before
# the facing assertions run.
reverse_after = ai_pair_after_ticks(
    reverse_before, "native minds after reversal", minimum_ticks=8
)
assert_ai_phase_counts(reverse_before, reverse_after, "Zombie mind after reversal", reciprocal_swap=False)
assert_no_upward_impulse(reverse_before, reverse_after, "Zombie mind after reversal")
villager_reverse_distance_before = (
    (reverse_before[0]["x"] - brain_target_x) ** 2
    + (reverse_before[0]["z"] - brain_target_z) ** 2
) ** 0.5
villager_reverse_distance_after = (
    (reverse_after[0]["x"] - brain_target_x) ** 2
    + (reverse_after[0]["z"] - brain_target_z) ** 2
) ** 0.5
zombie_reverse_delta = reverse_after[1]["x"] - reverse_before[1]["x"]
if villager_reverse_distance_after > villager_reverse_distance_before - 0.15:
    raise SystemExit(
        "Restored Villager Brain failed to move its original body toward WORK job site: "
        f"{villager_reverse_distance_before:.3f} -> {villager_reverse_distance_after:.3f}; "
        f"before={reverse_before[0]!r}; after={reverse_after[0]!r}"
    )
if zombie_reverse_delta < 0.25:
    raise SystemExit(f"Reversed Zombie mind failed to move its restored Zombie body: {zombie_reverse_delta:.3f}")
assert_native_control_facing(reverse_after[0], "Villager Brain after reversal", ai_test_villager_selector)
assert_facing_east(reverse_after[1], "Zombie body after reversal")
assert_native_control_facing(reverse_after[1], "Zombie mind after reversal", ai_test_zombie_selector)
print(
    "PASS reciprocal Mob-to-Mob receiving-body tests: Zombie mind Goal moved Villager body "
    f"{villager_body_delta:.3f}; Villager Brain moved Zombie body toward WORK target by {brain_distance_before - brain_distance_after:.3f}; "
    f"after reversal Villager Brain moved restored body {villager_reverse_distance_before - villager_reverse_distance_after:.3f}, "
    f"Zombie mind moved restored Zombie body {zombie_reverse_delta:.3f}; reciprocal controller Mob.tick/serverAiStep counts, "
    "facing/grounding and no vertical impulse verified."
)
command(f"freakyfriday debug-remove-forward-goal {ai_test_zombie_selector}")
command(f"kill {ai_test_villager_selector}")
command(f"kill {ai_test_zombie_selector}")

def run_generic_reciprocal_pair(first_type, first_tag, second_type, second_tag, label):
    # Keep the Skeleton safely shaded during its live ticks without limiting
    # the test lane's horizontal travel or body collision envelope.
    command("fill 8 84 4 28 84 16 minecraft:stone")
    first_selector = f"@e[type=minecraft:{first_type},tag={first_tag},limit=1]"
    second_selector = f"@e[type=minecraft:{second_type},tag={second_tag},limit=1]"
    command(f'summon minecraft:{first_type} 12 80 8 {{Tags:["{first_tag}"],NoAI:1b}}')
    command(f'summon minecraft:{second_type} 12 80 12 {{Tags:["{second_tag}"],NoAI:1b}}')
    for selector, tag in ((first_selector, first_tag), (second_selector, second_tag)):
        command_until(
            f"freakyfriday debug-clear-ai-goals {selector}",
            lambda response: "DEBUG cleared both native goal selectors" in response
        )
        command_until(
            f"data merge entity @e[tag={tag},limit=1] {{NoAI:0b}}",
            lambda response: "Modified entity data" in response or "No changes" in response
        )
        command_until(
            f"freakyfriday debug-watch-ai-test {selector}",
            lambda response: "DEBUG AI/body phase counters armed" in response
        )
        command_until(
            f"freakyfriday debug-add-forward-goal {selector}",
            lambda response: "DEBUG forward movement goal installed" in response
        )

    # Both minds have independent native movement goals. The exchange must
    # cause each goal to drive the other physical body, in both directions.
    exchange_and_assert_controls_cleared(label + " initial exchange", first_selector, second_selector)
    before = ai_pair_sample(first_selector, second_selector)
    after = ai_pair_after_ticks(
        before, label + " reciprocal receiving-body movement",
        first_selector=first_selector, second_selector=second_selector
    )
    assert_ai_phase_counts(before, after, label + " reciprocal exchange", reciprocal_swap=True)
    assert_no_upward_impulse(before, after, label + " reciprocal exchange")
    first_body_delta = after[0]["x"] - before[0]["x"]
    second_body_delta = after[1]["x"] - before[1]["x"]
    if first_body_delta < 0.25 or second_body_delta < 0.25:
        raise SystemExit(
            f"{label}: each incoming mind must move its receiving body east; "
            f"first={first_body_delta:.3f}, second={second_body_delta:.3f}; "
            f"before={before!r}; after={after!r}"
        )
    assert_facing_east(after[0], label + " first receiving body")
    assert_facing_east(after[1], label + " second receiving body")
    assert_native_control_facing(after[0], label + " first mind on second body", first_selector)
    assert_native_control_facing(after[1], label + " second mind on first body", second_selector)

    exchange_and_assert_controls_cleared(label + " reversal", first_selector, second_selector)
    reverse_before = ai_pair_sample(first_selector, second_selector)
    reverse_after = ai_pair_after_ticks(
        reverse_before, label + " restored native-body movement",
        first_selector=first_selector, second_selector=second_selector
    )
    assert_ai_phase_counts(reverse_before, reverse_after, label + " reversal", reciprocal_swap=False)
    assert_no_upward_impulse(reverse_before, reverse_after, label + " reversal")
    first_reverse_delta = reverse_after[0]["x"] - reverse_before[0]["x"]
    second_reverse_delta = reverse_after[1]["x"] - reverse_before[1]["x"]
    if first_reverse_delta < 0.25 or second_reverse_delta < 0.25:
        raise SystemExit(
            f"{label}: restored minds failed to move their original bodies; "
            f"first={first_reverse_delta:.3f}, second={second_reverse_delta:.3f}"
        )
    assert_facing_east(reverse_after[0], label + " first body after reversal")
    assert_facing_east(reverse_after[1], label + " second body after reversal")

    command(f"freakyfriday debug-remove-forward-goal {first_selector}")
    command(f"freakyfriday debug-remove-forward-goal {second_selector}")
    command(f"kill {first_selector}")
    command(f"kill {second_selector}")
    print(
        f"PASS {label}: reciprocal movement first={first_body_delta:.3f}, "
        f"second={second_body_delta:.3f}; reversal movement first={first_reverse_delta:.3f}, "
        f"second={second_reverse_delta:.3f}; cross-body controller ticks, facing, grounding, "
        "and no vertical impulse verified."
    )

run_generic_reciprocal_pair("chicken", "ff_chicken_pair", "zombie", "ff_chicken_zombie", "Chicken/Zombie")
run_generic_reciprocal_pair("skeleton", "ff_skeleton_pair", "zombie", "ff_skeleton_zombie", "Skeleton/Zombie")
run_generic_reciprocal_pair("creeper", "ff_creeper_pair", "zombie", "ff_creeper_zombie", "Creeper/Zombie")


# Verify real vanilla Zombie AI, not a test-injected Goal. The Zombie keeps its
# registered NearestAttackableTargetGoal<Villager> and MeleeAttackGoal instances;
# a separate stationary Villager is the only valid target in the recipient
# body's surroundings. During exchange the Zombie mind must acquire and pursue
# that target from the Villager body. Reversal repeats the same check from the
# restored Zombie body.
native_zombie_selector = "@e[type=minecraft:zombie,tag=ff_native_zombie_mind,limit=1]"
native_villager_selector = "@e[type=minecraft:villager,tag=ff_native_villager_body,limit=1]"
native_target_selector = "@e[type=minecraft:villager,tag=ff_native_villager_target,limit=1]"
for summon in (
    'summon minecraft:zombie 30 80 20 {Tags:["ff_native_zombie_mind"],NoAI:1b,PersistenceRequired:1b}',
    'summon minecraft:villager 40 80 4 {Tags:["ff_native_villager_body"],NoAI:1b,PersistenceRequired:1b}',
    'summon minecraft:villager 48 80 4 {Tags:["ff_native_villager_target"],NoAI:1b,PersistenceRequired:1b}'
):
    response = command(summon)
    if "Summoned new " not in response:
        raise SystemExit(f"Could not create native Zombie pursuit fixture: {summon!r}: {response!r}")
target_protection = command(
    f"effect give {native_target_selector} minecraft:resistance infinite 3 true"
)
if "Applied effect" not in target_protection:
    raise SystemExit(f"Could not protect the native Zombie pursuit target: {target_protection!r}")
for selector in (native_villager_selector, native_zombie_selector):
    command_until(
        f"freakyfriday debug-watch-ai-test {selector}",
        lambda response: "DEBUG AI/body phase counters armed" in response
    )
    command_until(
        f"freakyfriday debug-ground-ai-test {selector}",
        lambda response: "DEBUG grounded stationary AI test body" in response
    )

exchange_and_assert_controls_cleared(
    "Native Zombie goal exchange",
    first_selector=native_villager_selector,
    second_selector=native_zombie_selector
)
for selector in (native_villager_selector, native_zombie_selector):
    enabled = command(f"data merge entity {selector} {{NoAI:0b}}")
    if "Modified entity data" not in enabled and "No changes" not in enabled:
        raise SystemExit(f"Could not enable the native AI body after exchange: {selector}: {enabled!r}")
native_before = ai_pair_sample(
    first_selector=native_villager_selector, second_selector=native_zombie_selector
)
native_after = ai_pair_after_ticks(
    native_before, "native Zombie target acquisition and pursuit on Villager body",
    minimum_ticks=48,
    first_selector=native_villager_selector, second_selector=native_zombie_selector
)
assert_ai_phase_counts(
    native_before, native_after, "native Zombie pursuit on Villager body",
    reciprocal_swap=True, require_forward_goal=False
)
assert_no_upward_impulse(native_before, native_after, "native Zombie pursuit on Villager body")
zombie_mind_after = native_after[1]
if zombie_mind_after["nativeTargetType"] != "Villager":
    raise SystemExit(
        "Zombie mind did not acquire a native Villager target while inhabiting the receiving Villager body: "
        f"targetType={zombie_mind_after['nativeTargetType']}; state={zombie_mind_after!r}"
    )
if zombie_mind_after["nativeTargetUuid"] == zombie_mind_after["assignedBody"]:
    raise SystemExit(
        "Zombie mind selected its own receiving physical body as the native target: "
        f"{zombie_mind_after!r}"
    )
target_x, target_z = zombie_mind_after["nativeTargetX"], zombie_mind_after["nativeTargetZ"]
if abs(target_x - 48.0) > 1.0 or abs(target_z - 4.0) > 1.0:
    raise SystemExit(
        "Zombie mind acquired an unexpected Villager instead of the isolated test target: "
        f"target=({target_x:.2f},{target_z:.2f}); state={zombie_mind_after!r}"
    )
initial_native_distance = ((native_before[0]["x"] - target_x) ** 2
                           + (native_before[0]["z"] - target_z) ** 2) ** 0.5
final_native_distance = zombie_mind_after["assignedTargetDistance"]
if final_native_distance > initial_native_distance - 0.75:
    raise SystemExit(
        "Zombie mind acquired a target but its receiving Villager body did not pursue it: "
        f"distance={initial_native_distance:.3f}->{final_native_distance:.3f}; "
        f"before={native_before!r}; after={native_after!r}"
    )
def assert_facing_target(controller_sample, x, z, label):
    # The entity selector resolves the persistent controller host. Facing and
    # position belong to its assigned physical body, reported separately by the
    # atomic debug snapshot; never compare the hidden host's yaw with a target
    # selected from the receiving body's surroundings.
    dx = x - controller_sample["assignedBodyX"]
    dz = z - controller_sample["assignedBodyZ"]
    if (dx * dx + dz * dz) ** 0.5 < 0.75:
        return  # At contact range, attack animation can outlast movement-facing.
    desired_yaw = __import__("math").degrees(__import__("math").atan2(-dx, dz))
    body_yaw = controller_sample["assignedBodyYaw"]
    difference = abs(((body_yaw - desired_yaw + 180.0) % 360.0) - 180.0)
    if difference > 45.0:
        raise SystemExit(
            f"{label}: receiving physical body did not face its native target; "
            f"bodyPos=({controller_sample['assignedBodyX']:.2f},"
            f"{controller_sample['assignedBodyZ']:.2f}) "
            f"yaw={body_yaw:.1f}, desired={desired_yaw:.1f}, error={difference:.1f}"
        )
assert_facing_target(native_after[0], target_x, target_z, "Villager body under native Zombie mind")
print(
    "PASS native Zombie GoalSelector across body exchange: original target and melee goals acquired "
    f"Villager {zombie_mind_after['nativeTargetUuid']}; receiving Villager body closed distance "
    f"{initial_native_distance:.3f}->{final_native_distance:.3f}; exact controller/physical tick counts held."
)

exchange_and_assert_controls_cleared(
    "Native Zombie goal reversal",
    first_selector=native_villager_selector,
    second_selector=native_zombie_selector
)
for selector in (native_villager_selector, native_zombie_selector):
    frozen = command(f"data merge entity {selector} {{NoAI:1b}}")
    if "Modified entity data" not in frozen and "No changes" not in frozen:
        raise SystemExit(f"Could not freeze native AI bodies before reversal setup: {selector}: {frozen!r}")
command(f"tp {native_zombie_selector} 40 80 4")
command(f"tp {native_villager_selector} 30 80 20")
for selector in (native_villager_selector, native_zombie_selector):
    command_until(
        f"freakyfriday debug-ground-ai-test {selector}",
        lambda response: "DEBUG grounded stationary AI test body" in response
    )
for selector in (native_villager_selector, native_zombie_selector):
    enabled = command(f"data merge entity {selector} {{NoAI:0b}}")
    if "Modified entity data" not in enabled and "No changes" not in enabled:
        raise SystemExit(f"Could not re-enable native AI after reversal: {selector}: {enabled!r}")
reverse_native_before = ai_pair_sample(
    first_selector=native_villager_selector, second_selector=native_zombie_selector
)
reverse_native_after = ai_pair_after_ticks(
    reverse_native_before, "restored native Zombie target acquisition and pursuit",
    minimum_ticks=48,
    first_selector=native_villager_selector, second_selector=native_zombie_selector
)
assert_ai_phase_counts(
    reverse_native_before, reverse_native_after, "native Zombie pursuit after reversal",
    reciprocal_swap=False, require_forward_goal=False
)
assert_no_upward_impulse(
    reverse_native_before, reverse_native_after, "native Zombie pursuit after reversal"
)
restored_zombie_mind = reverse_native_after[1]
if restored_zombie_mind["nativeTargetType"] != "Villager":
    raise SystemExit(
        "Reversed Zombie mind did not reacquire its native Villager target: "
        f"{restored_zombie_mind!r}"
    )
reverse_initial_distance = ((reverse_native_before[1]["x"] - target_x) ** 2
                            + (reverse_native_before[1]["z"] - target_z) ** 2) ** 0.5
reverse_final_distance = restored_zombie_mind["assignedTargetDistance"]
if reverse_final_distance > reverse_initial_distance - 0.75:
    raise SystemExit(
        "Restored Zombie body did not pursue its native target after reversal: "
        f"distance={reverse_initial_distance:.3f}->{reverse_final_distance:.3f}; "
        f"before={reverse_native_before!r}; after={reverse_native_after!r}"
    )
assert_facing_target(
    reverse_native_after[1], target_x, target_z, "Zombie body after native mind reversal"
)
print(
    "PASS native Zombie GoalSelector after reversal: restored Zombie body reacquired and pursued "
    f"the same Villager target; distance {reverse_initial_distance:.3f}->{reverse_final_distance:.3f}."
)
for selector in (native_zombie_selector, native_villager_selector, native_target_selector):
    command(f"kill {selector}")

# The initial Zombie may have been removed by the Creeper fuse test. Spawn a
# fresh, tagged target only after all reciprocal Mob tests so possession does
# not depend on an entity that an earlier test could have killed.
fresh_player_zombie = command(
    'summon minecraft:zombie 0 80 0 {Tags:["ff_player_possession_test"],NoAI:0b}'
)
if "Summoned new Zombie" not in fresh_player_zombie:
    raise SystemExit(f"Could not spawn the dedicated Player/Mob possession target: {fresh_player_zombie!r}")
zombie_selector = "@e[type=minecraft:zombie,tag=ff_player_possession_test,limit=1]"

# Exercise the same possession transaction used by the book's NPC-to-player
# route, with a real ServerPlayer registered on the live dedicated server.
# The fixture injects a forward input sample because CI has no remote client.
possess_command = f"freakyfriday debug-player-possess {zombie_selector}"
possess_start_response = command(possess_command)
if "DEBUG ServerPlayer fixture failed" in possess_start_response:
    raise SystemExit(f"NPC-to-player possession fixture failed: {possess_start_response!r}")
for marker in ("originalInventoryOnSurrogate=true", "accountInventoryShowsMob=true",
               "accountEntityRemoved=true", "surrogateDistinct=true"):
    if marker not in possess_start_response:
        raise SystemExit(f"Possession start did not prove independent body/inventory ownership: {marker}: {possess_start_response!r}")

status_command = "freakyfriday debug-player-possession-status"
# The start command is stateful and is sent exactly once. Poll only the
# read-only status command because RCON can return a delayed start response.
initial_status = command_until(status_command,
                               lambda response: "DEBUG ServerPlayer possession active=true" in response)
# Allow natural ticks so player input moves the NPC body while the NPC mind's
# native MoveControl independently moves the original ServerPlayer body.
for _ in range(12):
    time.sleep(0.2)
    status = command(status_command)
    if "active=true" not in status:
        raise SystemExit("NPC-to-player possession ended unexpectedly during its live tick test")

import re
def status_number(name, response):
    match = re.search(rf"(?:^|\s){name}=([0-9.]+)", response)
    if not match:
        raise SystemExit(f"Missing {name} in possession status: {response!r}")
    return float(match.group(1))

for required_flag in ("cameraMatchesNpc=true", "playerMindOnNpc=true", "npcMindOnPlayer=true",
                      "accountEntityRemoved=true", "surrogateDistinct=true", "accountNotInLevel=true",
                      "surrogateEntityInLevel=true", "identityDistinct=true",
                      "connectionBoundToAccount=true", "accountPlayerListRetained=true",
                      "surrogateRetainsOriginalDiamond=true", "accountInventoryShowsMob=true"):
    if required_flag not in status:
        raise SystemExit(f"NPC-to-player possession invariant failed: {required_flag}: {status!r}")
player_delta = status_number("playerDelta", status)
player_takeover_progress = status_number("playerTakeoverProgress", status)
npc_delta = status_number("npcDelta", status)
npc_forward_delta = status_number("npcForwardDelta", status)
initial_ai_phases = status_number("npcAiPhases", initial_status)
if player_delta < 0.75 or player_takeover_progress < 0.75:
    raise SystemExit(
        f"NPC mind did not move the independent surrogate Player body: "
        f"distance={player_delta}, +X progress={player_takeover_progress}"
    )
if npc_delta < 0.10:
    raise SystemExit(f"NPC physical body did not respond to captured player input: delta={npc_delta}")
if npc_forward_delta < 0.10:
    raise SystemExit(
        f"NPC physical body moved backward or failed to follow its look direction: "
        f"forward delta={npc_forward_delta}"
    )
ai_phases = status_number("npcAiPhases", status)
if initial_ai_phases is None or ai_phases <= initial_ai_phases:
    raise SystemExit(
        f"NPC native AI did not advance on the surrogate Player body: "
        f"AI phases {initial_ai_phases} -> {ai_phases}"
    )
print(f"PASS embedded-connection possession fixture only (NOT a connected-client test): account entity is removed, surrogate has its own UUID/entity ID, "
      f"NPC mind moves surrogate Player body ({player_delta:.3f}, +X={player_takeover_progress:.3f}), "
      f"player mind moves Mob body ({npc_delta:.3f}, +Z={npc_forward_delta:.3f}), "
      f"NPC native AI phases advance ({initial_ai_phases:.0f}->{ai_phases:.0f})")

end_response = command("freakyfriday debug-player-possession-end")
if "DEBUG ServerPlayer possession ended" not in end_response or "originalAccountRestored=true" not in end_response or "surrogateRemoved=true" not in end_response or "originalInventoryRestored=true" not in end_response:
    raise SystemExit(f"ServerPlayer possession cleanup did not complete: {end_response!r}")
inactive = command("freakyfriday debug-player-possession-status")
if "no ServerPlayer possession fixture is active" not in inactive:
    raise SystemExit(f"Possession fixture remained active after cleanup: {inactive!r}")
print("PASS live ServerPlayer possession cleanup: account camera and controller mappings restored")

# A Bat has a species-specific resting flag and flight logic. Possessing one
# must release its native resting state and let the generic input bridge drive
# real vertical movement, not merely recognize a flight-capable controller.
bat_ai_response = command(f"data merge entity {bat_selector} {{NoAI:0b}}")
if "Modified entity data" not in bat_ai_response and "No changes" not in bat_ai_response:
    raise SystemExit(f"Could not enable the isolated Bat before its flight test: {bat_ai_response!r}")
bat_possess_response = command(f"freakyfriday debug-player-possess {bat_selector}")
if "DEBUG ServerPlayer fixture failed" in bat_possess_response:
    raise SystemExit(f"Bat possession fixture failed: {bat_possess_response!r}")
bat_initial = command_until(status_command,
    lambda response: "DEBUG ServerPlayer possession active=true" in response)
for _ in range(12):
    time.sleep(0.2)
    bat_status = command(status_command)
    if "active=true" not in bat_status:
        raise SystemExit("Bat possession ended unexpectedly during its live flight test")
for required_flag in ("cameraMatchesNpc=true", "playerMindOnNpc=true", "npcMindOnPlayer=true",
                      "accountEntityRemoved=true", "surrogateDistinct=true", "accountNotInLevel=true",
                      "surrogateEntityInLevel=true", "identityDistinct=true",
                      "connectionBoundToAccount=true", "accountPlayerListRetained=true",
                      "npcResting=false", "npcNoGravity=true"):
    if required_flag not in bat_status:
        raise SystemExit(f"Bat possession invariant failed: {required_flag}: {bat_status!r}")
bat_y_delta = status_number("npcYDelta", bat_status)
bat_forward_delta = status_number("npcForwardDelta", bat_status)
if bat_y_delta < 0.10:
    raise SystemExit(f"Bat did not fly upward under jump input; vertical delta={bat_y_delta}")
if bat_forward_delta < 0.10:
    raise SystemExit(f"Bat did not move forward under combined forward+jump input; Z delta={bat_forward_delta}")
print(f"PASS embedded-connection Bat possession fixture only (NOT a connected-client test): native resting state was released and body flew "
      f"upward ({bat_y_delta:.3f}) and forward ({bat_forward_delta:.3f})")

bat_end = command("freakyfriday debug-player-possession-end")
if "DEBUG ServerPlayer possession ended" not in bat_end or "originalAccountRestored=true" not in bat_end or "surrogateRemoved=true" not in bat_end or "originalInventoryRestored=true" not in bat_end:
    raise SystemExit(f"Bat possession cleanup did not complete: {bat_end!r}")
bat_inactive = command(status_command)
if "no ServerPlayer possession fixture is active" not in bat_inactive:
    raise SystemExit(f"Bat possession fixture remained active after cleanup: {bat_inactive!r}")
print("PASS Bat possession cleanup: original resting and gravity state restored")

# Stop the server cleanly over its authenticated control channel.
send_packet(sock, 51, 2, "stop")
sock.close()
PY

set +e
wait "$SERVER_PID"
SERVER_STATUS=$?
set -e
trap - EXIT
if [[ "$SERVER_STATUS" -ne 0 ]]; then
  echo "runServer exited with status $SERVER_STATUS after the RCON stop command."
  tail -n 160 "$CONSOLE_LOG" || true
  exit "$SERVER_STATUS"
fi

if ! grep -Fq 'Freaky Friday 26.2 native Mob AI observer is active' "$CONSOLE_LOG" "$LOG_FILE" 2>/dev/null; then
  echo "The 26.2 server accepted the debug exchange/tick commands, but the Mob.serverAiStep observer did not report an active AI tick."
  tail -n 160 "$CONSOLE_LOG" || true
  tail -n 160 "$LOG_FILE" || true
  exit 1
fi

if [[ "$(grep -h -F 'DEBUG exchange result:' "$CONSOLE_LOG" "$LOG_FILE" 2>/dev/null | wc -l)" -lt 2 ]]; then
  echo "The debug exchange/reversal commands did not both reach native controller/body binding."
  exit 1
fi
if ! grep -h -E 'body .*\(entity\.minecraft\.zombie\) now runs controller .*\(entity\.minecraft\.creeper\)' "$CONSOLE_LOG" "$LOG_FILE" >/dev/null 2>&1; then
  echo "The Zombie body was not assigned the Creeper controller during the first exchange."
  exit 1
fi
if ! grep -h -E 'body .*\(entity\.minecraft\.creeper\) now runs controller .*\(entity\.minecraft\.zombie\)' "$CONSOLE_LOG" "$LOG_FILE" >/dev/null 2>&1; then
  echo "The Creeper body was not assigned the Zombie controller during the first exchange."
  exit 1
fi
echo "PASS SERVER INSTRUMENTATION ONLY: dedicated 26.2 server loaded the AI hooks; controller tick/fuse state continued across mapping changes. This does NOT prove the receiving body enacted the mind, cross-species behavior, or connected-client possession."
