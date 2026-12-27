#!/bin/bash
# Stop 훅: 역할 세션이 일을 하고도 역할 노트를 안 쓴 채 끝내려 하면 한 번 되돌려 노트를 쓰게 한다.
# - 역할 worktree(.claude/worktrees/<역할>)에서 도는 세션에만 적용한다. 메인 세션과 다른 폴더는 바로 통과.
# - 이번 지시(마지막 사용자 메시지) 뒤에 파일 수정, git commit·push, PR 생성이 있었는지 대화 기록에서 본다.
#   질문에 답만 한 경우는 통과.
# - 되돌리기는 한 번만 한다 (stop_hook_active). 훅이 판단할 수 없으면 막지 않고 통과한다.
# 되돌리기는 exit 2 (stderr 가 에이전트에게 전달됨).

INPUT=$(cat)

case "$INPUT" in
  *'"stop_hook_active":true'*|*'"stop_hook_active": true'*) exit 0 ;;
esac

# JSON 에서 문자열 필드 하나 꺼내기 (jq 가 없을 수 있어 grep/sed 사용). 역슬래시 경로는 / 로 바꾼다
json_path() {
    printf '%s' "$INPUT" \
      | LC_ALL=C grep -oE "\"$1\"[[:space:]]*:[[:space:]]*\"(\\\\.|[^\"\\\\])*\"" | head -1 \
      | LC_ALL=C sed -E "s/^\"$1\"[[:space:]]*:[[:space:]]*\"//; s/\"$//; s/\\\\\\\\/\//g"
}

ROOT=$(printf '%s' "${CLAUDE_PROJECT_DIR:-$(json_path cwd)}" | tr '\\' '/')
case "$ROOT" in
  */.claude/worktrees/*) ROLE=${ROOT##*/.claude/worktrees/}; ROLE=${ROLE%%/*} ;;
  *) exit 0 ;;
esac

NOTE_DIR="2026-12-26_역할별-작업-노트"
NOTE="${ROLE_NOTE_BASE:-$HOME/AgentContext/projects/ShoppingMall/outputs}/$NOTE_DIR/$ROLE.md"
[ -f "$NOTE" ] || exit 0

TRANSCRIPT=$(json_path transcript_path)
[ -f "$TRANSCRIPT" ] || exit 0

# 마지막 사용자 메시지(도구 결과, 자동 삽입 메시지, 압축 요약은 제외) 뒤의 도구 호출 줄만 남긴다
TOOLS=$(LC_ALL=C awk '
    /"type":"user"/ && !/"type":"tool_result"/ && !/"isMeta":true/ && !/"isSidechain":true/ && !/"isCompactSummary":true/ { n = 0; next }
    /"type":"tool_use"/ { line[++n] = $0 }
    END { for (i = 1; i <= n; i++) print line[i] }' "$TRANSCRIPT")
[ -n "$TOOLS" ] || exit 0

NOTE_RE="${NOTE_DIR}[\\\\/]+${ROLE}\\.md"
WRITES=$(printf '%s\n' "$TOOLS" | LC_ALL=C grep -E '"name":"(Edit|Write|NotebookEdit)"')
SHELLS=$(printf '%s\n' "$TOOLS" | LC_ALL=C grep -E '"name":"(Bash|PowerShell)"')

# 노트를 썼으면 통과 (Edit·Write, 또는 셸에서 덧붙이기)
printf '%s\n' "$WRITES" | LC_ALL=C grep -qE "$NOTE_RE" && exit 0
printf '%s\n' "$SHELLS" | LC_ALL=C grep -E "$NOTE_RE" | LC_ALL=C grep -qE '>>|cat >|tee |sed -i|Add-Content|Set-Content' && exit 0

# 일한 흔적이 없으면 통과
if [ -z "$WRITES" ]; then
    printf '%s\n' "$SHELLS" | LC_ALL=C grep -qE 'git( -C [^ ]+)? (commit|push)|gh pr create' || exit 0
fi

echo "역할 노트가 비어 있습니다. 끝내기 전에 $NOTE 맨 위(규칙 설명 아래)에 이번 항목을 한 덩어리로 적으세요: 항목 번호·제목, 브랜치, PR 링크, 결과(통과/실패/막힘과 이유), 변경 사항, 쓴 기술과 고른 이유, 남은 문제와 이어 갈 맥락. 오래 남을 결정이 바뀌었으면 '맥락 갱신: <번호> …' 줄도 적으세요. 적은 뒤 원래 결과 보고를 다시 하세요." >&2
exit 2
