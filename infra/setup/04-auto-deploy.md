# 4. 자동 배포

`main`에 합쳐지면 GitHub Actions가 서버에 접속해 새 이미지로 바꾸게 하는 준비입니다. 한 번만 합니다. 키를 만들고 등록하는 일, GitHub 화면의 설정은 사람이 직접 합니다.

배포가 도는 순서와 되돌리는 방법은 [README.md](../README.md)의 "서버에 배포하기"에 있습니다. 여기에는 그 전에 해 둘 일만 적습니다.

비밀 키의 내용은 어디에도 적지 않습니다. 대화, 이슈, 문서에 붙이지 않습니다.

## 정한 값

| 항목 | 값 |
| --- | --- |
| 접속 키 | 배포 전용으로 새로 만듭니다. 종류는 ed25519, 암호는 없습니다 |
| 키로 할 수 있는 일 | 서버에서 `infra/server/deploy.sh`를 돌리는 것 하나 |
| 접속 주소와 계정 | `konglog.my`, `ubuntu` |
| GitHub의 Environment | `production`. `main` 브랜치에서 돈 작업만 쓸 수 있습니다 |
| secret `DEPLOY_SSH_KEY` | 배포 전용 키의 비밀 키 |
| variable `DEPLOY_KNOWN_HOSTS` | 서버의 공개 키 한 줄. 비밀이 아닙니다 |

정한 이유입니다.

- 사람이 쓰는 키(서버를 만들 때 받은 `.pem`)를 GitHub에 넣지 않습니다. 그 키는 서버에서 무엇이든 할 수 있습니다. 배포 전용 키는 새지 않게 두되, 새더라도 할 수 있는 일이 "`main`의 커밋을 배포하는 것"뿐이게 했습니다.
- 암호를 걸지 않은 것은 GitHub Actions가 사람 없이 써야 해서입니다. 대신 위의 제한을 겁니다.
- Environment에 둔 것은 "어느 브랜치가 이 값을 쓸 수 있는가"를 `main`으로 묶을 수 있어서입니다. 저장소 전체의 Secrets에 두면 다른 브랜치의 워크플로도 꺼내 쓸 수 있습니다.
- 서버의 공개 키를 따로 넣는 것은, GitHub Actions가 접속한 곳이 진짜 우리 서버인지 확인하기 위해서입니다. 이 값이 없으면 처음 보는 서버를 그냥 믿고 접속하게 됩니다.

## 1. 서버에 배포 스크립트가 있는지 보기

서버에 접속해서 봅니다([2. Lightsail 서버](02-lightsail-server.md)의 "접속").

```bash
ls -l ~/konglog/infra/server/deploy.sh
```

`-rwxrwxr-x`처럼 `x`가 들어 있는 줄이 나오면 됩니다. `x`는 실행할 수 있다는 표시입니다. 파일이 없으면 저장소가 옛 상태입니다. `cd ~/konglog && git fetch origin main && git checkout --detach origin/main`으로 맞춥니다.

### 자동 배포를 처음 넣을 때 (풀 리퀘스트 #75가 합쳐지기 전)

이때는 위의 명령으로 맞춰도 파일이 없습니다. 스크립트가 아직 `main`에 없고 풀 리퀘스트의 브랜치에만 있기 때문입니다. 그런데 첫 자동 배포가 돌려면 스크립트가 서버에 먼저 있어야 합니다. 그래서 이때만 서버의 저장소를 브랜치의 커밋으로 맞춥니다.

```bash
cd ~/konglog
git status --short --untracked-files=no
git fetch origin feat/61-auto-deploy
git checkout --detach FETCH_HEAD
ls -l infra/server/deploy.sh
```

- 둘째 줄은 아무것도 나오지 않아야 합니다. 나오면 서버에서 손으로 고친 파일이 있는 것이니, 멈추고 그 파일부터 봅니다.
- 이 브랜치는 `compose.yaml`과 `Caddyfile`을 바꾸지 않습니다. 그래서 돌고 있는 컨테이너에는 영향이 없습니다. 서버의 파일만 늘어납니다.
- **풀 리퀘스트 #75는 "Create a merge commit"으로 합칩니다.** "Squash and merge"나 "Rebase and merge"로 합치면 서버가 맞춰 둔 커밋이 `main`의 기록에 남지 않습니다. 그러면 `deploy.sh`가 새 커밋을 "지금보다 옛 커밋"으로 보고 이미지만 바꾸고, 설정 파일은 브랜치의 것에 계속 머뭅니다. 그렇게 됐으면 서버에서 `cd ~/konglog && git fetch origin main && git checkout --detach origin/main`으로 한 번 맞춥니다.

## 2. 배포 전용 키 만들기

내 컴퓨터에서 합니다. 저장소 폴더가 아닌 곳에서 만듭니다. 실수로 커밋되지 않게 하기 위해서입니다.

```bash
cd ~
ssh-keygen -t ed25519 -C konglog-deploy -f konglog_deploy_key
```

암호를 묻는 줄(`Enter passphrase`)이 두 번 나옵니다. 둘 다 아무것도 넣지 않고 Enter를 누릅니다.

파일 두 개가 생깁니다.

| 파일 | 내용 | 어디로 가나 |
| --- | --- | --- |
| `konglog_deploy_key` | 비밀 키 | GitHub의 secret (5번) |
| `konglog_deploy_key.pub` | 공개 키 한 줄 | 서버 (3번) |

- `-C konglog-deploy`는 키에 붙이는 이름표입니다. 서버에 등록된 키 가운데 어느 것이 배포용인지 알아보는 데 씁니다.

## 3. 서버에 공개 키 등록하기

공개 키를 화면에 냅니다. 내 컴퓨터에서 합니다. `ssh-ed25519`로 시작해 `konglog-deploy`로 끝나는 한 줄입니다. 공개 키는 비밀이 아닙니다.

```bash
cat konglog_deploy_key.pub
```

서버에 접속해서, 먼저 지금의 파일을 복사해 둡니다.

```bash
cp ~/.ssh/authorized_keys ~/.ssh/authorized_keys.bak
```

그다음 한 줄을 덧붙입니다. `<공개 키 한 줄>`을 위에서 나온 줄로 바꿉니다. 작은따옴표(`'`)는 그대로 둡니다.

```bash
echo 'command="/home/ubuntu/konglog/infra/server/deploy.sh",restrict <공개 키 한 줄>' >> ~/.ssh/authorized_keys
```

- **`>>`는 꼭 두 개입니다.** 하나(`>`)만 쓰면 파일이 덮어써져서 사람이 쓰는 키가 지워지고, 서버에 접속할 수 없게 됩니다. 그렇게 됐으면 Lightsail 콘솔의 브라우저 접속("SSH를 사용하여 연결")으로 들어가 `cp ~/.ssh/authorized_keys.bak ~/.ssh/authorized_keys`로 되돌립니다.
- 이 접속 창은 닫지 않고 둡니다. 4번의 시험은 새 창에서 합니다.

| 부분 | 뜻 |
| --- | --- |
| `command="..."` | 이 키로 접속하면 접속한 쪽이 무슨 명령을 보내든 이 스크립트만 돕니다. 보낸 말은 스크립트가 받아서 커밋 번호인지 확인합니다 |
| `restrict` | 터미널 열기, 다른 포트로 이어 주기 같은 나머지 기능을 모두 끕니다 |

들어간 것을 봅니다. 두 줄이고, 둘째 줄이 `command=`로 시작하면 됩니다.

```bash
wc -l ~/.ssh/authorized_keys
cut -c1-70 ~/.ssh/authorized_keys
```

## 4. 키가 제한대로 동작하는지 보기

내 컴퓨터의 새 창에서 합니다. 2번에서 키를 만든 폴더에서 돌립니다.

먼저 서버의 지문(공개 키를 짧게 줄인 값)을 알아 둡니다. 서버에서 돌립니다.

```bash
ssh-keygen -lf /etc/ssh/ssh_host_ed25519_key.pub
```

명령 없이 접속해 봅니다.

```bash
ssh -i konglog_deploy_key -o IdentitiesOnly=yes ubuntu@konglog.my
```

- `konglog.my`라는 이름으로 처음 접속하면 `Are you sure you want to continue connecting`이라고 묻습니다. 함께 나온 `ED25519 key fingerprint`가 위의 지문과 같은지 보고 `yes`를 넣습니다.
- 아래 한 줄이 나오고 접속이 바로 끊기면 맞습니다. 터미널이 열리지 않아야 합니다.
  ```
  실패: 커밋 번호 하나를 넣는다. 예: infra/server/deploy.sh <커밋 번호 40자>
  ```

지금 떠 있는 번호를 넣어 한 번 돌려 봅니다. 같은 번호라서 아무것도 바뀌지 않고, 스크립트가 끝까지 도는지만 봅니다. 지금 번호는 서버에서 `grep IMAGE ~/konglog/infra/server/.env`로 봅니다.

```bash
ssh -i konglog_deploy_key -o IdentitiesOnly=yes ubuntu@konglog.my <지금 떠 있는 번호 40자>
```

`같은 번호를 다시 띄웠다`와 `끝났다`가 나오면 됩니다.

## 5. GitHub에 Environment와 값 넣기

### Environment 만들기

GitHub 저장소 화면에서 합니다.

1. "Settings" → 왼쪽의 "Environments" → "New environment"를 누릅니다.
2. 이름에 `production`을 넣고 "Configure environment"를 누릅니다.
3. "Deployment branches" 목록에서 "Selected branches and tags"를 고릅니다.
4. "Add deployment branch or tag rule"을 누르고, 종류(Ref type)는 "Branch", 이름에는 `main`을 넣은 뒤 "Add rule"을 누릅니다.
5. "Required reviewers"와 "Wait timer"는 켜지 않습니다. 켜면 배포할 때마다 사람이 눌러 주거나 기다려야 합니다.

- 메뉴 이름은 GitHub 문서를 보고 적었습니다. 실제 화면과 조금 다를 수 있습니다.
- 무료 플랜에서는 공개 저장소에서만 Environment를 만들 수 있습니다. 이 저장소는 공개라서 됩니다. 저장소를 비공개로 바꾸면 Environment의 제한과 secret이 무시된다고 GitHub 문서에 나와 있습니다.

### 서버의 공개 키 한 줄 만들기

서버에서 돌립니다. `konglog.my ssh-ed25519 AAAA...` 모양의 한 줄이 나옵니다. 비밀이 아닙니다.

```bash
awk '{print "konglog.my", $1, $2}' /etc/ssh/ssh_host_ed25519_key.pub
```

### 값 넣기

내 컴퓨터에서, 2번에서 키를 만든 폴더에서 돌립니다. 비밀 키는 파일에서 GitHub로 바로 들어가고 화면에 나오지 않습니다.

PowerShell:

```powershell
cmd /c "gh secret set DEPLOY_SSH_KEY --env production --repo yshong1998/KongLog < konglog_deploy_key"
gh variable set DEPLOY_KNOWN_HOSTS --env production --repo yshong1998/KongLog --body "<서버의 공개 키 한 줄>"
```

Git Bash:

```bash
gh secret set DEPLOY_SSH_KEY --env production --repo yshong1998/KongLog < konglog_deploy_key
gh variable set DEPLOY_KNOWN_HOSTS --env production --repo yshong1998/KongLog --body "<서버의 공개 키 한 줄>"
```

- 화면에서 넣을 수도 있습니다. Environment `production`의 화면에서 "Add environment secret"에 `DEPLOY_SSH_KEY`를, "Add environment variable"에 `DEPLOY_KNOWN_HOSTS`를 넣습니다. 비밀 키는 파일의 첫 줄(`-----BEGIN OPENSSH PRIVATE KEY-----`)부터 마지막 줄까지 전부 넣습니다.
- secret은 넣은 뒤에 다시 볼 수 없습니다. variable은 화면에서 다시 볼 수 있습니다.

들어갔는지 봅니다. secret은 이름과 넣은 때만 나오고, variable은 값도 함께 나옵니다.

```bash
gh secret list --env production --repo yshong1998/KongLog
gh variable list --env production --repo yshong1998/KongLog
```

- `DEPLOY_KNOWN_HOSTS`의 값이 `konglog.my ssh-ed25519 AAAA...`로, 빈칸으로 나뉜 세 덩이인지 봅니다. 마지막 덩이(`AAAA...`)만 들어가 있으면 `Deploy`가 `Host key verification failed`로 실패합니다. 워크플로가 이 값을 접속할 때 보는 파일(`known_hosts`)에 그대로 쓰는데, 그 파일은 한 줄이 "주소, 키 종류, 키" 순서여야 하기 때문입니다.

## 6. 내 컴퓨터의 키 파일 지우기

값이 들어간 것을 확인한 뒤에 지웁니다. 비밀 키는 GitHub에만 남습니다.

```bash
rm konglog_deploy_key konglog_deploy_key.pub
```

- 비밀 키를 따로 보관하지 않습니다. 잃어버려도 새로 만들어 3번부터 다시 하면 됩니다.
- 내 컴퓨터의 `~/.ssh/known_hosts`에 4번에서 생긴 `konglog.my` 줄은 그대로 둡니다.

## 걸리는 곳

`Deploy` 실행의 "서버에서 새 이미지로 교체" 단계에 나오는 메시지별로 볼 곳입니다.

| 메시지 | 볼 곳 |
| --- | --- |
| `Permission denied (publickey)` | 서버의 `~/.ssh/authorized_keys`에 배포용 줄이 있는지, GitHub의 `DEPLOY_SSH_KEY`가 그 짝인지. 짝이 맞는지 모르겠으면 2번부터 다시 합니다 |
| `Host key verification failed` | 서버의 공개 키가 `DEPLOY_KNOWN_HOSTS`와 다릅니다. 먼저 값이 `konglog.my ssh-ed25519 AAAA...` 모양인지 봅니다(5번). 서버를 새로 만들었으면 5번의 한 줄을 다시 만들어 넣습니다. 서버를 바꾼 적이 없는데 나오면 접속하지 말고 원인부터 찾습니다 |
| `Load key ...: invalid format` 또는 `error in libcrypto` | `DEPLOY_SSH_KEY`가 잘려 들어갔습니다. 5번의 명령으로 다시 넣습니다 |
| `No such file or directory`(deploy.sh) | 서버의 저장소에 스크립트가 없습니다. 1번을 봅니다. 자동 배포를 처음 넣는 중이면 1번의 "자동 배포를 처음 넣을 때"를 봅니다 |
| `Connection timed out` | 서버가 꺼져 있거나 Lightsail 방화벽의 22번 포트가 닫혀 있습니다 |

## 키를 바꾸거나 없앨 때

1. 서버의 `~/.ssh/authorized_keys`를 편집기(`nano ~/.ssh/authorized_keys`)로 열어 `konglog-deploy`로 끝나는 줄을 지웁니다. 다른 줄은 건드리지 않습니다.
2. 새 키를 쓸 것이면 2번부터 다시 합니다. `gh secret set`은 같은 이름에 새 값을 덮어씁니다.

## 한 기록

2026-12-03에 순서를 적었습니다.

- 내 컴퓨터 안의 시험 환경에서는 3번의 줄(`command=...,restrict`)과 4번의 접속 시험을 그대로 해 봤습니다. 명령 없이 접속, 다른 명령, 터미널 요청이 모두 거절됐고, 커밋 번호를 보내면 스크립트가 끝까지 돌았습니다.

2026-12-07에 진짜 서버와 GitHub에서 1번부터 6번까지 했습니다. 풀 리퀘스트 #75가 합쳐지기 전입니다.

- 1번: 서버에 `deploy.sh`가 없었습니다. 스크립트가 아직 `main`에 없어서입니다. "자동 배포를 처음 넣을 때"의 순서로 서버의 저장소를 브랜치의 커밋(`ea7c0e3`)으로 맞췄습니다. 권한은 `-rwxrwxr-x`로 나왔습니다.
- 4번: 명령 없이 접속하면 `실패: 커밋 번호 하나를 넣는다`가 나오고 끊겼습니다. 지금 떠 있는 번호를 넣으면 `같은 번호를 다시 띄웠다`와 `끝났다`가 나왔습니다. 서버에서 한 시험은 한 사람이 결과를 알려 준 것입니다.
- 5번: `DEPLOY_KNOWN_HOSTS`에 처음에는 키 부분(`AAAA...`)만 들어갔습니다. `konglog.my ssh-ed25519`를 앞에 붙여 다시 넣었습니다. 넣은 값이 서버가 내놓는 공개 키(`ssh-keyscan -t ed25519 konglog.my`)와 같은 것을 확인했습니다.
- Environment `production`이 `main` 브랜치에만 묶여 있는 것, `DEPLOY_SSH_KEY`가 들어가 있는 것을 `gh`로 확인했습니다.
- `Deploy` 워크플로는 아직 돌지 않았습니다. 풀 리퀘스트 #75가 합쳐질 때가 첫 실행입니다.

## 참고한 문서

2026-12-03에 확인했습니다.

- [GitHub Actions의 Environment 만들기](https://docs.github.com/en/actions/how-tos/deploy/configure-and-manage-deployments/manage-environments)
- [워크플로를 다른 워크플로에서 부르기](https://docs.github.com/en/actions/how-tos/reuse-automations/reuse-workflows)
- [워크플로 문법의 concurrency](https://docs.github.com/en/actions/reference/workflows-and-actions/workflow-syntax)
- [OpenSSH의 authorized_keys 형식](https://man.openbsd.org/sshd#AUTHORIZED_KEYS_FILE_FORMAT)
