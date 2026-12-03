#!/usr/bin/env bash
# 서버에서 도는 배포 스크립트. 프론트엔드와 백엔드 이미지를 주어진 커밋의 것으로 바꾼다.
# 평소에는 GitHub Actions(.github/workflows/deploy.yml)가 SSH로 접속해 돌린다.
# 이전 이미지로 되돌릴 때는 서버에서 손으로 돌린다. 어느 폴더에서 돌려도 된다.
#   ~/konglog/infra/server/deploy.sh <커밋 번호 40자>
# 차례: 확인 → 새 이미지 받기 → 설정 파일을 그 커밋으로 맞추기 → 컨테이너 다시 띄우기 → 응답 확인 → 옛 이미지 지우기
# - main에 있는 커밋만 받는다. 이미지는 main에 합쳐진 커밋에만 있다.
# - 새 이미지를 다 받기 전에는 아무것도 바꾸지 않는다. 받지 못하면 돌던 것이 그대로 돈다.
# - 설정 파일(compose.yaml, Caddyfile)은 앞으로만 간다. 지금보다 옛 커밋을 넣으면 이미지만 되돌린다.
# - Caddy와 DB의 이미지는 건드리지 않는다. compose.yaml에서 버전을 바꿨을 때만 바뀐다.
# - 이미지만 지운다. DB 데이터와 인증서(볼륨)는 건드리지 않는다.
# - 출력은 GitHub Actions 기록에 남고, 공개 저장소라 누구나 본다. 비밀 값을 출력하지 않는다.
#   docker compose config에는 꼭 -q를 붙인다. 빼면 .env의 비밀번호가 나온다.
# 자세한 설명은 infra/README.md의 "서버에 배포하기"에 있다.
set -euo pipefail

IMAGE_PREFIX=ghcr.io/yshong1998/konglog
ENV_FILE=infra/server/.env
COMPOSE=(docker compose -f infra/server/compose.yaml)
# 새 컨테이너가 답할 때까지 기다리는 시간(초). 백엔드는 뜨는 데 30초쯤 걸린다.
WAIT_SECONDS=180

say() { printf '%s\n' "$*"; }
die() {
  printf '실패: %s\n' "$*" >&2
  exit 1
}

# 스크립트 전체를 함수 하나에 담는다. 도는 중에 git이 이 파일을 새 것으로 바꿔도, 이미 읽어 둔 내용으로 끝까지 돈다.
main() {
  # 배포용 접속 키에는 "이 스크립트만 돌릴 수 있다"는 제한이 걸려 있다(infra/setup/04-auto-deploy.md).
  # 그 키로 접속하면, 접속한 쪽이 보낸 말은 인자가 아니라 이 환경 변수에 담겨 온다.
  if [ -n "${SSH_ORIGINAL_COMMAND:-}" ]; then
    local words
    read -r -a words <<<"$SSH_ORIGINAL_COMMAND"
    set -- "${words[@]}"
  fi

  [ $# -eq 1 ] || die "커밋 번호 하나를 넣는다. 예: infra/server/deploy.sh <커밋 번호 40자>"
  local sha=$1
  # 정해진 모양만 받는다. 이 값이 아래 명령들에 그대로 들어간다.
  [[ $sha =~ ^[0-9a-f]{40}$ ]] || die "커밋 번호는 숫자와 영문 소문자 a~f로 된 40자다."

  # 저장소 루트로 간다. 이 파일은 <저장소>/infra/server/ 에 있다.
  cd "$(dirname "${BASH_SOURCE[0]}")/../.."
  [ -f "$ENV_FILE" ] || die "$ENV_FILE 파일이 없다. infra/setup/03-domain-and-first-deploy.md의 순서로 만든다."

  # 배포가 겹쳐 돌지 않게 한다. 먼저 시작한 쪽이 끝날 때까지 다른 쪽은 바로 실패한다.
  exec 9>/tmp/konglog-deploy.lock
  flock -n 9 || die "다른 배포가 돌고 있다. 끝난 뒤에 다시 한다."

  local frontend=$IMAGE_PREFIX-frontend:$sha
  local backend=$IMAGE_PREFIX-backend:$sha
  local old_frontend old_backend
  old_frontend=$(sed -n 's/^FRONTEND_IMAGE=//p' "$ENV_FILE")
  old_backend=$(sed -n 's/^BACKEND_IMAGE=//p' "$ENV_FILE")
  [ -n "$old_frontend" ] && [ -n "$old_backend" ] || die "$ENV_FILE 에 FRONTEND_IMAGE, BACKEND_IMAGE 줄이 없다."

  say "지금 떠 있는 것: ${old_backend##*:}"
  say "새로 띄울 것:   $sha"

  say ""
  say "== 1. 확인"
  # 서버에서 손으로 고친 파일이 있으면 멈춘다. 저장소와 다른 설정이 서버에만 남는 일을 막는다.
  if [ -n "$(git status --porcelain --untracked-files=no)" ]; then
    git status --short --untracked-files=no
    die "서버에서 고친 파일이 있다. 저장소에 반영하거나 git checkout -- <파일>로 되돌린 뒤에 다시 한다."
  fi
  git fetch --quiet origin main
  if ! git cat-file -e "$sha^{commit}" 2>/dev/null || ! git merge-base --is-ancestor "$sha" origin/main; then
    die "main에 없는 커밋이다."
  fi
  say "main에 있는 커밋이다."

  say ""
  say "== 2. 새 이미지 받기"
  docker pull --quiet "$frontend" || die "프론트엔드 이미지를 받지 못했다. 그 커밋의 이미지 만들기가 성공했는지 GitHub의 Actions에서 본다. 바꾼 것은 없다."
  docker pull --quiet "$backend" || die "백엔드 이미지를 받지 못했다. 그 커밋의 이미지 만들기가 성공했는지 GitHub의 Actions에서 본다. 바꾼 것은 없다."

  say ""
  say "== 3. 설정 파일 맞추기"
  local head caddyfile_changed=0
  head=$(git rev-parse HEAD)
  if [ "$head" = "$sha" ]; then
    say "설정 파일은 이미 이 커밋의 것이다."
  elif git merge-base --is-ancestor "$head" "$sha"; then
    git diff --quiet "$head" "$sha" -- infra/server/Caddyfile || caddyfile_changed=1
    git checkout --quiet --detach "$sha"
    say "설정 파일을 ${head:0:7}에서 ${sha:0:7}로 맞췄다."
  else
    say "지금의 설정 파일(${head:0:7})보다 옛 커밋이다. 설정 파일은 그대로 두고 이미지만 바꾼다."
  fi

  say ""
  say "== 4. 컨테이너 다시 띄우기"
  # 새 이미지 이름을 넣었을 때 설정이 맞는지 먼저 본다. 여기서 틀리면 .env와 컨테이너는 그대로다.
  FRONTEND_IMAGE=$frontend BACKEND_IMAGE=$backend "${COMPOSE[@]}" config -q ||
    die "설정이 맞지 않는다. 새로 필요한 환경 변수가 $ENV_FILE 에 빠졌는지 본다. 돌던 컨테이너는 그대로 돈다."
  sed -i \
    -e "s|^FRONTEND_IMAGE=.*|FRONTEND_IMAGE=$frontend|" \
    -e "s|^BACKEND_IMAGE=.*|BACKEND_IMAGE=$backend|" \
    "$ENV_FILE"
  # 이미지나 설정이 바뀐 컨테이너만 다시 만든다. DB는 그대로 떠 있다.
  "${COMPOSE[@]}" up -d
  if [ "$caddyfile_changed" = 1 ]; then
    # Caddyfile은 컨테이너를 띄울 때 연결되므로, 파일이 바뀌면 Caddy를 다시 켜야 새 내용을 읽는다.
    say "Caddyfile이 바뀌어 Caddy를 다시 켠다."
    "${COMPOSE[@]}" restart caddy
  fi

  say ""
  say "== 5. 응답 확인"
  local domain waited=0
  domain=$(sed -n 's/^SITE_DOMAIN=//p' "$ENV_FILE")
  # 서버 안에서 Caddy를 거쳐 부른다. --resolve는 "이 도메인은 이 서버 자신"이라고 알려 준다.
  local curl_opts=(--silent --fail --output /dev/null --max-time 5 --resolve "$domain:443:127.0.0.1")
  # 내 컴퓨터에서 localhost로 띄웠을 때는 Caddy가 직접 만든 인증서를 써서, 인증서 검사를 건너뛴다.
  if [ "$domain" = localhost ]; then
    curl_opts+=(--insecure)
  fi
  until curl "${curl_opts[@]}" "https://$domain/api/ping" && curl "${curl_opts[@]}" "https://$domain/"; do
    if [ "$waited" -ge "$WAIT_SECONDS" ]; then
      "${COMPOSE[@]}" ps --all --format 'table {{.Service}}\t{{.Image}}\t{{.Status}}' || true
      die "${WAIT_SECONDS}초를 기다려도 답이 없다. 서버에서 docker compose -f infra/server/compose.yaml logs <이름>으로 기록을 본다. 되돌리는 방법은 infra/README.md에 있다."
    fi
    sleep 5
    waited=$((waited + 5))
  done
  say "화면과 /api/ping이 답한다(${waited}초쯤 걸렸다)."

  say ""
  say "== 6. 옛 이미지 지우기"
  if [ "$old_frontend" = "$frontend" ] && [ "$old_backend" = "$backend" ]; then
    say "같은 번호를 다시 띄웠다. 지우지 않는다."
  else
    # 지금 쓰는 것과 바로 전 것만 남긴다. 더 옛것은 다시 필요하면 ghcr.io에서 받는다.
    remove_old_images "$IMAGE_PREFIX-frontend" "$frontend" "$old_frontend"
    remove_old_images "$IMAGE_PREFIX-backend" "$backend" "$old_backend"
  fi

  say ""
  say "끝났다. 지금 떠 있는 것:"
  "${COMPOSE[@]}" ps --format 'table {{.Service}}\t{{.Image}}\t{{.Status}}'
}

# 이미지 이름($1)의 태그 가운데 남길 두 개($2, $3)가 아닌 것을 지운다. 지우지 못해도 배포는 실패로 치지 않는다.
remove_old_images() {
  local repository=$1 keep_now=$2 keep_previous=$3 image removed=0
  while read -r image; do
    case $image in
      "$keep_now" | "$keep_previous" | *":<none>") continue ;;
    esac
    if docker image rm "$image" >/dev/null 2>&1; then
      say "지웠다: $image"
      removed=$((removed + 1))
    else
      say "지우지 못했다(쓰는 중일 수 있다): $image"
    fi
  done < <(docker image ls --format '{{.Repository}}:{{.Tag}}' "$repository")
  if [ "$removed" -eq 0 ]; then
    say "${repository##*/}: 지울 것이 없다."
  fi
}

main "$@"
