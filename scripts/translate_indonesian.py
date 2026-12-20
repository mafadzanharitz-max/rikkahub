#!/usr/bin/env python3
"""Generate and validate complete Indonesian Android string resources."""
from __future__ import annotations
import argparse, collections, re, sys, time, urllib.parse, urllib.request
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
MODULES = ("app", "search", "ui", "oauth")
LOCALES = ("values-in", "values-id")
EXPECTED_TOTAL_KEYS = 2044
PLACEHOLDER_RE = re.compile(
    r"\\n|\\'|%(?:\d+\$)?[-#+ 0,(<]*\d*(?:\.\d+)?[a-zA-Z%]"
    r"|\{\{[^{}]+\}\}|\{[A-Za-z_][A-Za-z0-9_.-]*\}|&(?:amp|lt|gt|quot|apos);"
)
TOKEN_PREFIX = "ZXQRKHKEEP"
TRANSLATE_URL = "https://translate.googleapis.com/translate_a/single"

def resource_path(module: str, locale: str) -> Path:
    return ROOT / module / "src/main/res" / locale / "strings.xml"

def read_resources(path: Path):
    try:
        tree = ET.parse(path)
    except (ET.ParseError, OSError) as exc:
        raise RuntimeError(f"Cannot parse {path.relative_to(ROOT)}: {exc}") from exc
    root = tree.getroot()
    if root.tag != "resources":
        raise RuntimeError(f"Unexpected root element in {path.relative_to(ROOT)}")
    entries = [node for node in root if node.tag == "string"]
    names = [entry.get("name") for entry in entries]
    if any(not name for name in names):
        raise RuntimeError(f"Unnamed string resource in {path.relative_to(ROOT)}")
    duplicates = sorted(name for name, count in collections.Counter(names).items() if count > 1)
    if duplicates:
        raise RuntimeError(f"Duplicate keys in {path.relative_to(ROOT)}: {duplicates[:10]}")
    if any(list(entry) for entry in entries):
        raise RuntimeError(f"Nested XML in string resources is unsupported: {path.relative_to(ROOT)}")
    return tree, {entry.get("name"): entry for entry in entries}

def text_of(entry: ET.Element) -> str:
    return entry.text or ""

def placeholders(value: str):
    return collections.Counter(PLACEHOLDER_RE.findall(value))

def _translate_masked(value: str) -> str:
    query = urllib.parse.urlencode({"client":"gtx","sl":"en","tl":"id","dt":"t","q":value})
    request = urllib.request.Request(
        f"{TRANSLATE_URL}?{query}",
        headers={"User-Agent":"Mozilla/5.0 (compatible; RikkaHub-i18n/1.0)"})
    last_error = None
    for attempt in range(5):
        try:
            with urllib.request.urlopen(request, timeout=25) as response:
                payload = response.read().decode("utf-8")
            import json
            data = json.loads(payload)
            return "".join(part[0] for part in data[0] if part and part[0])
        except Exception as exc:
            last_error = exc
            if attempt < 4:
                time.sleep(min(2 ** attempt, 12))
    raise RuntimeError(f"Translation request failed after 5 attempts: {last_error}") from last_error

def _protect_text(value: str, protected: list[str], offset: int = 0) -> str:
    def protect(match):
        token = f"{TOKEN_PREFIX}{offset + len(protected):04d}ZXQ"
        protected.append(match.group(0))
        return token
    return PLACEHOLDER_RE.sub(protect, value)

def _restore_and_validate(translated: str, original: str, protected: list[str], offset: int = 0) -> str:
    for index, original_token in enumerate(protected):
        token = f"{TOKEN_PREFIX}{offset + index:04d}ZXQ"
        if translated.count(token) != 1:
            raise RuntimeError(f"Translation altered protected token {token}")
        translated = translated.replace(token, original_token)
    if placeholders(translated) != placeholders(original):
        raise RuntimeError("Placeholder mismatch after translation")
    return translated

def translate_text(value: str) -> str:
    if not value.strip():
        return value
    protected = []
    masked = _protect_text(value, protected)
    try:
        return _restore_and_validate(_translate_masked(masked), value, protected)
    except Exception as exc:
        print(
            f"WARNING: Translation failed ({exc}); keeping the original English string.",
            file=sys.stderr,
            flush=True,
        )
        return value

def translate_batch(values: list[str]) -> list[str]:
    if not values:
        return []
    protected: list[str] = []
    masked_values = []
    offsets = []
    for value in values:
        offsets.append(len(protected))
        masked_values.append(_protect_text(value, protected))
    delimiter_index = 0
    while True:
        delimiter = f"ZXQRKHBATCHSEP{delimiter_index:04d}ZXQ"
        if all(delimiter not in value for value in values) and all(delimiter not in value for value in masked_values):
            break
        delimiter_index += 1
    joined = delimiter.join(masked_values)
    try:
        translated_joined = _translate_masked(joined)
        translated_parts = translated_joined.split(delimiter)
        if len(translated_parts) != len(values):
            raise RuntimeError(
                f"Batch item count mismatch: expected {len(values)}, got {len(translated_parts)}"
            )
        results = []
        for index, (part, original) in enumerate(zip(translated_parts, values)):
            start = offsets[index]
            end = offsets[index + 1] if index + 1 < len(offsets) else len(protected)
            results.append(_restore_and_validate(part, original, protected[start:end], start))
        return results
    except Exception as exc:
        print(
            f"WARNING: Batch translation failed ({exc}); falling back to individual requests.",
            file=sys.stderr,
            flush=True,
        )
        return [translate_text(value) for value in values]
def write_tree(tree: ET.ElementTree, path: Path):
    ET.indent(tree, space="  ")
    path.parent.mkdir(parents=True, exist_ok=True)
    tree.write(path, encoding="utf-8", xml_declaration=True, short_empty_elements=False)
    with path.open("a", encoding="utf-8") as stream:
        stream.write("\n")

def generate():
    total = translated_count = 0
    batch_size = 25
    for module in MODULES:
        _, source = read_resources(resource_path(module, "values"))
        existing = {}
        for locale in LOCALES:
            path = resource_path(module, locale)
            if path.exists():
                _, localized = read_resources(path)
                for key, entry in localized.items():
                    value = text_of(entry)
                    if key in existing and existing[key] != value:
                        raise RuntimeError(f"Conflicting preserved translation: {module}:{key}")
                    existing[key] = value

        pending = []
        for key, source_entry in source.items():
            original = text_of(source_entry)
            if key in existing and placeholders(existing[key]) != placeholders(original):
                print(
                    f"WARNING: Existing translation has mismatched placeholders; "
                    f"retranslating {module}:{key}.",
                    file=sys.stderr,
                    flush=True,
                )
                pending.append((key, original))
            elif key not in existing:
                pending.append((key, original))

        translated = {}
        for start in range(0, len(pending), batch_size):
            batch = pending[start:start + batch_size]
            values = translate_batch([value for _, value in batch])
            translated.update((key, value) for (key, _), value in zip(batch, values))
            translated_count += len(batch)
            print(
                f"{module}: translated batch {start // batch_size + 1} "
                f"({len(batch)} strings; {translated_count} total).",
                flush=True,
            )
            if start + batch_size < len(pending):
                time.sleep(1.0)

        output = ET.ElementTree(ET.Element("resources"))
        root = output.getroot()
        for key, source_entry in source.items():
            value = translated[key] if key in translated else existing[key]
            element = ET.SubElement(root, "string", dict(source_entry.attrib))
            element.text = value
            element.tail = "\n  "
            total += 1
        if len(root):
            root[-1].tail = "\n"
        for locale in LOCALES:
            write_tree(output, resource_path(module, locale))
        print(f"{module}: wrote {len(source)} keys to values-in and values-id.", flush=True)
    print(f"Generated {total} strings; translated or repaired {translated_count}; preserved existing translations.")
def validate():
    total, errors = 0, []
    for module in MODULES:
        _, source = read_resources(resource_path(module, "values"))
        source_keys = set(source)
        total += len(source)
        localized_maps, serialized = {}, {}
        for locale in LOCALES:
            path = resource_path(module, locale)
            if not path.is_file():
                errors.append(f"Missing file: {path.relative_to(ROOT)}")
                continue
            try:
                localized_maps[locale] = read_resources(path)[1]
                serialized[locale] = path.read_bytes()
            except RuntimeError as exc:
                errors.append(str(exc))
                continue
            localized = localized_maps[locale]
            actual = set(localized)
            missing, extra = sorted(source_keys - actual), sorted(actual - source_keys)
            if missing:
                errors.append(f"{module}/{locale}: {len(missing)} missing keys: {missing[:12]}")
            if extra:
                errors.append(f"{module}/{locale}: {len(extra)} unexpected keys: {extra[:12]}")
            for key in sorted(source_keys & actual):
                if placeholders(text_of(source[key])) != placeholders(text_of(localized[key])):
                    errors.append(f"{module}/{locale}:{key}: placeholder mismatch")
        if len(serialized) == 2 and serialized["values-in"] != serialized["values-id"]:
            errors.append(f"{module}: values-in and values-id are not byte-identical")
    if total != EXPECTED_TOTAL_KEYS:
        errors.append(f"Expected {EXPECTED_TOTAL_KEYS:,} source keys, found {total}")
    if errors:
        print("Indonesian localization validation FAILED:", file=sys.stderr)
        for error in errors:
            print(f" - {error}", file=sys.stderr)
        raise SystemExit(1)
    print(f"PASS: {total} keys complete across 4 modules; no duplicates; XML and placeholders valid; values-in == values-id.")

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    modes = parser.add_mutually_exclusive_group(required=True)
    modes.add_argument("--generate", action="store_true")
    modes.add_argument("--validate", action="store_true")
    args = parser.parse_args()
    generate() if args.generate else validate()

if __name__ == "__main__":
    main()
