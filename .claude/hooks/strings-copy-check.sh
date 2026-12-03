#!/usr/bin/env bash
# PostToolUse(Edit|Write): check lines added to composeResources string files.
#  - English (values/): no ";" in text (user rule). Other languages may need it (Greek "?" is ";").
#  - Every language: a percent sign is a single "%", never the Android "%%" escape,
#    which Compose resources show as typed (.agents/ui-consistency.md).
# Only lines added since the last commit count, so existing strings do not nag.
f=$(jq -r '.tool_response.filePath // .tool_input.file_path // empty')
case "$f" in */composeResources/values*/*.xml) ;; *) exit 0 ;; esac
[ -f "$f" ] || exit 0
dir=$(dirname "$f")
cd "$dir" || exit 0

if git ls-files --error-unmatch -- "$f" >/dev/null 2>&1; then
    added=$(git diff -U0 HEAD -- "$f" | sed -n 's/^+\([^+]\)/\1/p; s/^+$//p')
else
    added=$(cat "$f")
fi
[ -n "$added" ] || exit 0

# Drop XML comments and entities (&amp; &#8230; ...) before looking for ";".
clean=$(printf '%s\n' "$added" | sed -E 's/<!--.*-->//g; s/&(#[0-9]+|#x[0-9A-Fa-f]+|[A-Za-z]+);//g')
problems=""
case "$(basename "$dir")" in
    values)
        semi=$(printf '%s\n' "$clean" | grep ';' | head -5)
        [ -n "$semi" ] && problems="${problems}Semicolons in English strings (never use \";\" in app text: split the sentence, or use a comma or \"and\"):
$semi
" ;;
esac
pct=$(printf '%s\n' "$clean" | grep '%%' | head -5)
[ -n "$pct" ] && problems="${problems}\"%%\" in a composeResources string (write a single \"%\": Compose shows \"%%\" as typed):
$pct
"
[ -n "$problems" ] || exit 0
reason="Copy check for $(basename "$dir")/$(basename "$f"), in lines added since the last commit:
$problems"
jq -n --arg r "$reason" '{decision:"block",reason:$r}'
exit 0
