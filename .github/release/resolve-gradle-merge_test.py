#!/usr/bin/env python3
"""Tests for resolve-gradle-merge.py (run by .github/release/test.sh)."""

import pathlib
import subprocess
import sys
import tempfile

SCRIPT = pathlib.Path(__file__).with_name("resolve-gradle-merge.py")
GRADLE = "app/build.gradle"

BASE = """\
android {
    defaultConfig {
        versionName "12.18.18"
        versionCode = 121531024
    }
    applicationIdSuffix ".qiin"
}
"""

FORK = """\
android {
    defaultConfig {
        versionName "12.19.3"
        versionCode = 121531023
    }
    // fork: keep our own package suffix
    applicationIdSuffix ".moonofbridge"
}
"""

UPSTREAM = """\
android {
    defaultConfig {
        versionName "12.18.19-rc.5"
        versionCode = 121531029
        extra = true
    }
    applicationIdSuffix ".qiin"
}
"""


def git(repo, *args, check=True):
    result = subprocess.run(
        ["git", *args], cwd=repo, capture_output=True, text=True,
        encoding="utf-8", errors="replace")
    if check and result.returncode != 0:
        raise AssertionError(
            f"git {' '.join(args)} failed ({result.returncode}): {result.stderr}")
    return result


def write_tree(repo, files):
    for relative, content in files.items():
        path = repo / relative
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(content, encoding="utf-8", newline="")


def build_repo(root, base, fork, upstream):
    repo = root / "repo"
    repo.mkdir(parents=True)
    git(repo, "init", "-q", "-b", "master")
    git(repo, "config", "user.email", "test@example.com")
    git(repo, "config", "user.name", "test")
    git(repo, "config", "commit.gpgsign", "false")
    git(repo, "config", "core.autocrlf", "false")
    write_tree(repo, base)
    git(repo, "add", "-A")
    git(repo, "commit", "-q", "-m", "base")
    git(repo, "branch", "upstream")
    write_tree(repo, fork)
    git(repo, "add", "-A")
    git(repo, "commit", "-q", "-m", "fork")
    git(repo, "checkout", "-q", "upstream")
    write_tree(repo, upstream)
    git(repo, "add", "-A")
    git(repo, "commit", "-q", "-m", "upstream change")
    git(repo, "checkout", "-q", "master")
    return repo


def conflicting_merge(repo):
    result = git(repo, "merge", "--no-ff", "--no-edit", "upstream", check=False)
    assert result.returncode != 0, "expected the merge to conflict"
    return result


def run_resolver(repo, *args):
    return subprocess.run(
        [sys.executable, str(SCRIPT), *args], cwd=repo, capture_output=True,
        text=True, encoding="utf-8", errors="replace")


def test_version_conflict_resolved(root):
    repo = build_repo(
        root / "ok", {GRADLE: BASE}, {GRADLE: FORK}, {GRADLE: UPSTREAM})
    conflicting_merge(repo)
    result = run_resolver(repo, GRADLE)
    assert result.returncode == 0, result.stderr
    content = (repo / GRADLE).read_text(encoding="utf-8")
    assert 'versionName "12.19.3"' in content, content
    assert "versionCode = 121531023" in content, content
    lines = content.splitlines()
    name_index = lines.index('        versionName "12.19.3"')
    assert lines[name_index + 1] == "        versionCode = 121531023", lines[name_index:name_index + 3]
    assert "extra = true" in content, content
    assert 'applicationIdSuffix ".moonofbridge"' in content, content
    assert "// fork: keep our own package suffix" in content, content
    assert "<<<<<<<" not in content and ">>>>>>>" not in content, content
    assert git(repo, "diff", "--name-only", "--diff-filter=U").stdout == ""
    git(repo, "commit", "-q", "--no-verify", "--no-edit")
    parents = git(repo, "log", "-1", "--format=%P").stdout.split()
    assert len(parents) == 2, parents


def test_other_file_conflict_refused(root):
    repo = build_repo(
        root / "other",
        {GRADLE: BASE, "app/other.txt": "base\n"},
        {GRADLE: FORK, "app/other.txt": "fork\n"},
        {GRADLE: UPSTREAM, "app/other.txt": "upstream\n"},
    )
    conflicting_merge(repo)
    before = (repo / GRADLE).read_text(encoding="utf-8")
    result = run_resolver(repo, GRADLE)
    assert result.returncode != 0, "non-version conflict must not be resolved"
    assert (repo / GRADLE).read_text(encoding="utf-8") == before, \
        "working tree must stay untouched on refusal"
    unmerged = git(repo, "diff", "--name-only", "--diff-filter=U").stdout.split()
    assert "app/build.gradle" in unmerged and "app/other.txt" in unmerged, unmerged


def test_non_version_conflict_in_gradle_refused(root):
    repo = build_repo(
        root / "gradle-other",
        {GRADLE: BASE + "    compileSdk = 34\n"},
        {GRADLE: FORK + "    compileSdk = 33\n"},
        {GRADLE: UPSTREAM + "    compileSdk = 35\n"},
    )
    conflicting_merge(repo)
    before = (repo / GRADLE).read_text(encoding="utf-8")
    result = run_resolver(repo, GRADLE)
    assert result.returncode != 0, "non-version conflict inside the file must fail"
    assert (repo / GRADLE).read_text(encoding="utf-8") == before
    assert "<<<<<<<" in before


def main():
    with tempfile.TemporaryDirectory() as tmp:
        root = pathlib.Path(tmp)
        test_version_conflict_resolved(root)
        test_other_file_conflict_refused(root)
        test_non_version_conflict_in_gradle_refused(root)
    print("resolve-gradle-merge tests passed")


if __name__ == "__main__":
    main()
