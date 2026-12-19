#!/usr/bin/env bash
set -euo pipefail

PROJECT_ROOT="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
bash "$PROJECT_ROOT/compile.sh"

# Opens one local game process in a new terminal window.
launch_player() {
    local player="$1"
    local command
    printf -v command 'cd %q && exec java -cp %q fogchess.Main %q --verbose' \
        "$PROJECT_ROOT" "$PROJECT_ROOT/lib/*:$PROJECT_ROOT/target/classes" "$player"

    case "$(uname -s)" in
        Darwin)
            osascript - "$PROJECT_ROOT" "$command" <<'APPLESCRIPT'
on run argv
    set projectRoot to item 1 of argv
    set commandText to item 2 of argv
    tell application "Terminal"
        activate
        do script commandText
    end tell
end run
APPLESCRIPT
            ;;
        Linux)
            if command -v gnome-terminal >/dev/null 2>&1; then
                gnome-terminal -- bash -lc "$command; exec bash" &
            elif command -v konsole >/dev/null 2>&1; then
                konsole -e bash -lc "$command; exec bash" &
            elif command -v xfce4-terminal >/dev/null 2>&1; then
                xfce4-terminal --hold --command "bash -lc '$command'" &
            elif command -v xterm >/dev/null 2>&1; then
                xterm -e bash -lc "$command; exec bash" &
            elif command -v x-terminal-emulator >/dev/null 2>&1; then
                x-terminal-emulator -e bash -lc "$command; exec bash" &
            else
                echo "No supported terminal emulator found (gnome-terminal, konsole, xfce4-terminal, or xterm)." >&2
                return 1
            fi
            ;;
        *)
            echo "run-four.sh supports macOS and Linux; found $(uname -s)." >&2
            return 1
            ;;
    esac
}

for player in 1 2 3 4; do
    launch_player "$player"
done
