# 7. 초안 API 토큰

초안 API(`/api/drafts`)는 개발 작업을 하던 AI가 글을 초안으로 올리는 API입니다. 로그인 대신 토큰(아는 쪽만 부를 수 있게 하는 긴 무작위 글자) 하나로 인증합니다. 토큰을 만들어 서버와 내 컴퓨터에 두는 순서입니다.

| 두는 곳 | 쓰임 |
| --- | --- |
| 서버의 `~/konglog/infra/server/.env` | 백엔드가 요청에 담긴 토큰과 견줍니다 |
| 내 컴퓨터의 `~/.konglog/draft-api-token` | AI가 요청의 헤더(`Authorization: Bearer <토큰>`)에 넣습니다 |

- 둘이 같으면 처리하고, 다르거나 없으면 401입니다.
- 토큰으로는 초안을 만들고, 읽고, 고치는 것만 됩니다. 게시와 삭제는 할 수 없습니다.
- AI는 서버에 접속하지 않습니다. 내 컴퓨터에서 `https://konglog.my/api/drafts`로 요청을 보냅니다. SSH는 토큰을 한 번 가져올 때만 씁니다.
- 토큰이 없어도 서버는 뜹니다. 초안 API만 모든 요청을 401로 거절합니다.
- 토큰은 32자 이상이어야 합니다. 짧으면 백엔드가 쓰지 않습니다. 아래 명령은 64자를 만듭니다.

토큰 값과 `.env`의 내용을 대화, 이슈, 문서에 붙이지 않습니다. 아래 명령은 값을 화면에 내지 않고, 명령 기록에도 남기지 않습니다.

## 1. 서버에서 만들어 넣기

서버에 접속해서 합니다([2. Lightsail 서버](02-lightsail-server.md)의 "접속"). **돌릴 때마다 토큰이 새로 바뀝니다.** 이미 쓰고 있으면 아래 "토큰을 바꿀 때"를 봅니다.

```bash
cd ~/konglog
sed -i '/^DRAFT_API_TOKEN=/d' infra/server/.env
printf '\nDRAFT_API_TOKEN=%s\n' "$(openssl rand -hex 32)" >> infra/server/.env
grep -cE '^DRAFT_API_TOKEN=[0-9a-f]{64}$' infra/server/.env
```

| 줄 | 하는 일 |
| --- | --- |
| 2 | 전에 넣은 줄이나 빈 줄(`DRAFT_API_TOKEN=`)이 있으면 지웁니다 |
| 3 | 토큰을 만들어 파일 끝에 덧붙입니다. **`>>`는 꼭 두 개입니다.** 하나만 쓰면 DB 비밀번호까지 `.env`의 다른 값이 모두 지워집니다 |
| 4 | 들어간 줄의 수를 셉니다. `1`이 나오면 됩니다 |

## 2. 백엔드에 적용하기

`.env`에 넣는 것만으로는 적용되지 않습니다. 환경 변수는 컨테이너를 만들 때 들어가기 때문입니다.

- 이 변수를 처음 넣을 때(이슈 #104): 풀 리퀘스트를 합치면 배포가 백엔드를 다시 만들면서 적용됩니다. 따로 할 일이 없습니다.
- 그 뒤에 넣거나 바꿀 때: 서버에서 아래를 돌립니다. 백엔드만 다시 만들어지고, 뜨는 동안(30초쯤) API가 답하지 않습니다.

```bash
cd ~/konglog
docker compose -f infra/server/compose.yaml up -d backend
```

## 3. 내 컴퓨터로 가져오기

초안을 올릴 컴퓨터마다 한 번씩 합니다. 그 컴퓨터에서 서버에 SSH로 접속할 수 있어야 합니다. 키 파일이 없으면 [2. Lightsail 서버](02-lightsail-server.md)의 "다른 컴퓨터에서도 접속하게 키 더하기"를 먼저 합니다.

저장소 밖에 둡니다. 저장소 안에 두면 실수로 커밋할 수 있습니다. 메신저, 메일, 클라우드 폴더로 옮기지 않고 서버에서 바로 가져옵니다.

### 윈도우 (PowerShell)

창 하나에서 한 줄씩 돌립니다. `<비밀 키 파일>`과 `<고정 IP>`를 바꿉니다.

```powershell
$t = ssh -i "<비밀 키 파일>" ubuntu@<고정 IP> "sed -n 's/^DRAFT_API_TOKEN=//p' ~/konglog/infra/server/.env"
New-Item -ItemType Directory -Force "$HOME\.konglog" | Out-Null
$f = "$HOME\.konglog\draft-api-token"
[IO.File]::WriteAllText($f, $t)
icacls $f /inheritance:r /grant:r "${env:USERNAME}:F"
(Get-Content $f) -match '^[0-9a-f]{64}$'
Remove-Variable t
```

| 줄 | 하는 일 |
| --- | --- |
| 1 | 서버에서 토큰을 읽어 변수에 담습니다. 화면에는 나오지 않습니다 |
| 2~4 | 폴더를 만들고 파일로 저장합니다. 폴더가 없으면 저장이 실패합니다 |
| 5 | 이 파일을 내 계정만 읽게 합니다. 사용자 폴더를 읽을 수 있는 다른 계정이 있을 수 있습니다 |
| 6 | 저장됐는지 봅니다. `True`가 나오면 됩니다 |
| 7 | 창에 남은 값을 지웁니다 |

### 맥 (터미널)

```bash
mkdir -p ~/.konglog && chmod 700 ~/.konglog
(umask 077; ssh -i <비밀 키 파일> ubuntu@<고정 IP> "sed -n 's/^DRAFT_API_TOKEN=//p' ~/konglog/infra/server/.env" > ~/.konglog/draft-api-token)
grep -cE '^[0-9a-f]{64}$' ~/.konglog/draft-api-token
```

셋째 줄에서 `1`이 나오면 됩니다. `umask 077`은 이 파일을 내 계정만 읽게 합니다.

## 4. 확인

내 컴퓨터에서 합니다. 토큰은 파일에서 읽으므로 명령 기록에 남지 않습니다.

PowerShell입니다. 그냥 `curl`이 아니라 `curl.exe`입니다. 윈도우의 PowerShell에서 `curl`은 다른 명령의 별명입니다.

```powershell
curl.exe -s -o NUL -w "%{http_code}\n" -H "Authorization: Bearer $(Get-Content $HOME\.konglog\draft-api-token)" https://konglog.my/api/drafts
curl.exe -s -o NUL -w "%{http_code}\n" https://konglog.my/api/drafts
curl.exe -s -o NUL -w "%{http_code}\n" https://konglog.my/api/docs
curl.exe -s -o NUL -w "%{http_code}\n" https://konglog.my/api/docs/ui
```

맥이나 Git Bash입니다.

```bash
curl -s -o /dev/null -w "%{http_code}\n" -H "Authorization: Bearer $(cat ~/.konglog/draft-api-token)" https://konglog.my/api/drafts
curl -s -o /dev/null -w "%{http_code}\n" https://konglog.my/api/drafts
curl -s -o /dev/null -w "%{http_code}\n" https://konglog.my/api/docs
curl -s -o /dev/null -w "%{http_code}\n" https://konglog.my/api/docs/ui
```

차례로 `200`, `401`, `200`, `404`가 나와야 합니다. 초안 API의 문서(`/api/docs`)는 누구나 볼 수 있게 열어 두고, 그것을 브라우저로 보는 화면(`/api/docs/ui`)은 꺼 두기로 했습니다.

이어서 서버의 로그에 토큰이 남지 않았는지 봅니다. 서버에서 돌립니다.

```bash
cd ~/konglog
docker compose -f infra/server/compose.yaml logs caddy backend 2>&1 | grep -cF "$(sed -n 's/^DRAFT_API_TOKEN=//p' infra/server/.env)"
```

토큰이 들어 있는 줄의 수입니다. `0`이 나와야 합니다.

- Caddy는 요청의 헤더를 백엔드로 그대로 넘깁니다. 접속 기록은 켜 두지 않았습니다.
- 백엔드가 꺼져 있을 때처럼 오류가 나면 Caddy가 요청의 헤더까지 로그에 적습니다. 이때도 토큰 자리는 `"Authorization":["REDACTED"]`로 가려집니다. Caddyfile에 `log_credentials`를 넣으면 가리지 않으므로 넣지 않습니다.

## 걸리는 곳

| 나온 것 | 볼 곳 |
| --- | --- |
| 토큰을 넣어도 401 | 백엔드의 로그에 `초안 API 토큰(DRAFT_API_TOKEN)이 없다` 또는 `32자보다 짧아서 쓰지 않는다`가 있는지 봅니다. 있으면 1번과 2번을 다시 합니다. 없으면 내 컴퓨터의 토큰이 옛것입니다. 3번을 다시 합니다 |
| `DirectoryNotFoundException`, `경로의 일부를 찾을 수 없습니다` | `.konglog` 폴더를 만들지 않았습니다. 3번의 둘째 줄부터 다시 합니다 |

백엔드의 로그는 서버에서 이렇게 봅니다.

```bash
docker compose -f infra/server/compose.yaml logs backend | grep DRAFT_API_TOKEN
```

## 토큰을 바꿀 때

토큰이 샜거나, 토큰이 든 컴퓨터를 잃어버렸을 때 합니다. 1번, 2번(서버에서 돌리는 명령), 3번, 4번을 차례로 합니다.

- 2번을 하는 순간부터 예전 토큰은 쓸 수 없습니다.
- 3번은 쓰는 컴퓨터마다 다시 합니다.
- 이미 올린 초안은 그대로 있습니다.

서버를 처음부터 다시 만들었을 때도 같습니다. 토큰은 DB 백업에 들어 있지 않습니다.

## 한 기록

2026-12-16에 했습니다.

내 컴퓨터(Docker Desktop)에서 서버용 구성을 다른 이름으로 따로 띄워 확인했습니다. 이미지는 그때 `main`의 것(`64e99dd`)이고, 가짜 토큰을 썼습니다.

| 무엇을 | 결과 |
| --- | --- |
| `.env`에 이름이 없을 때 | 네 컨테이너가 모두 뜹니다. 초안 API는 토큰이 있든 없든 401이고, 백엔드의 로그에 `초안 API 토큰(DRAFT_API_TOKEN)이 없다`가 나옵니다 |
| `.env`에 토큰을 넣고 `up -d` | 백엔드만 다시 만들어집니다 |
| 맞는 토큰, 토큰 없음, 틀린 토큰 | 200, 401, 401 |
| `/api/docs`, `/api/docs/ui` | 200, 404 |
| 위 요청 뒤 Caddy, 백엔드, 프론트엔드의 로그에서 토큰이 든 줄 | 0줄 |
| 백엔드를 끄고 토큰을 넣어 부르기 | 502. Caddy의 오류 로그에 `"Authorization":["REDACTED"]`로 남습니다 |

서버와 윈도우 컴퓨터에는 한 사람이 명령을 돌리고 결과를 알려 준 것입니다.

- 1번: `.env`에 이 이름이 없던 때라 지우는 줄(`sed`) 없이 했고, `1`이 나왔습니다.
- 3번: 처음에는 폴더를 만들지 않아 `DirectoryNotFoundException`이 났습니다. 그때 쓴 명령은 저장에 실패해도 `저장했다`를 냈습니다. 그래서 저장한 파일을 다시 읽어 보는 줄로 바꿨고, `True`가 나왔습니다.

확인하지 못한 것입니다.

- 서버에서 하는 4번. 풀 리퀘스트가 합쳐져 배포된 뒤에 합니다.
- 맥에서 하는 3번과 4번.
- 쓰고 있던 토큰을 서버에서 바꾸는 것.
