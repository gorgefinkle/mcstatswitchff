#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/.."

RUN_DIR="runs/client"
LOG_FILE="$RUN_DIR/logs/latest.log"
CONSOLE_LOG="build/reports/freakyfriday/client-mixin-smoke-console.log"
mkdir -p "$RUN_DIR" "$(dirname "$CONSOLE_LOG")"
rm -f "$LOG_FILE" "$CONSOLE_LOG"

# Save the exact Mojang-mapped 26.2 HUD bytecode used by this NeoForge build.
# This keeps Mixin redirects pinned to the method owners/call sites that ship.
HUD_JAR="$(find build/moddev/artifacts -name 'minecraft-patched-26.2.0.95.jar' -print -quit)"
HUD_DUMP="build/reports/freakyfriday/Hud-26.2-javap.txt"
if [[ -z "$HUD_JAR" || ! -f "$HUD_JAR" ]]; then
  echo "Could not locate the patched Minecraft 26.2 client jar for HUD inspection."
  find build/moddev/artifacts -maxdepth 1 -type f -name '*.jar' -print || true
  exit 1
fi
javap -classpath "$HUD_JAR" -p -c net.minecraft.client.gui.Hud > "$HUD_DUMP"
echo "HUD bytecode inspection saved to $HUD_DUMP"

PLAYER_DUMP="build/reports/freakyfriday/LocalPlayer-26.2-javap.txt"
javap -classpath "$HUD_JAR" -p -c net.minecraft.client.player.LocalPlayer > "$PLAYER_DUMP"
echo "LocalPlayer bytecode inspection saved to $PLAYER_DUMP"
if ! grep -Fq "tick();" "$PLAYER_DUMP" \
    || ! grep -Fq "sendPosition" "$PLAYER_DUMP" \
    || ! grep -Fq "isControlledCamera" "$PLAYER_DUMP" \
    || ! grep -Fq "ServerboundPlayerInputPacket" "$PLAYER_DUMP" \
    || ! grep -Fq "ServerboundMovePlayerPacket" "$PLAYER_DUMP"; then
  echo "The mapped 26.2 LocalPlayer bytecode did not contain the expected input packet, movement packet, and camera-guard paths."
  grep -n -E "sendChanges|sendPosition|isControlledCamera|ServerboundPlayerInputPacket|ServerboundMovePlayerPacket" "$PLAYER_DUMP" || true
  exit 1
fi
grep -n -E "sendChanges|sendPosition|isControlledCamera|ServerboundPlayerInputPacket|ServerboundMovePlayerPacket" "$PLAYER_DUMP" | head -n 100 || true
grep -n -E 'extract(PlayerHealth|HealthLevel|ArmorLevel|FoodLevel|AirLevel|Hearts|Armor)|getCameraPlayer|getHealth|getAttributeValue|getAbsorptionAmount' "$HUD_DUMP" | head -n 100 || true

if ! command -v xvfb-run >/dev/null 2>&1; then
  echo "xvfb-run is required for the graphical-client smoke test."
  exit 1
fi

# Launch the real 26.2 client under a virtual X server. The process is expected
# to remain open at the title screen, so timeout is the normal exit mechanism.
# Verbose Mixin logging proves the client-only camera and health HUD mixins are
# applied to the real Minecraft classes, rather than merely present in the JAR.
set +e
timeout --signal=INT --kill-after=10s 70s \
  xvfb-run -a env LIBGL_ALWAYS_SOFTWARE=1 \
  JAVA_TOOL_OPTIONS="-Dmixin.debug.verbose=true" \
  ./gradlew runClient --no-daemon --console=plain >"$CONSOLE_LOG" 2>&1
CLIENT_STATUS=$?
set -e

if [[ "$CLIENT_STATUS" -ne 124 && "$CLIENT_STATUS" -ne 130 && "$CLIENT_STATUS" -ne 137 ]]; then
  echo "The 26.2 graphical client exited unexpectedly (status=$CLIENT_STATUS)."
  tail -n 180 "$CONSOLE_LOG" || true
  tail -n 180 "$LOG_FILE" || true
  exit 1
fi

if [[ ! -f "$LOG_FILE" ]]; then
  echo "The 26.2 client did not create its game log."
  tail -n 180 "$CONSOLE_LOG" || true
  exit 1
fi

COMBINED_LOG="$(mktemp)"
cat "$CONSOLE_LOG" "$LOG_FILE" > "$COMBINED_LOG"

for mixin in LocalPlayerPossessionPacketsMixin ClientEntityTurnCameraMixin HudPossessionHealthMixin InventoryScreenPossessionPreviewMixin; do
  if ! grep -F "Mixing $mixin" "$COMBINED_LOG" >/dev/null 2>&1; then
    echo "The running client did not report applying $mixin."
    tail -n 180 "$CONSOLE_LOG" || true
    tail -n 180 "$LOG_FILE" || true
    rm -f "$COMBINED_LOG"
    exit 1
  fi
  echo "PASS graphical client applied $mixin to the Minecraft 26.2 client."
done

if grep -E "MixinTransformerError|Critical injection failure|InvalidInjectionException|Mixin apply failed|NoClassDefFoundError" "$COMBINED_LOG" >/dev/null 2>&1; then
  echo "The client log contains a Mixin application or class-loading failure."
  grep -E "MixinTransformerError|Critical injection failure|InvalidInjectionException|Mixin apply failed|NoClassDefFoundError" "$COMBINED_LOG" || true
  rm -f "$COMBINED_LOG"
  exit 1
fi

if ! grep -E "Setting user:|Reloading ResourceManager|Minecraft main menu|OpenAL initialized" "$LOG_FILE" >/dev/null 2>&1; then
  echo "The client loaded mixins but did not reach a recognizable game initialization milestone."
  tail -n 180 "$LOG_FILE" || true
  rm -f "$COMBINED_LOG"
  exit 1
fi

rm -f "$COMBINED_LOG"
echo "PASS 26.2 graphical client initialized and applied possession packet-sender, camera-look, and health-HUD mixins without Mixin errors."
