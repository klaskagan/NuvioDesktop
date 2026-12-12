#!/usr/bin/env perl
# Prints only the parts of a shell command that the shell runs. Used by the PreToolUse guards.
# Dropped: heredoc bodies (unless a shell reads them), quoted strings and comments.
# Kept: a heredoc fed to a shell (bash <<EOF), a string given to -c (bash -c '...'),
# and $(...) inside double quotes, which the shell runs too.
local $/;
$_ = <STDIN>;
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
