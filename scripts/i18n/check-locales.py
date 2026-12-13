#!/usr/bin/env python3
"""Checks the app's translated strings against English.

Reads composeApp/src/commonMain/composeResources/values*/ and reports, per locale:
missing keys, keys English no longer has, a key defined twice in one locale (upstream
added a key we also put in a fork file: the resource build then fails), placeholders
that differ from English, "%%", ";" in English, and plurals without the quantities
the language needs.

A string and a plurals resource may share a name (Res.string and Res.plurals are
separate), so entries are keyed by kind and name.

Errors (exit 1) in English and the --checked locales (default ru,lt): duplicates,
placeholder mismatches, "%%", ";" in English, missing plural quantities, and in a
--require-complete locale any missing key. Other locales come from upstream
translators: their problems are counted, not failed (--all lists them).

  scripts/i18n/check-locales.py                         # summary, errors fail
  scripts/i18n/check-locales.py --require-complete ru,lt
  scripts/i18n/check-locales.py --missing lt            # list lt's missing keys
  scripts/i18n/check-locales.py --export lt --out /tmp/lt-todo
      # writes the missing English strings, one file per English source file
"""
from __future__ import annotations

import argparse
import re
import sys
import xml.etree.ElementTree as ET
from collections import defaultdict
from dataclasses import dataclass, field
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
RES = ROOT / "composeApp/src/commonMain/composeResources"

# CLDR plural categories the app's translators must fill (other is always required).
PLURAL_QUANTITIES = {
    "ru": {"one", "few", "many", "other"},
    "uk": {"one", "few", "many", "other"},
    "lt": {"one", "few", "many", "other"},
    "pl": {"one", "few", "many", "other"},
    "cs": {"one", "few", "many", "other"},
    "sk": {"one", "few", "many", "other"},
    "en": {"one", "other"},
}

# Lines that are allowed to keep ";" in English (see .agents/ui-consistency.md).
PLACEHOLDER = re.compile(r"%(?:(\d+)\$)?([sdf])")


@dataclass
class Entry:
    key: str
    file: str
    kind: str  # "string" or "plurals"
    texts: dict[str, str]  # "" for a string, quantity for plurals
    translatable: bool = True


@dataclass
class Locale:
    code: str
    entries: dict[tuple[str, str], Entry] = field(default_factory=dict)
    duplicates: list[tuple[str, str, str]] = field(default_factory=list)


def text_of(element: ET.Element) -> str:
    return "".join(element.itertext())


def load_locale(folder: Path) -> Locale:
    code = folder.name.removeprefix("values").removeprefix("-") or "en"
    locale = Locale(code)
    for path in sorted(folder.glob("*.xml")):
        try:
            tree = ET.parse(path)
        except ET.ParseError as error:
            sys.exit(f"{path}: {error}")
        for node in tree.getroot():
            name = node.get("name")
            if name is None or node.tag not in ("string", "plurals"):
                continue
            if node.tag == "string":
                texts = {"": text_of(node)}
            else:
                texts = {item.get("quantity", ""): text_of(item) for item in node.findall("item")}
            entry = Entry(name, path.name, node.tag, texts, node.get("translatable") != "false")
            key = (node.tag, name)
            if key in locale.entries:
                locale.duplicates.append((name, locale.entries[key].file, path.name))
            else:
                locale.entries[key] = entry
    return locale


def placeholders(text: str) -> set[str]:
    found = set()
    implicit = 0
    for match in PLACEHOLDER.finditer(text.replace("%%", "")):
        index = match.group(1)
        if index is None:
            implicit += 1
            index = str(implicit)
        found.add(index)
    return found


def entry_placeholders(entry: Entry) -> set[str]:
    result: set[str] = set()
    for text in entry.texts.values():
        result |= placeholders(text)
    return result


def check(english: Locale, locale: Locale, complete: bool) -> tuple[list[str], list[str]]:
    errors: list[str] = []
    notes: list[str] = []
    for key, first, second in locale.duplicates:
        errors.append(f"{locale.code}: '{key}' is defined in both {first} and {second}")
    for ref, entry in locale.entries.items():
        key = entry.key
        for text in entry.texts.values():
            if "%%" in text:
                errors.append(f"{locale.code}/{entry.file}: '{key}' has %% (write a single %)")
            # Compose resources do not unescape \" : the backslash is shown (NUVIO-BUG-130).
            # Use the language's own quotes (« » in ru, „ “ in lt) or &quot;.
            if '\\"' in text:
                errors.append(f"{locale.code}/{entry.file}: '{key}' has \\\" (Compose shows the backslash: use the language's quotation marks or &quot;)")
            # ru and lt quote with « » and „ “, never a straight ".
            if locale.code in ("ru", "lt") and '"' in text.replace('\\"', ""):
                errors.append(f"{locale.code}/{entry.file}: '{key}' has a straight \" (use « » in ru, „ “ in lt)")
            # Compose only fills numbered placeholders: "%d titles" was shown as typed.
            if any(match.group(1) is None for match in PLACEHOLDER.finditer(text.replace("%%", ""))):
                errors.append(f"{locale.code}/{entry.file}: '{key}' has a placeholder without a position (write %1$d, not %d)")
        source = english.entries.get(ref)
        if source is None or locale is english:
            continue
        if source.kind == "string" and entry.kind == "string":
            want, got = entry_placeholders(source), entry_placeholders(entry)
            if want != got:
                errors.append(
                    f"{locale.code}/{entry.file}: '{key}' placeholders {sorted(got)} differ from English {sorted(want)}"
                )
        elif source.kind == "plurals" and entry.kind == "plurals":
            want = entry_placeholders(source)
            for quantity, text in entry.texts.items():
                got = placeholders(text)
                # A "one" form may spell the number out ("один"), so it can drop the count.
                if got - want or (quantity != "one" and got != want):
                    errors.append(
                        f"{locale.code}/{entry.file}: '{key}' [{quantity}] placeholders {sorted(got)} differ from English {sorted(want)}"
                    )
            needed = PLURAL_QUANTITIES.get(locale.code.split("-")[0])
            if needed:
                lacking = needed - set(entry.texts)
                if lacking:
                    errors.append(f"{locale.code}/{entry.file}: '{key}' lacks plural quantities {sorted(lacking)}")
    missing = missing_keys(english, locale)
    orphans = sorted(name for _, name in set(locale.entries) - set(english.entries))
    if complete and missing:
        errors.append(f"{locale.code}: {len(missing)} keys missing, e.g. {', '.join(missing[:5])}")
    if orphans:
        notes.append(f"{locale.code}: {len(orphans)} keys English no longer has, e.g. {', '.join(orphans[:5])}")
    return errors, notes


def missing_refs(english: Locale, locale: Locale) -> list[tuple[str, str]]:
    return [ref for ref, entry in english.entries.items() if entry.translatable and ref not in locale.entries]


def missing_keys(english: Locale, locale: Locale) -> list[str]:
    return [name for _, name in missing_refs(english, locale)]


def english_checks(english: Locale) -> list[str]:
    errors = []
    for entry in english.entries.values():
        key = entry.key
        for text in entry.texts.values():
            if ";" in re.sub(r"&\w+;|&#\d+;", "", text):
                errors.append(f"en/{entry.file}: '{key}' has ';' (no semicolons in English copy)")
            # Compose shows "%%" as typed ("74%% watched", NUVIO-BUG-44).
            if "%%" in text:
                errors.append(f"en/{entry.file}: '{key}' has %% (write a single %)")
    return errors


def xml_escape(text: str) -> str:
    return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")


def export(english: Locale, locale: Locale, out: Path) -> None:
    out.mkdir(parents=True, exist_ok=True)
    by_file: dict[str, list[Entry]] = defaultdict(list)
    for ref in missing_refs(english, locale):
        entry = english.entries[ref]
        by_file[entry.file].append(entry)
    for file, entries in by_file.items():
        lines = ["<resources>"]
        for entry in entries:
            if entry.kind == "string":
                lines.append(f'    <string name="{entry.key}">{xml_escape(entry.texts[""])}</string>')
            else:
                lines.append(f'    <plurals name="{entry.key}">')
                for quantity, text in entry.texts.items():
                    lines.append(f'        <item quantity="{quantity}">{xml_escape(text)}</item>')
                lines.append("    </plurals>")
        lines.append("</resources>")
        (out / file).write_text("\n".join(lines) + "\n", encoding="utf-8")
        print(f"{out / file}: {len(entries)} entries")


# A localized message thrown any other way never reaches the screen: Throwable.userMessage()
# shows only UserFacingException text (see "Every visible word is a string resource").
THROW_START = re.compile(
    r"(?<![\w.])(error|check|require|checkNotNull|requireNotNull)\(|"
    r"\bthrow\s+(IllegalStateException|IllegalArgumentException|RuntimeException|Exception)\("
)
LOCALIZED_CALL = re.compile(r"\b(getString|localizedString)\(")


def localized_throws(sources: Path) -> list[str]:
    problems = []
    for path in sorted(sources.glob("*Main/kotlin/**/*.kt")):
        lines = path.read_text(encoding="utf-8").split("\n")
        for index, line in enumerate(lines):
            match = THROW_START.search(line)
            if not match:
                continue
            # The statement: this line, plus a block or argument list that continues below it.
            statement = line[match.start():]
            depth = statement.count("(") + statement.count("{") - statement.count(")") - statement.count("}")
            follow = index + 1
            while depth > 0 and follow < len(lines) and follow <= index + 4:
                statement += lines[follow]
                depth += lines[follow].count("(") + lines[follow].count("{") - lines[follow].count(")") - lines[follow].count("}")
                follow += 1
            if LOCALIZED_CALL.search(statement):
                where = path.relative_to(ROOT)
                problems.append(f"{where}:{index + 1}: localized text thrown with {match.group(1) or match.group(2)}, "
                                "use userError / UserFacingException (or userArgumentError) so it reaches the screen")
    return problems


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--require-complete", default="", help="comma-separated locales that must have every key")
    parser.add_argument("--checked", default="ru,lt", help="comma-separated locales whose problems fail the run")
    parser.add_argument("--all", action="store_true", help="also list the other locales' problems")
    parser.add_argument("--missing", help="print this locale's missing keys")
    parser.add_argument("--export", help="write this locale's missing English strings to --out")
    parser.add_argument("--out", type=Path)
    parser.add_argument("--resources", type=Path, default=RES)
    args = parser.parse_args()

    folders = sorted(p for p in args.resources.glob("values*") if p.is_dir())
    locales = {loc.code: loc for loc in map(load_locale, folders)}
    english = locales.pop("en")

    if args.missing:
        target = locales.get(args.missing) or Locale(args.missing)
        for ref in missing_refs(english, target):
            print(f"{english.entries[ref].file}\t{ref[1]}")
        return 0
    if args.export:
        if not args.out:
            parser.error("--export needs --out")
        target = locales.get(args.export) or Locale(args.export)
        export(english, target, args.out)
        return 0

    complete = {code.strip() for code in args.require_complete.split(",") if code.strip()}
    checked = complete | {code.strip() for code in args.checked.split(",") if code.strip()}
    upstream: list[str] = []
    errors = english_checks(english) + localized_throws(ROOT / "composeApp/src")
    for key, first, second in english.duplicates:
        errors.append(f"en: '{key}' is defined in both {first} and {second}")
    total = sum(1 for e in english.entries.values() if e.translatable)
    print(f"English: {total} keys")
    for code, locale in sorted(locales.items()):
        locale_errors, notes = check(english, locale, code in complete)
        if code in checked:
            errors += locale_errors
        else:
            upstream += locale_errors
        missing = len(missing_keys(english, locale))
        mark = " (must be complete)" if code in complete else " (checked)" if code in checked else ""
        print(f"{code:>6}: {total - missing:5d}/{total} translated, {missing} missing{mark}")
        if code in checked or args.all:
            for note in notes:
                print(f"        {note}")
    for code in complete - set(locales):
        errors.append(f"{code}: no values-{code} folder")
    if upstream:
        print(f"\n{len(upstream)} problems in upstream-only locales (not failed{'' if args.all else ', --all lists them'})")
        if args.all:
            for problem in upstream:
                print(f"  {problem}")
    if errors:
        print(f"\n{len(errors)} errors:")
        for error in errors:
            print(f"  {error}")
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
