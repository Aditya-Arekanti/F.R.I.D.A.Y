#!/data/data/com.termux/files/usr/bin/bash
# Publish the cleaned FRIDAY source to a review branch and open a draft PR.
# This script NEVER pushes to main and NEVER modifies ~/jarvis.
set -euo pipefail

REPO="Aditya-Arekanti/F.R.I.D.A.Y"
REPO_URL="https://github.com/${REPO}.git"
BRANCH="audit/friday-source-review"
TARGET_DIR="$HOME/friday-publish-review"
SOURCE_DIR="$(cd "$(dirname "$0")" && pwd)"

if ! command -v pkg >/dev/null 2>&1; then
  echo "Run this script inside Termux on Android."
  exit 1
fi

if ! command -v git >/dev/null 2>&1; then
  pkg install -y git
fi
if ! command -v gh >/dev/null 2>&1; then
  echo "Installing GitHub CLI for secure browser-based sign-in..."
  pkg install -y gh
fi

if ! gh auth status --hostname github.com >/dev/null 2>&1; then
  echo "Sign in to the GitHub account that owns ${REPO}."
  gh auth login --hostname github.com --git-protocol https --web
fi
gh auth setup-git

if [ -e "$TARGET_DIR" ]; then
  echo "Safe stop: $TARGET_DIR already exists. Nothing was overwritten."
  echo "Inspect that folder before deciding whether to remove or reuse it."
  exit 1
fi

echo "Cloning ${REPO} into a separate review folder..."
git clone "$REPO_URL" "$TARGET_DIR"
git -C "$TARGET_DIR" checkout -b "$BRANCH"

# Copy only the already-cleaned staging source. The original ~/jarvis is untouched.
cp -a "$SOURCE_DIR"/. "$TARGET_DIR"/

# Refuse to publish common private runtime files even if one appears unexpectedly.
if find "$TARGET_DIR" -type f \
  \( -name '.env' -o -name '*.pem' -o -name '*.p12' -o -name '*.pfx' \
     -o -name '*.keystore' -o -name 'contacts.json' -o -name '*.sqlite' \
     -o -name '*.sqlite3' -o -name '*.db' -o -name '*.log' \) \
  -not -name '.env.example' | grep -q .; then
  echo "Safety stop: private/runtime files were found in the publish folder."
  exit 1
fi

ACCOUNT="$(gh api user --jq .login)"
ACCOUNT_ID="$(gh api user --jq .id)"
git -C "$TARGET_DIR" config user.name "$ACCOUNT"
git -C "$TARGET_DIR" config user.email "${ACCOUNT_ID}+${ACCOUNT}@users.noreply.github.com"

git -C "$TARGET_DIR" add -A
if git -C "$TARGET_DIR" diff --cached --quiet; then
  echo "No source changes to publish."
  exit 0
fi

git -C "$TARGET_DIR" commit -m "Add cleaned FRIDAY Android assistant source"
echo "Pushing review branch ${BRANCH}; main will not be changed."
git -C "$TARGET_DIR" push -u origin "$BRANCH"

echo "Opening a draft pull request for review..."
if gh pr view "$BRANCH" --repo "$REPO" >/dev/null 2>&1; then
  gh pr view "$BRANCH" --repo "$REPO" --web
else
  gh pr create --draft --repo "$REPO" --base main --head "$BRANCH" \
    --title "Add FRIDAY Android assistant source" \
    --body "Uploads the cleaned FRIDAY source on a review branch. This draft PR does not modify main. CI results and Android companion build must be reviewed before merging."
fi

echo
echo "Review branch published successfully: https://github.com/${REPO}/tree/${BRANCH}"
echo "Your original ~/jarvis project and main branch were not modified."
