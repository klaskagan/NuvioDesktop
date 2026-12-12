#!/usr/bin/env bash
# Runs commit-guard.sh against a throwaway git repository, one scenario per case.
# Each case sets up the repo, then expects "deny" or "allow" for a command.
# Add a case for every false positive or missed secret you find, then run this.
here=$(cd "$(dirname "$0")" && pwd)
guard="$here/../commit-guard.sh"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
pass=0
fail=0

# A fresh repo with a tracked strings file and a fake locale checker that fails
# while the file MISSING exists in the repo root.
fresh() {
    rm -rf "$tmp/repo"
    mkdir -p "$tmp/repo/scripts/i18n" "$tmp/repo/app/composeResources/values" "$tmp/repo/app/res/raw"
    cd "$tmp/repo" || exit 1
    git init -q
    git config user.email t@example.com
    git config user.name t
    printf 'local.properties\n' > .gitignore
    printf 'import os, sys\nsys.exit(1 if os.path.exists("MISSING") else 0)\n' > scripts/i18n/check-locales.py
    printf '<resources/>\n' > app/composeResources/values/strings.xml
    printf 'cert\n' > app/res/raw/root.pem
    git add -A && git commit -qm init
}

check() {
    want=$1
    command=$2
    cwd=${3:-$tmp/repo}
    out=$(jq -n --arg c "$command" --arg d "$cwd" '{tool_input:{command:$c},cwd:$d}' | "$guard")
    got=allow
    [ -n "$out" ] && got=$(printf '%s' "$out" | jq -r .hookSpecificOutput.permissionDecision)
    if [ "$got" = "$want" ]; then
        pass=$((pass + 1))
    else
        fail=$((fail + 1))
        echo "FAIL [$scenario] want=$want got=$got: $command"
    fi
}

scenario="clean repo"; fresh
check allow 'git commit -m "Mention local.properties and .env in the message"'
check allow 'git status && git log --oneline -3'
check allow 'echo "git add local.properties"'
check allow 'git add app/composeResources/values/strings.xml'

scenario="secret staged"; fresh
echo x > .env; git add .env
check deny 'git commit -m wip'
check deny "cd $tmp/repo && git commit -qm wip"
check allow 'NUVIO_COMMIT_GUARD_OFF=1 git commit -m wip'

scenario="secrets named in git add"; fresh
echo k > release.jks; echo s > local.properties
check deny 'git add release.jks'
check deny 'git add -f local.properties && git commit -m x'
check deny "git -C $tmp/repo add -f local.properties" /
check deny 'git add keystore/upload.keystore'
check allow 'git add app/res/raw/root.pem'
check allow 'git add config.env.example'

scenario="git add -A picks up an untracked secret"; fresh
echo k > signing.p12
check deny 'git add -A && git commit -m all'
check deny 'git add .'

scenario="git add -A, ignored secret only"; fresh
echo s > local.properties; echo y > notes.txt
check allow 'git add -A && git commit -m all'

scenario="strings changed, locales incomplete"; fresh
printf '<resources><string name="a">A</string></resources>\n' > app/composeResources/values/strings.xml
touch MISSING
check deny 'git commit -am "Add string"'
check allow 'git add app/composeResources/values/strings.xml'

scenario="strings changed, locales complete"; fresh
printf '<resources><string name="a">A</string></resources>\n' > app/composeResources/values/strings.xml
check allow 'git commit -am "Add string"'

scenario="locales incomplete, no strings change"; fresh
touch MISSING; echo y > notes.txt; git add notes.txt
check allow 'git commit -m notes'

echo "commit-guard: $pass passed, $fail failed"
[ "$fail" -eq 0 ]
