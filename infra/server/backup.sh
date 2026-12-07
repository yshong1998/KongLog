#!/usr/bin/env bash
# 서버에서 도는 DB 백업 스크립트. DB를 파일 하나로 내보내 S3(AWS의 파일 보관소)에 올린다.
# 평소에는 systemd 타이머(konglog-backup.timer)가 매일 한 번 돌린다. 손으로 돌려도 되고, 어느 폴더에서 돌려도 된다.
#   ~/konglog/infra/server/backup.sh
# 차례: 확인 → DB 내보내기 → 내보낸 파일 확인 → S3에 올리기
# - 같은 폴더의 backup.env에서 버킷 이름과 접속 키를 읽는다(backup.env.example을 복사해 만든다).
# - 그 접속 키로는 올리기만 된다. 목록 보기, 받기, 지우기는 안 된다. 옛 파일은 S3에 걸어 둔 규칙이 30일 뒤에 지운다.
# - 내보내는 동안에도 블로그는 그대로 돈다. DB를 멈추지 않는다.
# - 올린 뒤 서버에는 파일을 남기지 않는다. 서버 디스크가 망가졌을 때를 위한 백업이라 서버에 둘 이유가 없다.
# - 접속 키는 출력하지 않는다. 버킷 이름도 잘 끝났을 때는 출력하지 않는다.
#   올리다 실패하면 AWS가 내는 메시지에 버킷 이름이 들어 있다. 그 출력을 문서에 옮길 때는 가린다.
# 준비하는 순서는 infra/setup/05-db-backup.md에, 복구하는 순서는 infra/README.md의 "DB 백업과 복구"에 있다.
set -euo pipefail

COMPOSE=(docker compose -f infra/server/compose.yaml)
BACKUP_ENV=infra/server/backup.env
# S3에 올리는 도구(AWS CLI). 서버에 설치하지 않고, 올릴 때만 이미지로 띄운다.
AWS_CLI_IMAGE=amazon/aws-cli:2.43.3
# 버킷 안에서 백업을 두는 폴더. 접속 키의 권한, S3의 삭제 규칙, 확인 워크플로(backup-check.yml)가 같은 이름을 쓴다.
PREFIX=daily

say() { printf '%s\n' "$*"; }
die() {
  printf '실패: %s\n' "$*" >&2
  exit 1
}

main() {
  [ $# -eq 0 ] || die "인자를 받지 않는다. 예: infra/server/backup.sh"

  # 저장소 루트로 간다. 이 파일은 <저장소>/infra/server/ 에 있다.
  cd "$(dirname "${BASH_SOURCE[0]}")/../.."
  [ -f "$BACKUP_ENV" ] || die "$BACKUP_ENV 파일이 없다. infra/setup/05-db-backup.md의 순서로 만든다."

  local bucket
  bucket=$(sed -n 's/^BACKUP_BUCKET=//p' "$BACKUP_ENV")
  [ -n "$bucket" ] || die "$BACKUP_ENV 에 BACKUP_BUCKET 값이 없다."

  # 백업이 겹쳐 돌지 않게 한다.
  exec 9>/tmp/konglog-backup.lock
  flock -n 9 || die "다른 백업이 돌고 있다. 끝난 뒤에 다시 한다."

  local started=$SECONDS
  # 이름에 날짜와 시각(UTC)을 넣는다. 하루에 두 번 돌려도 앞의 것을 덮어쓰지 않는다.
  local name
  name=konglog-$(date -u +%Y%m%dT%H%M%SZ).dump
  # 내보낸 파일에는 DB의 모든 내용이 들어 있다. 이 계정만 읽을 수 있는 임시 폴더에 두고, 끝나면 지운다.
  umask 077
  workdir=$(mktemp -d /tmp/konglog-backup.XXXXXX)
  trap 'rm -rf "$workdir"' EXIT
  local file=$workdir/$name

  say "== 1. DB 내보내기"
  # DB 컨테이너 안의 pg_dump를 쓴다. DB와 버전이 같다. 계정과 DB 이름은 컨테이너가 이미 갖고 있는 값을 쓴다.
  # --format custom: 압축된 파일 하나로 내보낸다. 되살릴 때는 pg_restore를 쓴다.
  # -T: 터미널 없이 돈다. 타이머가 돌릴 때는 터미널이 없다.
  "${COMPOSE[@]}" exec -T db sh -c 'pg_dump --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" --format custom' >"$file" ||
    die "DB를 내보내지 못했다. docker compose -f infra/server/compose.yaml ps 로 db가 떠 있는지 본다. 올린 것은 없다."

  say ""
  say "== 2. 내보낸 파일 확인"
  # 파일을 처음부터 끝까지 다시 읽어 본다. 중간에 끊긴 파일은 여기서 걸린다.
  # --file=/dev/null: 읽은 결과는 버린다. 목차만 보는 --list는 뒤가 끊긴 파일을 잡지 못한다.
  "${COMPOSE[@]}" exec -T db pg_restore --file=/dev/null <"$file" ||
    die "내보낸 파일을 끝까지 읽지 못했다. 올린 것은 없다."
  local tables
  tables=$("${COMPOSE[@]}" exec -T db pg_restore --list <"$file" | grep -c ' TABLE DATA ') ||
    die "내보낸 파일에 테이블이 하나도 없다. 올린 것은 없다."
  local bytes
  bytes=$(stat -c %s "$file")
  say "테이블 ${tables}개, ${bytes}바이트."

  say ""
  say "== 3. S3에 올리기"
  # 접속 키는 backup.env에서 컨테이너로 바로 넘어간다. 이 스크립트는 키를 읽지 않는다.
  # --memory: 2GB 서버라서 올리는 도구가 쓸 메모리에도 상한을 둔다.
  docker run --rm --env-file "$BACKUP_ENV" --memory 256m \
    --volume "$workdir:/backup:ro" "$AWS_CLI_IMAGE" \
    s3 cp "/backup/$name" "s3://$bucket/$PREFIX/$name" --only-show-errors ||
    die "S3에 올리지 못했다. 위의 메시지를 본다. 볼 곳은 infra/setup/05-db-backup.md의 \"걸리는 곳\"에 있다."
  say "올렸다: $PREFIX/$name"

  say ""
  say "끝났다($((SECONDS - started))초 걸렸다)."
}

main "$@"
