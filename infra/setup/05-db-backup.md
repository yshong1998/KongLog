# 5. DB 백업

서버의 DB를 매일 내보내 S3(AWS의 파일 보관소)에 보관하게 하는 준비입니다. 한 번만 합니다. AWS 콘솔에서 하는 일, 서버에 값을 넣는 일, GitHub 화면의 설정은 사람이 직접 합니다.

백업이 도는 방법, 실패했을 때 볼 곳, 복구하는 순서는 [README.md](../README.md)의 "DB 백업과 복구"에 있습니다. 여기에는 그 전에 해 둘 일과 복구 연습을 적습니다.

버킷 이름, 접속 키, 계정 번호는 어디에도 적지 않습니다. 대화, 이슈, 문서에 붙이지 않습니다. 명령에 필요한 곳은 `<버킷 이름>`처럼 적습니다.

## 정한 값

| 항목 | 값 |
| --- | --- |
| 보관하는 곳 | S3 버킷(파일을 담는 통) 하나. 밖에서 볼 수 없는 비공개 |
| 버킷의 지역 | 시드니(`ap-southeast-2`). 서버와 같은 곳 |
| 버킷 안의 폴더 | `daily/` |
| 파일 이름 | `konglog-<날짜와 시각>.dump`. 시각은 UTC. 예: `konglog-20261207T190003Z.dump` |
| 도는 때 | 매일 19:00 UTC(한국 시각 새벽 4시) |
| 보관 기간 | 30일. S3에 걸어 둔 규칙이 지웁니다 |
| 서버의 권한 | IAM 사용자 `konglog-backup-upload`. `daily/` 아래에 올리기만 됩니다 |
| 올리는 도구 | AWS CLI. 서버에 설치하지 않고 이미지(`amazon/aws-cli:2.43.3`)로 띄웁니다 |
| 실패를 아는 방법 | GitHub Actions의 `Backup check`가 매일 한 번 S3를 보고, 새 백업이 없으면 실패합니다. GitHub가 메일로 알립니다. 예정은 21:17 UTC이지만 실제로는 8~18시간 늦게 돌았습니다("한 기록") |
| 확인하는 쪽의 권한 | IAM 사용자 `konglog-backup-check`. 버킷의 파일 목록만 볼 수 있습니다 |

정한 이유입니다.

- 보관 기간 30일: 문제를 한 달 뒤에 알아채도 그 전의 상태로 되돌릴 수 있습니다. 요금 차이는 거의 없습니다(아래 "요금").
- 지우는 일을 서버가 아니라 S3의 규칙에 맡긴 것은, 서버의 키로는 아무것도 지울 수 없게 하기 위해서입니다. 서버의 키가 새더라도 지난 백업을 읽거나 지울 수 없습니다.
- 서버의 키와 확인하는 쪽의 권한을 나눈 것도 같은 이유입니다. 서버는 올리기만, GitHub는 목록 보기만 합니다. 백업 파일을 받을 수 있는 것은 AWS 콘솔에 로그인한 사람뿐입니다.
- 서버와 GitHub 양쪽에 접속 키를 둡니다. 대신 키마다 할 수 있는 일을 하나로 줄였습니다. 서버의 키는 올리기, GitHub의 키는 목록 보기입니다.
- GitHub에는 키 없이 들어가는 방법(OIDC)이 있지만, 이 AWS 계정에서는 쓸 수 없었습니다. 이유는 6번에 있습니다.
- AWS CLI를 서버에 설치하지 않은 것은, 서버에 손으로 설치한 것을 늘리지 않기 위해서입니다. 버전이 스크립트에 적혀 있어 서버를 다시 만들어도 같은 것이 뜹니다.
- 새벽 4시: 읽는 사람이 가장 적은 때입니다. 내보내는 동안 DB는 멈추지 않습니다.

이 구성이 막지 못하는 것입니다.

- 하루에 한 번이라, 마지막 백업 뒤에 쓴 내용은 복구할 수 없습니다. 최대 24시간 치입니다.
- 서버의 키로 같은 이름의 파일을 다시 올려 덮어쓰는 것은 막지 못합니다. 파일 이름에 시각이 들어 있어 평소에는 일어나지 않지만, 키가 샜을 때는 가능합니다. 막으려면 버킷의 "버전 관리"(덮어써도 옛 내용을 남기는 기능)를 켭니다. 지우는 규칙이 복잡해져서 지금은 켜지 않았습니다.
- GitHub의 키가 새면 백업 파일의 이름, 크기, 올라온 때를 볼 수 있습니다. 파일의 내용은 볼 수 없습니다.

## 백업 파일에 담기는 것

백업은 DB 전체를 내보낸 것입니다. 글만 들어 있지 않습니다.

| 테이블 | 담기는 것 |
| --- | --- |
| `post`, `tag`, `post_tag` | 글과 태그 |
| `member` | 회원의 이메일과 비밀번호 해시(비밀번호를 복원할 수 없게 바꾼 값). 지금은 관리자 한 명입니다 |
| `spring_session`, `spring_session_attributes` | 로그인해 있는 사람의 세션. 그 사람의 이메일이 들어 있습니다 |

- 비밀번호 원문은 들어 있지 않습니다. 다만 해시가 있으면 짧은 비밀번호는 여러 값을 넣어 보는 방법으로 알아낼 수 있습니다.
- 그래서 백업 파일은 접속 키와 같은 비밀 값으로 다룹니다. 버킷을 비공개로 두고, 내 컴퓨터나 서버에 받은 파일은 쓰고 나서 지우고, 다른 곳에 올리거나 보내지 않습니다.
- 백업 파일이 샜다고 보이면 관리자 비밀번호를 바꾸고 로그인해 있던 세션을 지웁니다. 순서는 [6. 관리자 계정](06-admin-account.md)의 "비밀번호를 바꿀 때"에 있습니다.
- 세션 테이블에 무엇이 들어가는지는 백엔드 세션이 알려 준 내용입니다(2026-12-07). 내보낸 파일을 열어 보지는 않았습니다.

## 요금

2026-12-07에 AWS의 요금표(2026-11-29에 나온 것)에서 시드니 지역의 값을 확인했습니다.

| 항목 | 요금 |
| --- | --- |
| 보관 (S3 Standard) | 1GB에 월 0.025달러 |
| 올리기, 목록 보기 요청 | 1,000번에 0.0055달러 |
| 서버에서 S3로 보내는 데이터 | 없음 |

- 테스트용 글 26개가 든 DB를 내보낸 파일이 13,731바이트였습니다(내 컴퓨터에서 잰 값).
- 서버의 실제 백업 파일은 8,820바이트입니다(2026-12-08, 글이 0개일 때). 이 크기로는 30일 치가 265KB쯤입니다.
- 파일 하나를 1MB로 넉넉히 잡아도 30일 치가 30MB이고, 월 0.00075달러입니다. 요청은 한 달에 올리기 30번과 목록 보기 30번쯤이라 0.0004달러가 안 됩니다.
- 복구할 때 파일을 내 컴퓨터로 받는 요금은 확인하지 않았습니다. 파일이 작아서 받더라도 위 값들과 비슷한 크기입니다.
- 2026-12-09에 AWS 결제 화면의 이번 달 금액은 0달러였습니다. 첫 달이 지난 뒤의 청구액은 아직 보지 못했습니다.

## 1. S3 버킷 만들기

AWS 콘솔에서 합니다. 이 문서의 메뉴 이름은 AWS 문서(영문)를 보고 적었고, 문서에 나오지 않는 것은 기억으로 적었습니다. 콘솔이 한국어면 이름이 번역되어 있고, 실제 화면과 조금 다를 수 있습니다. 다른 곳은 "한 기록"에 적습니다.

1. 콘솔 위쪽의 검색 칸에서 `S3`를 찾아 들어갑니다.
2. 오른쪽 위의 지역이 "아시아 태평양(시드니) ap-southeast-2"인지 봅니다. 아니면 바꿉니다. 버킷을 만든 뒤에는 지역을 바꿀 수 없습니다.
3. 왼쪽의 "General purpose buckets"에서 "Create bucket"을 누릅니다.
4. "Bucket name"에 이름을 넣습니다.
   - AWS 전체에서 하나뿐인 이름이어야 합니다. `konglog-db-backup-` 뒤에 아무 글자나 여덟 자쯤 붙이면 겹치지 않습니다.
   - 영문 소문자, 숫자, 하이픈(`-`)만 씁니다. 3자에서 63자입니다.
   - 이름은 나중에 바꿀 수 없습니다. 이 이름을 저장소, 이슈, 대화에 적지 않습니다.
5. 나머지는 처음 값 그대로 둡니다. 아래와 같은지만 봅니다.

   | 항목 | 둘 값 |
   | --- | --- |
   | Object Ownership | "ACLs disabled" (Bucket owner enforced) |
   | Block Public Access settings for this bucket | "Block all public access"가 켜져 있음 (네 칸 모두) |
   | Bucket Versioning | "Disable" |
   | Default encryption | "Server-side encryption with Amazon S3 managed keys (SSE-S3)" |

6. 맨 아래의 "Create bucket"을 누릅니다.

- "Block all public access"가 켜져 있으면 이 버킷의 파일은 밖에서 주소로 열 수 없습니다. 끄지 않습니다.

## 2. 30일 뒤에 지우는 규칙 걸기

S3에서는 이것을 수명 주기 규칙(Lifecycle rule)이라고 부릅니다.

1. 방금 만든 버킷을 눌러 들어가서 "Management" 탭을 엽니다.
2. "Create lifecycle rule"을 누릅니다.
3. "Lifecycle rule name"에 `expire-daily-30d`를 넣습니다.
4. 규칙의 범위는 "Limit the scope to specific prefixes or tags"를 고르고, "Prefix"에 `daily/`를 넣습니다. 끝의 `/`까지 넣습니다.
5. "Lifecycle rule actions"에서 두 칸을 켭니다.
   - "Expire current versions of objects": "Number of days after object creation"에 `30`을 넣습니다.
   - "Delete expired delete markers or incomplete multipart uploads": "Delete incomplete multipart uploads"를 켜고 날짜 칸에 `7`을 넣습니다.
6. "Create rule"을 누릅니다.

- 둘째 칸은 큰 파일을 나눠 올리다가 중간에 끊긴 조각을 지웁니다. 조각은 목록에 보이지 않는데도 요금이 붙습니다. 지금은 파일이 작아 조각으로 나뉘지 않지만, DB가 커진 뒤를 위해 켜 둡니다.
- 지우는 일은 정해진 날에 바로 일어나지 않고 조금 늦을 수 있습니다. AWS 문서에 따르면 30일이 지난 파일은 아직 남아 있어도 요금이 붙지 않습니다.

## 3. 서버가 쓸 올리기 전용 권한 만들기

IAM은 AWS에서 "누가 무엇을 할 수 있는지"를 정하는 곳입니다. 서버만 쓰는 사용자를 하나 만들고, 올리기만 허락합니다.

### 사용자 만들기

1. 콘솔의 검색 칸에서 `IAM`을 찾아 들어갑니다.
2. 왼쪽의 "Users"에서 "Create user"를 누릅니다.
3. "User name"에 `konglog-backup-upload`를 넣습니다. 이 사용자가 콘솔에 로그인할 수 있게 하는 칸은 켜지 않습니다. "Next"를 누릅니다.
4. 권한을 고르는 화면에서는 아무것도 고르지 않고 "Next"를 누른 뒤 "Create user"를 누릅니다.

### 올리기만 허락하기

1. "Users"에서 `konglog-backup-upload`를 눌러 들어갑니다.
2. "Permissions" 탭에서 "Add permissions" → "Create inline policy"를 누릅니다.
3. 편집 방식에서 "JSON"을 고르고, 들어 있는 내용을 지운 뒤 아래를 붙입니다. `<버킷 이름>`을 1번에서 만든 이름으로 바꿉니다.

   ```json
   {
     "Version": "2012-10-17",
     "Statement": [
       {
         "Sid": "UploadDailyBackupOnly",
         "Effect": "Allow",
         "Action": ["s3:PutObject", "s3:AbortMultipartUpload"],
         "Resource": "arn:aws:s3:::<버킷 이름>/daily/*"
       }
     ]
   }
   ```

4. "Next"를 누르고, "Policy name"에 `upload-daily-only`를 넣은 뒤 "Create policy"를 누릅니다.

| 부분 | 뜻 |
| --- | --- |
| `s3:PutObject` | 파일을 올립니다 |
| `s3:AbortMultipartUpload` | 나눠 올리다가 실패했을 때 올리던 조각을 치웁니다 |
| `Resource`의 `/daily/*` | 이 버킷의 `daily/` 아래에서만 됩니다 |

목록 보기(`s3:ListBucket`), 받기(`s3:GetObject`), 지우기(`s3:DeleteObject`)는 넣지 않습니다. 적지 않은 것은 모두 거절됩니다.

### 접속 키 만들기

키를 만들면 값이 화면에 한 번만 나옵니다. 4번에서 서버에 넣을 때까지 이 화면을 닫지 않습니다.

1. `konglog-backup-upload`의 "Security credentials" 탭에서 "Access keys"의 "Create access key"를 누릅니다.
2. 쓰는 곳을 묻는 화면에서 "Other"를 고르고 "Next"를 누릅니다.
3. 설명 칸에 `konglog server backup`을 넣고 "Create access key"를 누릅니다.
4. "Access key"와 "Secret access key"(“Show”를 눌러야 보입니다) 두 값이 나옵니다. 이 화면을 그대로 둡니다.

- 두 값을 대화, 이슈, 문서에 붙이지 않습니다. 화면에서 서버의 편집기로 바로 옮깁니다.
- ".csv 파일"로 내려받지 않습니다. 받았으면 서버에 넣은 뒤에 지웁니다.
- 값을 잃어버렸으면 이 키를 지우고("Actions" → "Deactivate" → "Delete") 새로 만듭니다.

## 4. 서버에 값을 넣고 한 번 돌려 보기

서버에 접속해서 합니다([2. Lightsail 서버](02-lightsail-server.md)의 "접속").

### 스크립트가 있는지 보기

```bash
ls -l ~/konglog/infra/server/backup.sh
```

`-rwxrwxr-x`처럼 `x`가 들어 있는 줄이 나오면 됩니다.

#### 백업을 처음 넣을 때 (이 변경의 풀 리퀘스트가 합쳐지기 전)

이때는 파일이 없습니다. 스크립트가 아직 `main`에 없고 풀 리퀘스트의 브랜치에만 있기 때문입니다. 서버에서 먼저 돌려 본 뒤에 합치려고, 이때만 서버의 저장소를 브랜치의 커밋으로 맞춥니다. [4. 자동 배포](04-auto-deploy.md)를 처음 넣을 때와 같은 방법입니다.

```bash
cd ~/konglog
git status --short --untracked-files=no
git fetch origin feat/62-db-backup-s3
git checkout --detach FETCH_HEAD
ls -l infra/server/backup.sh
```

- 둘째 줄은 아무것도 나오지 않아야 합니다. 나오면 서버에서 손으로 고친 파일이 있는 것이니, 멈추고 그 파일부터 봅니다.
- 이 브랜치는 `compose.yaml`과 `Caddyfile`을 바꾸지 않습니다. 돌고 있는 컨테이너에는 영향이 없고, 서버의 파일만 늘어납니다.
- 풀 리퀘스트는 "Create a merge commit"으로 합칩니다. 이유는 [4. 자동 배포](04-auto-deploy.md)의 1번에 있습니다.

### 값 넣기

```bash
cd ~/konglog
cp infra/server/backup.env.example infra/server/backup.env
chmod 600 infra/server/backup.env
nano infra/server/backup.env
```

- `chmod 600`은 이 파일을 내 계정만 읽을 수 있게 합니다.
- 편집기에서 세 줄의 `=` 뒤에 값을 넣습니다. 따옴표를 붙이지 않고, `=` 앞뒤에 빈칸을 두지 않습니다.

  | 이름 | 넣을 값 |
  | --- | --- |
  | `BACKUP_BUCKET` | 1번에서 만든 버킷 이름 |
  | `AWS_ACCESS_KEY_ID` | 3번 화면의 "Access key" |
  | `AWS_SECRET_ACCESS_KEY` | 3번 화면의 "Secret access key" |

- `AWS_DEFAULT_REGION=ap-southeast-2`는 그대로 둡니다.
- 저장은 `Ctrl+O`, `Enter`, 나가기는 `Ctrl+X`입니다.
- 이 파일은 저장소에 올라가지 않습니다(`infra/server/.gitignore`). 배포할 때도 지워지지 않습니다.

값이 들어갔는지 봅니다. 값은 화면에 내지 않고, 줄마다 값이 있는지만 봅니다.

```bash
sed -E 's/=.+/=(값 있음)/' infra/server/backup.env | grep -v '^#' | grep .
```

네 줄 모두 `=(값 있음)`으로 끝나면 됩니다.

### 한 번 돌려 보기

올리는 도구의 이미지를 먼저 받습니다. 압축된 크기가 147MB이고, 풀면 디스크를 673MB 씁니다.

```bash
docker pull amazon/aws-cli:2.43.3
~/konglog/infra/server/backup.sh
```

아래처럼 나오면 됩니다. 숫자는 다릅니다.

```
== 1. DB 내보내기

== 2. 내보낸 파일 확인
테이블 4개, 13731바이트.

== 3. S3에 올리기
올렸다: daily/konglog-20261207T092601Z.dump

끝났다(1초 걸렸다).
```

AWS 콘솔의 S3에서 버킷의 `daily/` 폴더를 열어 같은 이름의 파일이 있는지 봅니다.

### 키가 올리기만 되는지 보기

같은 키로 목록 보기를 해 봅니다. 거절되어야 맞습니다.

```bash
docker run --rm --env-file ~/konglog/infra/server/backup.env --entrypoint sh amazon/aws-cli:2.43.3 \
  -c 'aws s3 ls "s3://$BACKUP_BUCKET/daily/"'
```

`An error occurred (AccessDenied) when calling the ListObjectsV2 operation`으로 시작하는 줄이 나오면 맞습니다. 파일 목록이 나오면 3번의 권한이 넓게 들어간 것이니 다시 봅니다.

## 5. 매일 돌게 타이머 등록하기

systemd는 서버에서 프로그램을 켜고 끄는 일을 맡는 기본 프로그램입니다. 정해진 때에 무엇을 돌리는 타이머 기능이 있습니다. 서버에서 합니다.

```bash
sudo systemctl link ~/konglog/infra/server/konglog-backup.service
sudo systemctl enable --now ~/konglog/infra/server/konglog-backup.timer
systemctl list-timers konglog-backup.timer
```

| 명령 | 하는 일 |
| --- | --- |
| `link` | 저장소의 파일을 systemd가 읽는 곳에 연결합니다. 복사하지 않아서, 저장소의 파일이 바뀌면 그대로 따라갑니다 |
| `enable --now` | 타이머를 지금 켜고, 서버를 다시 켠 뒤에도 켜지게 합니다 |
| `list-timers` | 다음에 도는 때를 보여 줍니다 |

`NEXT`에 다음 19:00 UTC가 나오면 됩니다.

타이머가 돌릴 때와 같은 방법으로 한 번 돌려 봅니다. 터미널에서 직접 돌린 것과 달리 systemd가 `ubuntu` 계정으로 돌립니다.

```bash
sudo systemctl start konglog-backup.service
journalctl -u konglog-backup.service -n 20 --no-pager
```

기록의 끝에 `끝났다`가 있고 S3에 파일이 하나 더 생겼으면 됩니다.

- 나중에 저장소의 타이머 파일(`konglog-backup.service`, `konglog-backup.timer`)이 바뀌어 배포됐을 때는 `sudo systemctl daemon-reload`를 한 번 돌려야 새 내용을 읽습니다. 스크립트(`backup.sh`)만 바뀌었을 때는 필요 없습니다.
- 끄려면 `sudo systemctl disable --now konglog-backup.timer`를 돌립니다.

## 6. GitHub가 매일 확인하게 하기

GitHub가 S3를 들여다볼 수 있게, 목록 보기만 되는 사용자와 접속 키를 만들어 GitHub에 넣습니다. 3번에서 서버용으로 한 것과 같은 방법입니다.

### 확인 전용 사용자 만들기

1. IAM의 왼쪽에서 "Users"를 열고 "Create user"를 누릅니다. 한국어 화면에서는 "IAM 사용자"입니다.
2. "User name"에 `konglog-backup-check`를 넣습니다. 이 사용자가 콘솔에 로그인할 수 있게 하는 칸은 켜지 않습니다. "Next"를 누릅니다.
3. 권한을 고르는 화면에서는 아무것도 고르지 않고 "Next"를 누른 뒤 "Create user"를 누릅니다.

3번에서 만든 `konglog-backup-upload`에 권한을 더하지 않고 사용자를 따로 만듭니다. 서버의 키로는 올리기만, GitHub의 키로는 목록 보기만 되게 하기 위해서입니다.

### 목록 보기만 허락하기

1. "Users"에서 `konglog-backup-check`를 눌러 들어갑니다.
2. "Permissions" 탭에서 "Add permissions" → "Create inline policy"를 누릅니다.
3. "JSON"을 고르고, 들어 있는 내용을 지운 뒤 아래를 붙입니다. `<버킷 이름>`을 바꿉니다.

   ```json
   {
     "Version": "2012-10-17",
     "Statement": [
       {
         "Sid": "ListBackupsOnly",
         "Effect": "Allow",
         "Action": "s3:ListBucket",
         "Resource": "arn:aws:s3:::<버킷 이름>"
       }
     ]
   }
   ```

4. "Next"를 누르고, "Policy name"에 `list-backups-only`를 넣은 뒤 "Create policy"를 누릅니다.

- `Resource`가 3번과 다릅니다. 끝에 `/daily/*`를 붙이지 않습니다. 목록 보기는 파일이 아니라 버킷에 주는 권한이기 때문입니다.
- 받기(`s3:GetObject`), 올리기(`s3:PutObject`), 지우기(`s3:DeleteObject`)는 넣지 않습니다.

### 접속 키 만들기

1. `konglog-backup-check`의 "Security credentials" 탭에서 "Access keys"의 "Create access key"를 누릅니다.
2. 쓰는 곳을 묻는 화면에서 "Other"를 고르고 "Next"를 누릅니다.
3. 설명 칸에 `konglog github backup check`를 넣고 "Create access key"를 누릅니다.
4. "Access key"와 "Secret access key" 두 값이 나옵니다. GitHub에 넣을 때까지 이 화면을 닫지 않습니다.

두 값을 대화, 이슈, 문서에 붙이지 않습니다. ".csv 파일"로 내려받지 않습니다.

### GitHub에 값 넣기

내 컴퓨터에서 합니다. 명령을 하나씩 돌리면 값을 묻습니다. 그때 붙여 넣고 Enter를 누릅니다. 붙여 넣은 값은 화면에 보이지 않습니다.

```bash
gh secret set BACKUP_CHECK_ACCESS_KEY_ID --repo yshong1998/KongLog
gh secret set BACKUP_CHECK_SECRET_ACCESS_KEY --repo yshong1998/KongLog
gh secret set BACKUP_BUCKET --repo yshong1998/KongLog
```

| 이름 | 넣을 값 |
| --- | --- |
| `BACKUP_CHECK_ACCESS_KEY_ID` | 위 화면의 "Access key" |
| `BACKUP_CHECK_SECRET_ACCESS_KEY` | 위 화면의 "Secret access key" |
| `BACKUP_BUCKET` | 버킷 이름 |

- 화면에서 넣을 수도 있습니다. 저장소의 "Settings" → "Secrets and variables" → "Actions" → "New repository secret"입니다.
- 서버의 `backup.env`에 넣은 키(3번)를 여기에 넣지 않습니다. 그 키로는 목록을 볼 수 없어서 확인이 실패합니다.
- 들어갔는지는 `gh secret list --repo yshong1998/KongLog`로 봅니다. 이름만 나옵니다. 세 개가 다 있으면 AWS의 키 화면을 닫습니다.
- 배포 전용 키와 달리 Environment에 넣지 않았습니다. Environment를 쓰는 작업은 돌 때마다 배포 기록이 하나씩 남는데, 이 확인은 매일 돕니다. 이 키로는 파일 목록만 볼 수 있어서 저장소의 secret으로 두었습니다.

### 실패 메일이 오게 되어 있는지 보기

GitHub의 알림 설정에 달려 있습니다. https://github.com/settings/notifications 의 "System" 아래 "Actions"를 봅니다.

- "Email"이 켜져 있어야 메일이 옵니다.
- "Only notify for failed workflows"를 켜 두면 실패했을 때만 옵니다.

정해진 때에 도는 워크플로의 알림은 그 워크플로 파일의 시각(`cron`) 줄을 마지막으로 고친 사람에게 갑니다(GitHub 문서).

### 돌려 보기

풀 리퀘스트가 합쳐진 뒤에 할 수 있습니다. 워크플로 파일이 `main`에 있어야 돌릴 수 있기 때문입니다.

1. 저장소의 "Actions"에서 왼쪽의 `Backup check`를 고릅니다.
2. "Run workflow"를 누르고 `main`인 채로 "Run workflow"를 누릅니다.
3. 실행을 열어 "가장 새 백업 보기" 단계에 `백업이 제때 올라와 있다`가 나오면 됩니다.

메일이 실제로 오는지 보려면 한 번 일부러 실패시켜 봅니다. `gh secret set BACKUP_BUCKET`에 없는 이름을 넣고 돌린 뒤, 메일을 확인하고 맞는 이름으로 되돌립니다.

### 키 없이 들어가는 방법(OIDC)을 쓰지 않은 이유

처음에는 GitHub에 키를 두지 않으려 했습니다. GitHub가 "이 저장소의 `main`에서 돈 작업"이라는 증명을 내주면 AWS가 그것을 보고 잠깐 쓸 권한을 주는 방법(OIDC)입니다. 2026-12-08에 해 보니 이 계정에서는 쓸 수 없었습니다.

- 이 방법은 IAM의 "Identity providers"에 GitHub를 등록해야 합니다. 이 계정의 IAM 왼쪽 메뉴에는 "역할", "정책", "IAM 사용자", "루트 액세스 관리" 네 가지만 있고 그 메뉴가 없었습니다.
- 그 메뉴를 찾아 열려고 하니 "고급 기능 활성화"가 필요하다고 나왔습니다.
- 고급 기능은 계정을 유료 플랜으로 올린 뒤에만 켤 수 있습니다. 올리는 것과 켜는 것 모두 되돌릴 수 없고, 켜면 걸어 둔 지출 한도가 사라져 다시 만들 수 없습니다(AWS 문서). 무료 플랜을 고른 이유가 예상하지 못한 요금을 막는 것이어서([1. AWS 계정과 도메인](01-aws-account-and-domain.md)) 하지 않았습니다.
- "Identity providers"가 고급 기능에 묶여 있다는 것은 콘솔의 안내로만 확인했습니다. AWS 문서에서는 찾지 못했습니다.

나중에 유료 플랜으로 바꾸고 고급 기능을 켜게 되면 그때 OIDC로 옮기고 이 키를 지울 수 있습니다.

## 7. 복구 연습

백업은 그 파일로 되살려 봐야 되는 것을 압니다. 운영 중인 DB를 건드리지 않게 내 컴퓨터에서 합니다. 백업 파일로 빈 DB를 하나 되살리고, 테이블마다 줄 수가 서버와 같은지 봅니다.

백업 파일에는 블로그의 모든 내용이 들어 있습니다. 저장소 폴더가 아닌 곳에 받고, 끝나면 지웁니다.

### 견줄 값을 서버에서 뽑기

서버에서 백업을 손으로 한 번 돌리고, 이어서 바로 줄 수를 셉니다. 사이에 글이 바뀌지 않게 하기 위해서입니다.

```bash
~/konglog/infra/server/backup.sh
cd ~/konglog
docker compose -f infra/server/compose.yaml exec -T db sh -c 'psql --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" --no-align --tuples-only' < infra/server/table-counts.sql
```

`테이블 이름|줄 수`가 한 줄씩 나오고 바로 끝납니다. 적어 둡니다. `올렸다:` 뒤의 파일 이름도 적어 둡니다.

- 셋째 줄은 길어도 한 줄입니다. 전에는 줄 끝에 `\`를 두어 세 줄로 나눠 적었는데, 한 줄로 이어 붙이다 `\`가 남으면 아무 응답 없이 멈춰 있었습니다(2026-12-09). 이유는 "걸리는 곳"에 있습니다.
- 글이 하나도 없는 DB에서는 `post|0`처럼 0이 나옵니다. 줄이 없는 테이블도 이름은 나옵니다.
- 테이블은 기능이 늘면서 바뀝니다. 몇 개가 나오는지가 아니라, 되살린 DB에서 나온 것과 똑같은지를 봅니다.

### 백업 파일 받기

AWS 콘솔의 S3에서 버킷의 `daily/` 폴더를 열고, 방금 적은 이름의 파일을 고른 뒤 "Download"를 누릅니다. 브라우저가 기본으로 받는 다운로드 폴더에 그대로 두면 됩니다. 저장소 폴더 밖이기만 하면 됩니다.

### 내 컴퓨터에서 되살리기

Docker Desktop이 켜져 있어야 합니다. PowerShell을 열고 저장소 폴더에서 돌립니다. `<파일 이름>`은 받은 파일의 이름으로 바꿉니다.

```powershell
docker run -d --name konglog-restore-check -e POSTGRES_USER=restore -e POSTGRES_PASSWORD=restore-check -e POSTGRES_DB=konglog postgres:18
docker cp "$HOME\Downloads\<파일 이름>" konglog-restore-check:/tmp/backup.dump
docker exec konglog-restore-check pg_restore --username restore --dbname konglog --no-owner --exit-on-error /tmp/backup.dump
docker cp infra/server/table-counts.sql konglog-restore-check:/tmp/table-counts.sql
docker exec konglog-restore-check psql --username restore --dbname konglog --no-align --tuples-only --file /tmp/table-counts.sql
```

| 줄 | 하는 일 |
| --- | --- |
| 1 | 연습용 빈 DB를 띄웁니다. 서버와 같은 PostgreSQL 18입니다. 계정과 비밀번호는 이 연습에만 쓰는 값입니다 |
| 2 | 받은 파일을 그 컨테이너 안에 넣습니다 |
| 3 | 파일로 DB를 되살립니다. 아무것도 나오지 않으면 된 것입니다 |
| 4, 5 | 서버에서 돌린 것과 같은 방법으로 줄 수를 셉니다 |

- 첫 줄을 돌린 뒤 몇 초 기다렸다가 셋째 줄을 돌립니다. DB가 뜨기 전이면 `connection ... failed`가 나옵니다. 그러면 다시 돌립니다.
- 둘째 줄에는 파일이 있는 폴더까지 적습니다. `$HOME\Downloads`는 내 계정의 다운로드 폴더입니다. 다른 곳에 받았으면 그 경로를 적습니다. 파일 이름만 적으면 지금 있는 폴더에서 찾다가 실패합니다("걸리는 곳").
- Git Bash에서는 돌리지 않습니다. Git Bash는 `/tmp/backup.dump`처럼 `/`로 시작하는 값을 윈도우 경로(`C:/Users/.../Temp/backup.dump`)로 바꿔서 넘깁니다. 그러면 셋째 줄과 다섯째 줄이 컨테이너 안의 파일을 찾지 못합니다. 값이 바뀌는 것은 2026-12-09에 `docker run --rm postgres:18 echo /tmp/backup.dump`로 확인했습니다.
- 다섯째 줄에서 아무것도 나오지 않으면 되살아난 것이 없는 것입니다. 빈 DB에는 테이블이 없어서 한 줄도 나오지 않습니다. 둘째 줄과 셋째 줄이 실패하지 않았는지 봅니다.
- `--no-owner`: 서버의 DB 계정이 이 연습용 DB에는 없어서, 테이블의 주인을 연습용 계정으로 합니다.
- `--exit-on-error`: 하나라도 실패하면 멈춥니다. 반쯤 되살아난 것을 된 것으로 보지 않기 위해서입니다.

마지막 줄의 결과가 서버에서 적어 둔 것과 한 줄도 다르지 않으면 복구가 된 것입니다.

### 치우기

```powershell
docker rm -f konglog-restore-check
Remove-Item "$HOME\Downloads\<파일 이름>"
```

둘째 줄은 받은 백업 파일을 지웁니다. 휴지통을 거치지 않고 바로 지워집니다.

## 걸리는 곳

`backup.sh`의 "3. S3에 올리기"에서 나오는 메시지별로 볼 곳입니다.

| 메시지 | 볼 곳 |
| --- | --- |
| `AccessDenied` ... `PutObject` | 3번의 권한에서 `Resource`의 버킷 이름과 `/daily/*`가 맞는지, `backup.env`의 `BACKUP_BUCKET`이 같은 이름인지 봅니다 |
| `InvalidAccessKeyId`, `SignatureDoesNotMatch` | `backup.env`의 키 두 값이 잘못 들어갔습니다. 앞뒤 빈칸이나 따옴표가 붙지 않았는지 봅니다. 모르겠으면 3번에서 키를 새로 만듭니다 |
| `NoSuchBucket` | `BACKUP_BUCKET`의 이름이 틀렸습니다 |
| `Unable to locate credentials` | `backup.env`에 키 두 줄이 비어 있습니다 |
| `Could not connect to the endpoint URL`, 시간 초과 | 서버에서 밖으로 나가는 네트워크를 봅니다. `AWS_DEFAULT_REGION`이 `ap-southeast-2`인지도 봅니다 |

`Backup check`의 "가장 새 백업 보기"에서 나오는 메시지입니다. `NoSuchBucket`은 2026-12-09에 일부러 실패시켜 겪은 것이고, 나머지는 겪어 보고 적은 것이 아니라서 글자가 조금 다를 수 있습니다. AWS의 메시지가 나온 뒤에는 이어서 `백업이 하나도 없다`도 함께 나옵니다. AWS의 메시지를 먼저 봅니다.

| 메시지 | 볼 곳 |
| --- | --- |
| `저장소의 Secrets에 값이 없다` | 6번의 "GitHub에 값 넣기"에서 세 개가 다 들어갔는지 `gh secret list`로 봅니다 |
| `InvalidAccessKeyId`, `SignatureDoesNotMatch` | 키 두 값이 잘못 들어갔습니다. 6번에서 키를 새로 만들어 다시 넣습니다 |
| `AccessDenied` ... `ListObjectsV2` | 6번의 "목록 보기만 허락하기"에서 버킷 이름을 봅니다. 서버용 키(3번)를 넣었을 때도 이렇게 나옵니다 |
| `aws: [ERROR]: An error occurred (NoSuchBucket) when calling the ListObjectsV2 operation: The specified bucket does not exist` | `BACKUP_BUCKET`의 이름이 틀렸습니다. `gh secret set BACKUP_BUCKET`으로 다시 넣습니다 |

AWS 콘솔에서 권한을 만들 때 나오는 메시지입니다.

| 메시지 | 볼 곳 |
| --- | --- |
| `The specified value for policyDocument is invalid. It must contain only printable ASCII characters.` | 붙여 넣은 JSON에 한글이 남아 있습니다. `<버킷 이름>`을 바꾸지 않았는지 봅니다. 3번에서 겪었습니다(2026-12-08) |

7번의 복구 연습에서 겪은 것입니다(2026-12-09).

| 나온 것 | 볼 곳 |
| --- | --- |
| 서버에서 줄 수를 세는 명령이 아무 응답 없이 멈춰 있다 | 명령에 `\<`가 들어갔는지 봅니다. 여러 줄로 적힌 명령을 한 줄로 이어 붙이면 줄 끝의 `\`가 남습니다. 터미널은 `\<`를 "파일을 넣어 주는 기호"가 아니라 글자 `<`로 읽어서, SQL 파일이 전달되지 않고 `psql`이 키보드 입력을 기다립니다. `Ctrl+C`로 끊고 `\` 없이 다시 돌립니다. 조회만 하는 명령이라 끊어도 바뀌는 것이 없습니다 |
| `GetFileAttributesEx <지금 폴더>\<파일 이름>: The system cannot find the file specified.` | `docker cp`에 파일 이름만 적었습니다. 받은 폴더까지 적습니다 |
| `pg_restore: error: could not open input file "/tmp/backup.dump": No such file or directory` | 앞의 `docker cp`가 실패해서 컨테이너 안에 파일이 없습니다. `docker cp`부터 다시 합니다. 컨테이너는 다시 만들지 않아도 됩니다 |

## 키를 바꾸거나 없앨 때

서버의 키(올리기 전용)입니다.

1. IAM의 `konglog-backup-upload` → "Security credentials"에서 새 키를 만듭니다(3번).
2. 서버의 `backup.env`에 새 값을 넣고 `backup.sh`를 한 번 돌려 봅니다.
3. 옛 키를 "Deactivate"한 뒤 "Delete"합니다.

GitHub의 키(목록 보기 전용)입니다.

1. IAM의 `konglog-backup-check` → "Security credentials"에서 새 키를 만듭니다(6번).
2. `gh secret set`으로 `BACKUP_CHECK_ACCESS_KEY_ID`와 `BACKUP_CHECK_SECRET_ACCESS_KEY`를 다시 넣고, "Actions"의 `Backup check`를 "Run workflow"로 한 번 돌려 봅니다.
3. 옛 키를 "Deactivate"한 뒤 "Delete"합니다.

## 한 기록

2026-12-07에 순서를 적었습니다. 이때까지 AWS와 서버에서는 아무것도 하지 않았습니다.

- 내 컴퓨터 안에 서버와 같은 버전(Docker 29.10.1, Compose v5.8.0)으로 시험 환경을 만들어 `backup.sh`를 돌렸습니다. S3 자리에는 S3를 흉내 내는 프로그램(moto 5.2.6)을 두었습니다. 4번의 "한 번 돌려 보기"와 7번의 명령을 그대로 해 봤습니다.
- 5번의 `link`, `enable --now`, `list-timers`, `start`는 Ubuntu 24.04 컨테이너(systemd 255)에서 해 봤습니다. 이때 `backup.sh` 자리에는 한 줄만 찍는 가짜 스크립트를 두었습니다.
- 1, 2, 3, 6번의 콘솔 순서는 AWS와 GitHub의 문서를 보고 적었고, 해 보지 않았습니다. 흉내 내는 프로그램은 권한을 검사하지 않아서, 4번의 "키가 올리기만 되는지 보기"도 AWS에서 해 봐야 압니다.

2026-12-08에 6번을 바꿨습니다. GitHub가 키 없이 들어가는 방법(OIDC)에서 목록 보기 전용 접속 키로 바꿨습니다. 이유는 6번의 "키 없이 들어가는 방법(OIDC)을 쓰지 않은 이유"에 있습니다.

- 바꾼 워크플로는 `main`에 합쳐져야 돌릴 수 있어서 아직 돌려 보지 못했습니다. 6번의 새 콘솔 순서는 3번에서 실제로 해 본 것과 같은 화면입니다.
- 실제로 한 날짜와 결과(파일 크기, 걸린 시간, 복구 연습)는 백업이 이틀 치 쌓인 뒤에 여기에 적습니다.

2026-12-08에 진짜 AWS, 서버, GitHub에서 1번부터 6번까지 했습니다. 풀 리퀘스트 #76이 합쳐지기 전입니다. 콘솔과 서버에서 한 일은 한 사람이 하고 결과를 알려 준 것입니다.

- 화면과 순서가 문서와 다른 곳은 없었다고 들었습니다(2026-12-09에 물어봄). 겪은 것은 3번의 `policyDocument is invalid`("걸리는 곳")와 6번의 OIDC 두 가지이고, 둘 다 그날 문서에 반영했습니다.
- 4번: 손으로 돌린 백업이 `konglog-20261208T085203Z.dump`로 올라갔습니다.
- 5번: `systemctl start`로 돌린 백업이 `konglog-20261208T085656Z.dump`로 올라갔습니다. 서버의 기록에 `테이블 4개, 8820바이트`, `끝났다(2초 걸렸다)`가 남았습니다.
- 6번: 풀 리퀘스트 #76이 합쳐진 직후(09:19 UTC)에 `Backup check`를 "Run workflow"로 돌렸고 09:20 UTC에 통과했습니다.
- 4번의 "키가 올리기만 되는지 보기": 올리기 전용 키로 목록 보기를 하니 `AccessDenied`가 나왔다고 들었습니다(2026-12-09에 물어봄). 출력 원문은 받아 적지 못했습니다.
- 6번의 "일부러 실패시켜 메일 받기"는 이날 하지 않았습니다.

2026-12-09에 타이머가 스스로 돈 것을 확인했습니다. 서버의 `systemctl list-timers`와 `journalctl`, AWS 콘솔의 파일 목록을 받아 본 것입니다.

- 타이머는 2026-12-08 19:00:05 UTC(한국 시각 12월 9일 새벽 4시)에 처음 돌았습니다. `테이블 4개, 8820바이트`, 2초 걸렸고 `konglog-20261208T190005Z.dump`가 올라갔습니다. 다음에 도는 때(`NEXT`)는 2026-12-09 19:00:00 UTC로 나왔습니다.
- 이때 버킷의 `daily/`에 있던 파일입니다. 크기는 콘솔에 모두 8.6KB로 나왔습니다.

  | 파일 | 올라온 때 (한국 시각) | 누가 돌렸나 |
  | --- | --- | --- |
  | `konglog-20261208T085203Z.dump` | 12월 8일 17:52 | 4번에서 손으로 |
  | `konglog-20261208T085656Z.dump` | 12월 8일 17:56 | 5번에서 `systemctl start`로 |
  | `konglog-20261208T190005Z.dump` | 12월 9일 04:00 | 타이머 |
  | `konglog-20261209T005704Z.dump` | 12월 9일 09:57 | 복구 연습을 하며 손으로 |
  | `konglog-20261209T005738Z.dump` | 12월 9일 09:57 | 복구 연습을 하며 손으로 |

- 날짜가 다른 파일이 이틀 치 있습니다. 다만 이날까지 타이머가 스스로 올린 것은 하나입니다.
- `Backup check`가 정해진 때에 스스로 돈 것을 확인했습니다. 다만 예정보다 8시간 24분 늦게 돌았습니다.
  - 첫 예정이 2026-12-08 21:17 UTC였는데, 2026-12-09 01:14 UTC에 봤을 때 실행 기록에는 전날 손으로 돌린 것 하나뿐이었습니다. 워크플로의 상태는 `active`였습니다.
  - 예약 실행(실행 기록에 `schedule`로 나오는 것)은 2026-12-09 05:41:27 UTC(한국 시각 14:41)에 처음 돌았고 6초 만에 통과했습니다. `가장 새 백업: daily/konglog-20261209T005738Z.dump`, `크기: 8820바이트, 올라온 때: 2026-12-09T00:57:41+00:00 (4시간 전)`, `백업이 제때 올라와 있다.`가 나왔습니다.
  - 늦은 이유는 확인하지 못했습니다. 그 뒤의 실행은 아래 2026-12-16의 기록에 있습니다.
  - 이 실행이 본 가장 새 백업은 타이머가 올린 것이 아니라 복구 연습을 하며 손으로 올린 것입니다.
  - 늦게 돌아도 백업이 제대로 올라와 있으면 통과합니다. 기준이 25시간이고, 그 안에 다음 날의 백업이 올라오기 때문입니다. 백업이 빠진 날에는 그만큼 늦게 알게 되고, 아주 늦으면 모르고 지나갈 수도 있습니다(아래 2026-12-16의 기록). 계산으로 본 것이고 겪어 본 것은 아닙니다.
- 실패 메일이 오는 것을 확인했습니다. 6번의 방법대로 `BACKUP_BUCKET`에 없는 이름을 넣고 `Backup check`를 손으로 돌렸습니다(01:40 UTC). 7초 만에 실패했고 기록에 아래 두 줄이 남았습니다. 메일이 왔다고 들었습니다. 맞는 이름으로 되돌린 뒤 다시 돌린 것(01:42 UTC)은 통과했고 `가장 새 백업: daily/konglog-20261209T005738Z.dump`, `크기: 8820바이트`, `백업이 제때 올라와 있다.`가 나왔습니다.

  ```
  aws: [ERROR]: An error occurred (NoSuchBucket) when calling the ListObjectsV2 operation: The specified bucket does not exist
  ##[error]버킷의 daily/ 아래에 백업이 하나도 없다.
  ```

- 이 메일은 손으로 돌린 실행이 실패해서 온 것입니다. 정해진 때에 돈 실행이 실패했을 때의 메일은 아직 받아 보지 못했습니다.
- AWS 결제 화면의 이번 달 금액은 0달러로 나왔습니다.
- 30일 뒤에 지우는 규칙이 실제로 지우는지는 2027-01-07 뒤에야 볼 수 있습니다.

2026-12-09에 7번의 복구 연습을 진짜 백업 파일로 했습니다. 서버와 내 컴퓨터에서 한 사람이 명령을 돌리고 출력을 알려 준 것입니다.

- 서버에서 뽑은 값입니다. 서버 DB에는 아직 글이 없습니다. 글을 쓰는 기능이 없는 때라서입니다.

  ```
  flyway_schema_history|2
  post|0
  post_tag|0
  tag|0
  ```

- S3에서 `konglog-20261209T005738Z.dump`를 받아 내 컴퓨터의 빈 PostgreSQL 18에 되살렸습니다. `docker cp`는 8.82kB를 넣었다고 했고, `pg_restore`는 아무것도 내지 않고 끝났습니다. 줄 수는 위의 네 줄과 똑같이 나왔습니다.
- 되살리기 전의 빈 DB에서는 같은 명령이 한 줄도 내지 않았습니다. 그래서 네 줄은 백업 파일에서 온 것입니다.
- 이 연습이 보여 준 것은 테이블 네 개와 Flyway의 기록 두 줄이 돌아온다는 것까지입니다. 글이 0개여서, 글의 내용이 그대로 돌아오는지는 진짜 백업 파일로 확인하지 못했습니다. 글이 있는 DB는 2026-12-07에 시험 환경에서 테스트용 글 26개로 해 본 것이 전부입니다.
- 걸린 시간은 재지 못했습니다. 파일을 받아서 줄 수가 나오기까지 5분을 넘지 않았다는 것이 한 사람의 기억입니다. 아래 두 곳에서 막혀 다시 돌린 시간은 뺀 것입니다.
- 막힌 곳은 두 군데였고 둘 다 문서를 고쳤습니다. 서버의 줄 수 세는 명령을 한 줄로 이어 붙였더니 `\<`가 남아 응답 없이 멈췄고, `docker cp`에 파일 이름만 적어 파일을 찾지 못했습니다. 메시지는 "걸리는 곳"에 있습니다.

2026-12-16에 그 뒤의 백업을 서버의 기록에서 봤습니다. 서버에서 한 사람이 `systemctl list-timers`와 `journalctl`을 돌리고 출력을 알려 준 것입니다. 시각은 모두 UTC입니다.

| 올린 파일 | 테이블 | 크기 | 걸린 시간 |
| --- | --- | --- | --- |
| `konglog-20261208T190005Z.dump` | 4개 | 8,820바이트 | 2초 |
| `konglog-20261209T190005Z.dump` | 7개 | 16,177바이트 | 4초 |
| `konglog-20261210T190000Z.dump` | 7개 | 16,177바이트 | 4초 |
| `konglog-20261211T190005Z.dump` | 7개 | 16,438바이트 | 4초 |
| `konglog-20261212T190002Z.dump` | 7개 | 17,160바이트 | 4초 |
| `konglog-20261213T190005Z.dump` | 7개 | 17,160바이트 | 3초 |
| `konglog-20261214T190005Z.dump` | 7개 | 17,282바이트 | 3초 |
| `konglog-20261215T190005Z.dump` | 7개 | 17,282바이트 | 3초 |

- 타이머는 여덟 번 모두 19:00에 돌았고, 하루도 빠지지 않았습니다. 다음에 도는 때(`NEXT`)는 12-16 19:00:00으로 나왔습니다.
- 테이블이 4개에서 7개로 는 것은 그 사이 배포에서 회원과 세션 테이블이 생겼기 때문입니다.

같은 날 `Backup check`를 GitHub Actions의 실행 기록에서 봤습니다. 예약 실행은 첫 실행까지 일곱 번 돌았고 모두 통과했습니다. 시각은 모두 UTC입니다. 손으로 올린 첫 줄을 빼고, 파일 이름과 크기가 서버의 기록과 같습니다.

| 예정 | 실제로 돈 때 | 늦은 시간 | 그때 가장 새 백업 | 크기 |
| --- | --- | --- | --- | --- |
| 12-08 21:17 | 12-09 05:41 | 8시간 24분 | `konglog-20261209T005738Z.dump` (손으로 올린 것) | 8,820바이트 |
| 12-09 21:17 | 12-10 09:33 | 12시간 16분 | `konglog-20261209T190005Z.dump` | 16,177바이트 |
| 12-10 21:17 | 12-11 10:54 | 13시간 37분 | `konglog-20261210T190000Z.dump` | 16,177바이트 |
| 12-11 21:17 | 12-12 11:02 | 13시간 45분 | `konglog-20261211T190005Z.dump` | 16,438바이트 |
| 12-12 21:17 | 12-13 09:06 | 11시간 49분 | `konglog-20261212T190002Z.dump` | 17,160바이트 |
| 12-13 21:17 | 12-14 09:30 | 12시간 13분 | `konglog-20261213T190005Z.dump` | 17,160바이트 |
| 12-14 21:17 | 12-15 15:25 | 18시간 8분 | `konglog-20261214T190005Z.dump` | 17,282바이트 |

- 12-15 21:17에 예정된 실행은 12-16 02:00까지 아직 돌지 않았습니다.
- `Backup check`는 제때 돌지 않는 것으로 봐야 합니다. 일곱 번 모두 8시간 넘게 늦었고, 늦은 이유는 확인하지 못했습니다.
- 예정보다 21시간 43분 넘게 늦으면 백업이 하루 빠진 것을 모르고 지나갈 수 있습니다. 확인은 가장 새 파일 하나만 보는데, 그때는 다음 날 19:00 UTC의 백업이 이미 올라와 있기 때문입니다. 계산으로 본 것이고 겪어 본 것은 아닙니다. 가장 늦었던 18시간 8분에서는 3시간 35분이 남아 있었습니다.

## 참고한 문서

2026-12-07에 확인했습니다. 고급 기능과 유료 플랜의 두 문서는 2026-12-08에 확인했습니다.

- [S3 버킷 만들기](https://docs.aws.amazon.com/AmazonS3/latest/userguide/creating-bucket.html)
- [S3 수명 주기 규칙 걸기](https://docs.aws.amazon.com/AmazonS3/latest/userguide/how-to-set-lifecycle-configuration-intro.html)
- [IAM 사용자의 접속 키 관리](https://docs.aws.amazon.com/IAM/latest/UserGuide/access-keys-admin-managed.html)
- [AWS 고급 기능 켜기](https://docs.aws.amazon.com/accounts/latest/reference/activate-advanced-features.html)
- [AWS 계정을 유료 플랜으로 올리기](https://docs.aws.amazon.com/accounts/latest/reference/upgrade-account.html)
- [정해진 때에 도는 워크플로](https://docs.github.com/en/actions/reference/workflows-and-actions/events-that-trigger-workflows)
- [GitHub Actions 알림 설정](https://docs.github.com/en/subscriptions-and-notifications/how-tos/managing-github-actions-notifications)
- [AWS 요금표(S3, 시드니)](https://pricing.us-east-1.amazonaws.com/offers/v1.0/aws/AmazonS3/current/ap-southeast-2/index.json)
