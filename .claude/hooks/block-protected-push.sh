#!/bin/bash
# PreToolUse 훅 (Bash|PowerShell): main·master 로 가는 git push 를 막는다.
# settings.json 의 deny 규칙은 명령 글자만 보므로, main 에 있는 채로 대상 없이 치는
# "git push" / "git push origin" / "git push origin HEAD" 는 못 막는다. 이 훅이 현재 브랜치를 보고 막는다.
# 차단은 exit 2 (stderr 가 에이전트에게 전달됨). 그 밖의 경우는 exit 0 으로 일반 권한 흐름을 따른다.

INPUT=$(cat)

# 대부분의 명령은 git push 와 무관하므로 바로 통과
case "$INPUT" in
  *[Gg][Ii][Tt]*[Pp][Uu][Ss][Hh]*) ;;
  *) exit 0 ;;
esac

# JSON 에서 문자열 필드 하나 꺼내기 (jq 가 없을 수 있어 grep/sed 사용)
json_field() {
    printf '%s' "$INPUT" \
      | LC_ALL=C grep -oE "\"$1\"[[:space:]]*:[[:space:]]*\"(\\\\.|[^\"\\\\])*\"" | head -1 \
      | LC_ALL=C sed -E "s/^\"$1\"[[:space:]]*:[[:space:]]*\"//; s/\"$//"
}

if command -v jq >/dev/null 2>&1; then
    COMMAND=$(printf '%s' "$INPUT" | jq -r '.tool_input.command // empty')
    HOOK_CWD=$(printf '%s' "$INPUT" | jq -r '.cwd // empty')
else
    COMMAND=$(json_field command | sed 's/\\n/\n/g; s/\\t/ /g; s/\\"/"/g; s/\\\\/\\/g')
    HOOK_CWD=$(json_field cwd | sed 's/\\\\/\//g')
fi
[ -n "$COMMAND" ] || exit 0
[ -n "$HOOK_CWD" ] && [ -d "$HOOK_CWD" ] || HOOK_CWD="$PWD"

# here-doc 본문(<<EOF ... EOF)은 명령이 아니라 글이므로 뺀다 (PR 본문·파일 내용에 적힌 "git push" 오탐 방지)
STRIPPED=$(printf '%s\n' "$COMMAND" | awk '
    d != "" { t = $0; sub(/\r$/, "", t); sub(/^[ \t]+/, "", t); if (t == d) d = ""; next }
    { print }
    match($0, /<<-?[ \t]*[^ \t;&|<>]+/) && substr($0, RSTART + 2, 1) != "<" {
        d = substr($0, RSTART, RLENGTH); sub(/^<<-?[ \t]*/, "", d); gsub(/[^A-Za-z0-9_]/, "", d)
    }')

# 공백 없는 따옴표 단어(경로, 브랜치 이름: -C "C:/repo", "main")는 따옴표만 벗기고,
# 나머지 따옴표 안 글자(커밋 메시지 등)는 명령으로 보지 않도록 가린다
MASKED=$(printf '%s\n' "$STRIPPED" \
  | sed -E "s/\"([^\" 	;&|]*)\"/\1/g; s/'([^' 	;&|]*)'/\1/g" \
  | sed -E "s/\"[^\"]*\"/\"_\"/g; s/'[^']*'/'_'/g")

# 명령 구간 나누기: && || ; | 줄바꿈
SEGMENTS=$(printf '%s\n' "$MASKED" | sed -E 's/&&|\|\|/\n/g; s/[;|]/\n/g')

# 마지막 cd 대상 (cd 폴더 && git push 형태)
CD_DIR=$(printf '%s\n' "$SEGMENTS" | sed -nE 's/^[[:space:]]*(cd|Set-Location|pushd)[[:space:]]+([^[:space:]]+).*$/\2/p' | tail -1)
case "$CD_DIR" in "~"*) CD_DIR="$HOME${CD_DIR#\~}" ;; esac

block() {
    echo "차단: 보호 브랜치 '$1'(으)로 push 할 수 없습니다. dev/<주제> 브랜치에서 'git push -u origin dev/<주제>' 후 PR 을 만드세요." >&2
    exit 2
}

while IFS= read -r seg; do
    printf '%s\n' "$seg" | grep -qE '(^|[[:space:]/\\])[Gg][Ii][Tt](\.exe)?([[:space:]]+-[Cc][[:space:]]+[^[:space:]]+)?[[:space:]]+push([[:space:]]|$)' || continue

    # 대상이 글자로 적힌 경우: main, HEAD:main, +main, refs/heads/main, --all, --mirror
    for b in main master; do
        printf '%s\n' "$seg" | grep -qE "([[:space:]+:]|refs/heads/)${b}([[:space:]]|$)" && block "$b"
    done
    printf '%s\n' "$seg" | grep -qE '[[:space:]]--(all|mirror|branches)([[:space:]]|$)' && block "main"

    # 위치 인자(원격, 보낼 브랜치) 세기. 보낼 브랜치가 HEAD 가 아닌 이름이면 그 이름이 대상
    args=$(printf '%s\n' "$seg" | sed -E 's/^.*[[:space:]]push([[:space:]]|$)//')
    n=0; src=""
    set -f
    for w in $args; do
        case "$w" in
            -*) ;;
            *) n=$((n + 1)); [ "$n" -eq 2 ] && src="$w" ;;
        esac
    done
    set +f
    case "$src" in ""|HEAD|@) ;; *) continue ;; esac

    # 대상 없이 친 push: 그 명령이 실행될 폴더의 현재 브랜치를 확인
    gdir=$(printf '%s\n' "$seg" | sed -nE 's/^.*[[:space:]]-[Cc][[:space:]]+([^[:space:]]+).*$/\1/p')
    branch=$(cd "$HOOK_CWD" 2>/dev/null && { [ -z "$CD_DIR" ] || cd "$CD_DIR" 2>/dev/null; } \
      && git -C "${gdir:-.}" rev-parse --abbrev-ref HEAD 2>/dev/null)
    case "$branch" in main|master) block "$branch" ;; esac
done <<EOF_SEGS
$SEGMENTS
EOF_SEGS

exit 0
