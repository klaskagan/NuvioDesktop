#!/usr/bin/env bash
# PreToolUse(Bash): refuse Gradle runs that skip the shared build lock.
# Every Gradle command in this repo goes through scripts/gradle-locked.sh (see CLAUDE.md):
# it holds the machine-wide lock, never keeps it during `:run`, and reports a stuck holder.
# Escape hatch for a deliberate exception: put NUVIO_RAW_GRADLE=1 in the command.
cmd=$(jq -r '.tool_input.command // empty')
[ -n "$cmd" ] || exit 0
case "$cmd" in *NUVIO_RAW_GRADLE=1*) exit 0 ;; esac
case "$cmd" in *gradlew*) ;; *) exit 0 ;; esac

# Only what the shell runs counts. Text that merely mentions gradlew is dropped first:
# heredoc bodies (docs, commit messages), quoted strings and comments. Still checked:
# a heredoc fed to a shell (bash <<EOF), a string given to -c (bash -c '...'), and
# $(...) inside double quotes, which the shell runs too.
runnable=$(printf '%s' "$cmd" | perl -0777 -ne '
    my $s = $_;
    # Heredocs: drop the body unless a shell reads it.
    my @lines = split /\n/, $s, -1;
    my @out;
    while (@lines) {
        my $line = shift @lines;
        push @out, $line;
        while ($line =~ /<<-?\s*([\x27"]?)(\w+)\1/g) {
            my $end = $2;
            my $shell = $line =~ /(?:^|[\s;&|(])(?:ba|z)?sh(?:\s+-\w+)*\s*<</;
            while (@lines) {
                my $body = shift @lines;
                last if $body =~ /^\s*\Q$end\E\s*$/;
                push @out, $body if $shell;
            }
        }
    }
    $s = join "\n", @out;
    # Strings given to -c are commands: unquote them.
    $s =~ s/(-c\s+)\x27([^\x27]*)\x27/$1 $2 /g;
    $s =~ s/(-c\s+)"((?:[^"\\]|\\.)*)"/$1 $2 /g;
    # Other quoted text is data, except command substitutions inside double quotes.
    $s =~ s/\x27[^\x27]*\x27/ \x27\x27 /g;
    $s =~ s/"((?:[^"\\]|\\.)*)"/ join(" ", $1 =~ m{\$\(([^)]*)\)}g) . " " /ge;
    # Comments.
    $s =~ s/(^|\s)#[^\n]*/$1/g;
    print $s;
')

# A gradlew that is run: a path ending in /gradlew (./gradlew, ../gradlew, /abs/gradlew)
# or "sh gradlew", followed by whitespace, a separator or the end of the command.
if printf '%s' "$runnable" | grep -Eq '(^|[^[:alnum:]_.-])([^[:space:];&|()]*/gradlew|(ba|z)?sh[[:space:]]+gradlew)([[:space:];&|)]|$)'; then
    reason="Run Gradle through scripts/gradle-locked.sh (for example: scripts/gradle-locked.sh :composeApp:desktopTest ...), not ./gradlew or lockf ./gradlew. It holds the shared machine-wide build lock, launches :run windows outside the lock and reports a stuck holder. Add NUVIO_RAW_GRADLE=1 to the command only for a deliberate exception."
    jq -n --arg r "$reason" '{hookSpecificOutput:{hookEventName:"PreToolUse",permissionDecision:"deny",permissionDecisionReason:$r}}'
fi
exit 0
