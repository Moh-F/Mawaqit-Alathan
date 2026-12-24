#!/usr/bin/env bash
# The public repository holds only the downloads (its address is built into every installed app); the code is in this
# one. As long as both are the same repository, every command here does nothing.
#   public-repo.sh env             prints PUB_REPO=… and SPLIT=true|false (for $GITHUB_ENV)
#   public-repo.sh files           copies README, PRIVACY, CHANGELOG and LICENSE there (only what changed)
#   public-repo.sh mirror TAG…     copies published releases of this repository there; "latest" is the newest app version
# Needs GITHUB_REPOSITORY and, for files / mirror: PUB_TOKEN (contents: write on the public repository) and GH_TOKEN (this one).
set -euo pipefail
cd "$(dirname "$0")/.."
prop() { grep "^$1=" gradle.properties | cut -d= -f2 | tr -d '[:space:]'; }
PUB_REPO="$(prop GITHUB_OWNER)/$(prop GITHUB_REPO)"
SPLIT=true
[ "${PUB_REPO,,}" = "${GITHUB_REPOSITORY,,}" ] && SPLIT=false

need_token() {
  [ -n "${PUB_TOKEN:-}" ] || { echo "::error::Missing secret RELEASES_TOKEN (contents: write on $PUB_REPO)"; exit 1; }
  # after a rename the old name leads back to this repository until the public one exists
  local name
  name=$(GH_TOKEN="$PUB_TOKEN" gh api "repos/$PUB_REPO" --jq .full_name) || { echo "::error::RELEASES_TOKEN cannot reach $PUB_REPO"; exit 1; }
  [ "${name,,}" = "${PUB_REPO,,}" ] || { echo "::error::$PUB_REPO does not exist yet (it leads to $name)"; exit 1; }
}

put_file() { # source, path in the public repository
  [ -f "$1" ] || return 0
  local old new
  new=$(git hash-object --no-filters "$1")
  old=$(GH_TOKEN="$PUB_TOKEN" gh api "repos/$PUB_REPO/contents/$2" --jq .sha 2>/dev/null) || old=""
  [ "$old" = "$new" ] && return 0
  base64 -w0 "$1" | jq -Rs --arg m "Update $2" --arg s "$old" '{message:$m, content:.} + (if $s == "" then {} else {sha:$s} end)' |
    GH_TOKEN="$PUB_TOKEN" gh api -X PUT "repos/$PUB_REPO/contents/$2" --input - --jq '"updated " + .content.path'
}

case "${1:-}" in
  env) echo "PUB_REPO=$PUB_REPO"; echo "SPLIT=$SPLIT" ;;
  files)
    [ "$SPLIT" = true ] || { echo "Code and downloads are in one repository - nothing to do"; exit 0; }
    need_token
    put_file docs/public/README.md README.md
    for f in PRIVACY.md CHANGELOG.md LICENSE; do put_file "$f" "$f"; done ;;
  mirror)
    [ "$SPLIT" = true ] || { echo "Code and downloads are in one repository - nothing to do"; exit 0; }
    shift; need_token
    for tag in "$@"; do
      if GH_TOKEN="$PUB_TOKEN" gh release view "$tag" --repo "$PUB_REPO" >/dev/null 2>&1; then echo "$tag is already there"; continue; fi
      dir=$(mktemp -d)
      gh release download "$tag" --repo "$GITHUB_REPOSITORY" --dir "$dir"
      gh release view "$tag" --repo "$GITHUB_REPOSITORY" --json body --jq .body > "$dir.md"
      title=$(gh release view "$tag" --repo "$GITHUB_REPOSITORY" --json name --jq .name)
      latest=false; [[ "$tag" == v* ]] && latest=true
      # a draft first: the apps see the release only when all of its files are there
      GH_TOKEN="$PUB_TOKEN" gh release create "$tag" "$dir"/* --repo "$PUB_REPO" --draft --title "$title" --notes-file "$dir.md"
      GH_TOKEN="$PUB_TOKEN" gh release edit "$tag" --repo "$PUB_REPO" --draft=false --latest="$latest"
      echo "copied $tag"
    done ;;
  *) echo "usage: public-repo.sh env|files|mirror TAG…"; exit 2 ;;
esac
