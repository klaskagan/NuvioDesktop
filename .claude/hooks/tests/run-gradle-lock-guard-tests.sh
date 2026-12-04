#!/usr/bin/env bash
# Runs gradle-lock-guard.sh on every case in gradle-lock-guard.cases:
# "<deny|allow><TAB><command>", where \n in the command stands for a new line.
# Add a case for every false positive or missed run you find, then run this.
here=$(cd "$(dirname "$0")" && pwd)
guard="$here/../gradle-lock-guard.sh"
pass=0
fail=0
while IFS=$'\t' read -r want command; do
    [ -n "$want" ] || continue
    command=$(printf '%b' "$command")
    out=$(jq -n --arg c "$command" '{tool_input:{command:$c}}' | "$guard")
    got=allow
    [ -n "$out" ] && got=$(printf '%s' "$out" | jq -r .hookSpecificOutput.permissionDecision)
    if [ "$got" = "$want" ]; then
        pass=$((pass + 1))
    else
        fail=$((fail + 1))
        echo "FAIL want=$want got=$got: $(printf '%s' "$command" | head -1)"
    fi
done < "$here/gradle-lock-guard.cases"
echo "gradle-lock-guard: $pass passed, $fail failed"
[ "$fail" -eq 0 ]
