#!/usr/bin/env python3
"""Resolve the version-line conflict when syncing upstream into this fork.

Upstream and this fork both bump `versionName`/`versionCode` in
`app/build.gradle`, so every upstream sync conflicts there. The fork must keep
its own released version (the release workflow rewrites it when a tag is
built), so this script:

  1. requires `app/build.gradle` to be the only conflicted path in the index,
  2. re-runs a 3-way merge of that file with the version lines neutralized,
  3. restores the fork's exact version lines on top of the merged result,
  4. replaces the conflict in the index, ready for the merge commit.

Any other conflict — anywhere else, or other lines of the same file — fails
without touching the working tree, so the sync workflow's conflict report
still shows the real conflict.
"""

import re
import subprocess
import sys
import tempfile
from pathlib import Path

VERSION_NAME_RE = re.compile(r'^([ \t]*)versionName[ \t]+"([^"]*)"[ \t]*$')
VERSION_CODE_RE = re.compile(r'^([ \t]*)versionCode[ \t]*=[ \t]*([0-9]+)[ \t]*$')
VERSION_NAME_VALUE_RE = re.compile(r'^[0-9A-Za-z][0-9A-Za-z._+-]*$')
NEUTRAL_NAME = "__resolve_merge_neutral__"
CONFLICT_MARKER_RE = re.compile(r'^(<<<<<<<|=======|>>>>>>>)', re.M)
MAX_VERSION_CODE = 2100000000
DEFAULT_GRADLE_PATH = "app/build.gradle"


def git(*args, check=True):
    result = subprocess.run(["git", *args], capture_output=True)
    if check and result.returncode != 0:
        sys.stderr.write(result.stderr.decode("utf-8", "replace"))
        raise SystemExit(f"git {' '.join(args)} failed with exit code {result.returncode}")
    return result


def read_stage(stage, path):
    result = git("show", f":{stage}:{path}", check=False)
    if result.returncode != 0:
        raise SystemExit(
            f"cannot read merge stage {stage} of {path} (is the file add/delete conflicted?)")
    try:
        return result.stdout.decode("utf-8")
    except UnicodeDecodeError:
        raise SystemExit(f"{path} stage {stage} is not valid UTF-8")


def split_line(line):
    stripped = line.rstrip("\r\n")
    return stripped, line[len(stripped):]


def parse_version(text, side):
    """Return (versionName, versionCode, name_line, code_line) for one stage."""
    name = code = None
    name_line = code_line = None
    for line in text.splitlines(keepends=True):
        stripped, ending = split_line(line)
        match = VERSION_NAME_RE.match(stripped)
        if match:
            if name is not None:
                raise SystemExit(f"multiple versionName lines in {side}")
            name, name_line = match.group(2), stripped + ending
        match = VERSION_CODE_RE.match(stripped)
        if match:
            if code is not None:
                raise SystemExit(f"multiple versionCode lines in {side}")
            code, code_line = match.group(2), stripped + ending
    if name is None or code is None:
        raise SystemExit(f"missing canonical versionName/versionCode in {side}")
    if not VERSION_NAME_VALUE_RE.match(name):
        raise SystemExit(f"invalid versionName {name!r} in {side}")
    if int(code) < 1 or int(code) > MAX_VERSION_CODE:
        raise SystemExit(f"versionCode {code} out of range in {side}")
    return name, int(code), name_line, code_line


def neutralize_versions(text):
    """Blank out the canonical version lines so the 3-way merge ignores them."""
    out = []
    for line in text.splitlines(keepends=True):
        stripped, ending = split_line(line)
        if VERSION_NAME_RE.match(stripped):
            prefix = VERSION_NAME_RE.match(stripped).group(1)
            out.append(f'{prefix}versionName "{NEUTRAL_NAME}"{ending}')
            continue
        if VERSION_CODE_RE.match(stripped):
            prefix = VERSION_CODE_RE.match(stripped).group(1)
            out.append(f'{prefix}versionCode = 0{ending}')
            continue
        out.append(line)
    return "".join(out)


def restore_version(merged, name_line, code_line):
    name_re = re.compile(r'^[ \t]*versionName[ \t]+"' + NEUTRAL_NAME + r'"[ \t]*$')
    code_re = re.compile(r'^[ \t]*versionCode[ \t]*=[ \t]*0[ \t]*$')
    out = []
    name_done = code_done = False
    for line in merged.splitlines(keepends=True):
        stripped, _ending = split_line(line)
        if name_re.match(stripped):
            if name_done:
                raise SystemExit("multiple neutral versionName lines after merge")
            out.append(name_line)
            name_done = True
            continue
        if code_re.match(stripped):
            if code_done:
                raise SystemExit("multiple neutral versionCode lines after merge")
            out.append(code_line)
            code_done = True
            continue
        out.append(line)
    if not (name_done and code_done):
        raise SystemExit("merged file no longer has the expected version lines")
    return "".join(out)


def resolve(gradle_path):
    unmerged = git("diff", "--name-only", "--diff-filter=U").stdout.decode("utf-8").splitlines()
    if unmerged != [gradle_path]:
        raise SystemExit(
            f"refusing to auto-resolve: conflicted paths are {unmerged or '(none)'}, "
            f"expected only [{gradle_path!r}]")

    base = read_stage(1, gradle_path)
    ours = read_stage(2, gradle_path)
    theirs = read_stage(3, gradle_path)
    name, code, name_line, code_line = parse_version(ours, "fork")
    parse_version(base, "merge base")
    parse_version(theirs, "upstream")

    with tempfile.TemporaryDirectory() as tmp:
        root = Path(tmp)
        for label, content in (
            ("ours", neutralize_versions(ours)),
            ("base", neutralize_versions(base)),
            ("theirs", neutralize_versions(theirs)),
        ):
            (root / label).write_bytes(content.encode("utf-8"))
        result = subprocess.run(
            ["git", "merge-file", "-p",
             "-L", "fork", "-L", "base", "-L", "upstream",
             str(root / "ours"), str(root / "base"), str(root / "theirs")],
            capture_output=True)
    if result.returncode < 0:
        sys.stderr.write(result.stderr.decode("utf-8", "replace"))
        raise SystemExit(f"git merge-file failed with exit code {result.returncode}")
    if result.returncode > 0:
        sys.stderr.write(result.stdout.decode("utf-8", "replace")[-4000:])
        raise SystemExit(
            f"still {result.returncode} conflict(s) in {gradle_path} besides the "
            "version lines; resolving manually")

    merged = restore_version(result.stdout.decode("utf-8"), name_line, code_line)
    if CONFLICT_MARKER_RE.search(merged):
        raise SystemExit(f"unexpected conflict markers remain in {gradle_path}")

    Path(gradle_path).write_bytes(merged.encode("utf-8"))
    git("add", "--", gradle_path)
    print(f"Resolved {gradle_path}: kept fork version {name} ({code})")


def main():
    if len(sys.argv) > 2:
        raise SystemExit("usage: resolve-gradle-merge.py [app/build.gradle]")
    resolve(sys.argv[1] if len(sys.argv) == 2 else DEFAULT_GRADLE_PATH)


if __name__ == "__main__":
    main()
