#!/usr/bin/env bash
set -euo pipefail

cd "$(git rev-parse --show-toplevel)"

git config core.hooksPath .githooks
chmod +x .githooks/pre-commit .githooks/commit-msg .githooks/pre-push 2>/dev/null || true

echo "Git hooks enabled from .githooks"
echo "  pre-commit: whitespace, secret-file, and app unit-test checks"
echo "  commit-msg: Conventional Commits subject check"
echo "  pre-push: unit tests and debug build"
