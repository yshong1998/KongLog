# 3. 도메인 연결과 첫 배포

konglog.my를 서버에 연결하고, 서버용 구성을 서버에 처음으로 손으로 띄운 기록입니다. 도메인 업체 화면의 설정과 서버 안의 명령은 사람이 직접 했습니다.

서버 주소, 계정 이름, 비밀번호는 적지 않습니다. 명령에 서버 주소가 필요한 곳은 `<고정 IP>`로 적습니다.

## 정한 값

| 항목 | 값 |
| --- | --- |
| 도메인을 연결한 날 | 2026-12-03 |
| 네임서버 | 가비아의 것을 그대로 씁니다 (`ns.gabia.net`, `ns.gabia.co.kr`, `ns1.gabia.co.kr`) |
| DNS 레코드 | 종류 A, 호스트 `@`, 값은 서버의 고정 IP, TTL 600 |
| IPv6 레코드(AAAA) | 넣지 않았습니다 |
| `www.konglog.my` | 넣지 않았습니다 |

## 1. 도메인이 서버를 가리키게 하기

DNS는 도메인 이름을 서버 주소로 바꿔 주는 전화번호부입니다. 여기에 "konglog.my는 이 주소다"라는 줄(레코드)을 하나 넣습니다.

가비아의 DNS 설정 화면에서 레코드를 하나 추가합니다.

| 칸 | 넣은 값 | 뜻 |
| --- | --- | --- |
| 타입 | A | 이름을 IPv4 주소로 연결하는 레코드입니다 |
| 호스트 | `@` | 앞에 아무것도 붙지 않은 도메인 자체(`konglog.my`)를 가리킵니다 |
| 값 | `<고정 IP>` | Lightsail 콘솔의 고정 IP입니다([2. Lightsail 서버](02-lightsail-server.md)의 "고정 IP 붙이기") |
| TTL | 600 | 다른 DNS 서버가 이 값을 기억해 두는 시간(초)입니다. 값을 바꾸면 길게는 10분 뒤에 퍼집니다 |

- AAAA(IPv6 주소로 연결하는 레코드)는 넣지 않았습니다. 서버에는 IPv6 주소도 있지만, IPv4만으로 모두 접속할 수 있습니다. 넣는다면 서버의 IPv6 주소와 정확히 같아야 합니다. 틀리면 인증서를 받지 못할 수 있습니다. 인증서를 내주는 곳(Let's Encrypt)은 IPv6 주소가 있으면 그쪽으로 먼저 확인하러 오고, 접속 시간이 초과됐을 때만 IPv4로 다시 해 봅니다.
- `www.konglog.my`는 넣지 않았습니다. 주소는 `konglog.my` 하나만 씁니다. `server/Caddyfile`도 이 이름만 받습니다.

내 컴퓨터에서 확인합니다. 뒤의 `8.8.8.8`은 구글의 DNS 서버에 직접 물어보라는 뜻입니다. 내 컴퓨터가 기억해 둔 옛 값을 피합니다.

```bash
nslookup konglog.my 8.8.8.8
nslookup -type=NS konglog.my 8.8.8.8
```

2026-12-03의 결과입니다.

```
Name:    konglog.my
Address: <고정 IP>
```

```
konglog.my      nameserver = ns.gabia.net
konglog.my      nameserver = ns.gabia.co.kr
konglog.my      nameserver = ns1.gabia.co.kr
```

나온 주소가 Lightsail 콘솔의 고정 IP와 같은지 눈으로 비교합니다. 같아야 다음으로 갑니다. 다른 주소를 가리킨 채로 서버를 띄우면 인증서 발급이 실패합니다. Let's Encrypt는 같은 이름으로 한 시간에 5번 실패하면 그 뒤의 요청을 받지 않습니다.

## 2. 이미지를 공개로 바꾸기

서버에서 쓸 이미지는 GitHub Actions가 만들어 GitHub의 이미지 보관소(ghcr.io)에 올립니다([README.md](../README.md)의 "서버에서 쓸 이미지"). 처음 올라간 이미지는 비공개입니다. 공개로 바꿔야 서버가 로그인 없이 받을 수 있습니다. 이미지마다 한 번만 합니다.

1. GitHub 저장소 첫 화면 오른쪽의 "Packages"에서 `konglog-frontend`를 엽니다.
2. 오른쪽의 톱니바퀴 모양 "Package settings"를 누릅니다.
3. 맨 아래 "Danger Zone"에서 "Change visibility"를 누르고 "Public"을 고릅니다.
4. 확인 칸에 이미지 이름을 넣고 "I understand the consequences, change package visibility"를 누릅니다.
5. `konglog-backend`도 똑같이 합니다.

- 메뉴 이름은 GitHub 문서를 보고 적었습니다. 실제 화면과 조금 다를 수 있습니다.
- GitHub 문서에는 공개로 바꾼 것을 다시 비공개로 돌릴 수 없다고 나와 있습니다. 직접 해 보지는 않았습니다. 이미지에는 공개 저장소의 코드로 만든 결과물만 들어 있어서 공개여도 문제가 없습니다.

바뀌었는지는 로그인하지 않은 채로 이미지 정보를 받아 보면 압니다. 내 컴퓨터에서 돌립니다. 두 번 모두 `200`이 나오면 공개입니다.

```bash
for n in frontend backend; do
  T=$(curl -s "https://ghcr.io/token?scope=repository:yshong1998/konglog-$n:pull" | sed -E 's/.*"token":"([^"]+)".*/\1/')
  curl -s -o /dev/null -w "$n: %{http_code}\n" \
    -H "Authorization: Bearer $T" \
    -H "Accept: application/vnd.oci.image.index.v1+json, application/vnd.oci.image.manifest.v1+json" \
    "https://ghcr.io/v2/yshong1998/konglog-$n/manifests/<커밋 번호>"
done
```

## 3. 서버에 설정 파일 받기

여기부터는 서버에 SSH로 접속해서 합니다([2. Lightsail 서버](02-lightsail-server.md)의 "접속").

서버에 필요한 파일은 `infra/server/`의 `compose.yaml`과 `Caddyfile`입니다. 저장소를 통째로 받아 둡니다.

```bash
git clone https://github.com/yshong1998/KongLog.git ~/konglog
cd ~/konglog
```

- 공개 저장소라 로그인 없이 받아집니다. 서버에 GitHub 계정이나 키를 두지 않습니다.
- 파일 두 개만 복사해 넣는 방법도 있지만, 저장소를 받아 두면 설정이 바뀌었을 때 `git pull`로 맞출 수 있습니다. 서버의 설정이 저장소와 같다는 것도 `git status`로 볼 수 있습니다.
- 소스 코드도 함께 받아지지만 서버에서는 쓰지 않습니다. 서버에서는 빌드하지 않습니다.

**이 뒤의 명령은 모두 `~/konglog`에서 돌립니다.** 프롬프트가 `ubuntu@...:~/konglog$`로 보여야 합니다. 다른 폴더에서 돌리면 `No such file or directory`가 나옵니다.

## 4. 환경 변수 파일 만들기

비밀 값은 저장소에 올리지 않고 서버의 `infra/server/.env`에만 둡니다. 예시 파일을 복사해 만들고, 이 계정만 읽고 쓰게 합니다.

```bash
cp infra/server/.env.example infra/server/.env
chmod 600 infra/server/.env
```

값은 명령으로 넣습니다. 한 줄이 명령 하나입니다. 해당 줄을 통째로 바꾸므로 다시 돌려도 결과가 같습니다.

```bash
sed -i "s|^SITE_DOMAIN=.*|SITE_DOMAIN=konglog.my|" infra/server/.env
sed -i "s|^FRONTEND_IMAGE=.*|FRONTEND_IMAGE=ghcr.io/yshong1998/konglog-frontend:<커밋 번호>|" infra/server/.env
sed -i "s|^BACKEND_IMAGE=.*|BACKEND_IMAGE=ghcr.io/yshong1998/konglog-backend:<커밋 번호>|" infra/server/.env
sed -i "s|^POSTGRES_USER=.*|POSTGRES_USER=<계정 이름>|" infra/server/.env
sed -i "s|^POSTGRES_PASSWORD=.*|POSTGRES_PASSWORD=$(openssl rand -hex 24)|" infra/server/.env
```

| 값 | 넣는 것 |
| --- | --- |
| `<커밋 번호>` | 띄울 이미지를 만든 커밋의 번호 40자. 두 줄에 같은 번호를 씁니다. 처음에는 `9545018d64d40da3a416c002f411f8a3de9d3d29`를 넣었습니다 |
| `<계정 이름>` | 직접 정합니다. 영문 소문자로 시작하고 영문 소문자, 숫자, 밑줄만 씁니다. 로컬 개발용인 `konglog`와 PostgreSQL 기본 관리자인 `postgres`는 쓰지 않습니다 |
| 비밀번호 | 마지막 줄의 `openssl rand -hex 24`가 무작위 48자를 만들어 파일에 바로 넣습니다. 화면에 나오지 않습니다 |

- `BLOCK_SEARCH_ENGINES=true`와 `POSTGRES_DB=konglog`는 예시 파일의 값 그대로 둡니다. 블로그를 공개한 뒤(2026-12-23)에 서버를 다시 만드는 것이라면, 글이 보이는 것까지 확인한 다음 [9. 검색엔진 등록](09-search-engine-registration.md)의 1번으로 차단을 풉니다.
- 계정 이름과 비밀번호는 DB를 처음 띄울 때만 적용됩니다. 띄운 뒤에 `.env`만 고치면 DB는 옛 값을 그대로 쓰고, 백엔드만 새 값으로 접속하려다 실패합니다. 띄우기 전에 정합니다.
- 비밀번호를 서버 밖에 따로 적어 두지 않았습니다. DB 포트를 밖에 열지 않아 서버 안의 백엔드만 이 값을 씁니다. 서버가 통째로 사라지면 DB도 함께 사라지므로, 그때는 새 비밀번호로 DB를 만들고 백업으로 데이터를 되살립니다.
- 서버에서 `.env`를 지우면 비밀번호를 다시 알 수 없습니다. `git pull`은 이 파일을 건드리지 않습니다.

들어간 값을 봅니다. 비밀번호는 가려서 보여 줍니다.

```bash
sed -E 's/^(POSTGRES_PASSWORD=).*/\1(가림)/' infra/server/.env | grep -v -e '^#' -e '^$'
```

일곱 줄이 나오고 `=` 뒤가 빈 줄이 없어야 합니다.

```
SITE_DOMAIN=konglog.my
BLOCK_SEARCH_ENGINES=true
FRONTEND_IMAGE=ghcr.io/yshong1998/konglog-frontend:<커밋 번호>
BACKEND_IMAGE=ghcr.io/yshong1998/konglog-backend:<커밋 번호>
POSTGRES_DB=konglog
POSTGRES_USER=<계정 이름>
POSTGRES_PASSWORD=(가림)
```

값을 전부 보려면 `cat infra/server/.env`를 씁니다. 비밀번호가 화면에 그대로 나오므로, 그 화면을 캡처하거나 다른 곳에 붙이지 않습니다.

## 5. 띄우기

```bash
docker compose -f infra/server/compose.yaml config -q
docker compose -f infra/server/compose.yaml pull
docker compose -f infra/server/compose.yaml up -d
```

| 명령 | 하는 일 |
| --- | --- |
| `config -q` | 설정 파일과 `.env`를 읽어 문법을 검사합니다. 아무것도 나오지 않으면 통과입니다. **`-q`를 빼면 비밀번호가 화면에 나옵니다** |
| `pull` | 이미지 네 개를 받습니다. 받기만 하고 띄우지 않습니다. 이름이 틀렸거나 받을 수 없으면 띄우기 전에 여기서 알 수 있습니다 |
| `up -d` | 네 가지를 띄웁니다. DB가 준비된 뒤에 백엔드가 뜹니다 |

1분쯤 뒤에 상태를 봅니다.

```bash
docker compose -f infra/server/compose.yaml ps
free -h
```

띄우고 22분 뒤의 출력입니다.

```
NAME                 IMAGE                                                                          COMMAND                  SERVICE    CREATED          STATUS                    PORTS
konglog-backend-1    ghcr.io/yshong1998/konglog-backend:9545018d64d40da3a416c002f411f8a3de9d3d29    "java -jar applicati…"   backend    22 minutes ago   Up 22 minutes             8080/tcp
konglog-caddy-1      caddy:2.11                                                                     "caddy run --config …"   caddy      22 minutes ago   Up 22 minutes             0.0.0.0:80->80/tcp, [::]:80->80/tcp, 0.0.0.0:443->443/tcp, [::]:443->443/tcp, 0.0.0.0:443->443/udp, [::]:443->443/udp, 2019/tcp
konglog-db-1         postgres:18                                                                    "docker-entrypoint.s…"   db         22 minutes ago   Up 22 minutes (healthy)   5432/tcp
konglog-frontend-1   ghcr.io/yshong1998/konglog-frontend:9545018d64d40da3a416c002f411f8a3de9d3d29   "docker-entrypoint.s…"   frontend   22 minutes ago   Up 22 minutes             3000/tcp
               total        used        free      shared  buff/cache   available
Mem:           1.9Gi       993Mi       126Mi        19Mi       1.0Gi       912Mi
Swap:          2.0Gi       2.9Mi       2.0Gi
```

- `PORTS`에서 `0.0.0.0:`이 붙은 것만 서버 밖으로 열린 포트입니다. Caddy의 80과 443뿐입니다. `8080/tcp`, `5432/tcp`처럼 숫자만 있는 것은 컨테이너끼리만 통합니다.
- 인증서는 Caddy가 뜨면서 알아서 받았습니다. 따로 한 일이 없습니다.
- 테이블은 백엔드가 뜨면서 Flyway가 만들었습니다. 따로 한 일이 없습니다.

## 6. 밖에서 확인

내 컴퓨터에서 돌립니다. Windows의 PowerShell에서는 `curl` 대신 `curl.exe`로 씁니다.

```bash
curl -s -o /dev/null -w '%{http_code}\n' https://konglog.my/
curl -s https://konglog.my/api/ping
curl -s https://konglog.my/api/posts
curl -sI http://konglog.my/ | head -3
curl -sI https://konglog.my/ | grep -i x-robots-tag
curl -sI https://konglog.my/api/ping | grep -i x-robots-tag
echo | openssl s_client -connect konglog.my:443 -servername konglog.my 2>/dev/null | openssl x509 -noout -issuer -subject -dates
```

2026-12-03의 결과입니다.

| 본 것 | 결과 |
| --- | --- |
| 홈 | `200`. 본문에 "아직 글이 없어요"가 있습니다 |
| `/api/ping` | `{"status":"ok","service":"konglog-backend"}` |
| `/api/posts` | `{"posts":[],"totalCount":0,"nextCursor":null}`. 테이블이 만들어져 있고 글은 없습니다 |
| `http://` | `308 Permanent Redirect`, `Location: https://konglog.my/` |
| 수집 금지 표시 | 홈, `/api/ping`, 없는 주소(404) 모두 `X-Robots-Tag: noindex, nofollow` |
| 인증서 | 아래와 같습니다 |
| 열지 않은 포트(8080, 3000, 5432) | 5초 안에 닿지 않았습니다(`Connection timed out`) |

```
issuer=C=US, O=Let's Encrypt, CN=YE1
subject=CN=konglog.my
notBefore=Dec  3 03:47:57 2026 GMT
notAfter=Mar  3 03:47:56 2027 GMT
```

- 인증서는 90일짜리입니다. 만료 전에 Caddy가 알아서 갱신합니다. 인증서는 볼륨(`caddy-data`)에 있어서 컨테이너를 다시 만들어도 다시 받지 않습니다. 볼륨을 지우면 다시 받아야 하는데, 같은 이름의 인증서는 7일에 5번까지만 받을 수 있습니다.
- HTTP/2와 HTTP/3로 열리는지는 확인하지 못했습니다. 확인에 쓴 `curl`이 HTTP/1.1만 지원했습니다. 응답에 `Alt-Svc: h3=":443"`(HTTP/3로도 열 수 있다는 안내)이 붙어 있는 것까지 봤습니다.

## 7. 메모리 재기

요청을 보낸 뒤에 잽니다. 앱은 요청을 받으면서 메모리를 더 쓰기 때문입니다.

내 컴퓨터에서 여덟 가지 주소(홈, 글 목록, 소개, API 셋, 없는 주소 둘)에 30번씩, 한 번에 4개씩 모두 240개를 보냈습니다. 70초가 걸렸습니다.

```bash
for i in $(seq 1 30); do
  for p in / /posts /about /api/posts /api/tags /api/ping /no-such-page /posts/no-such-post; do
    echo "https://konglog.my$p"
  done
done | xargs -P 4 -n 1 curl -s -m 20 -o /dev/null -w '%{http_code} %{time_total}\n'
```

그 뒤 서버에서 잽니다.

```bash
docker stats --no-stream --format "table {{.Name}}\t{{.MemUsage}}\t{{.MemPerc}}\t{{.CPUPerc}}"
free -h
docker inspect -f '{{.Name}} restarts={{.RestartCount}} oom={{.State.OOMKilled}}' $(docker ps -q)
```

요청을 보내고 한 시간쯤 뒤의 출력입니다.

```
NAME                 MEM USAGE / LIMIT   MEM %     CPU %
konglog-caddy-1      17.24MiB / 128MiB   13.47%    0.85%
konglog-frontend-1   213.5MiB / 384MiB   55.60%    0.00%
konglog-backend-1    358.1MiB / 640MiB   55.95%    0.11%
konglog-db-1         65.78MiB / 256MiB   25.69%    0.00%
               total        used        free      shared  buff/cache   available
Mem:           1.9Gi       1.1Gi       126Mi        19Mi       851Mi       751Mi
Swap:          2.0Gi       6.1Mi       2.0Gi
/konglog-caddy-1 restarts=0 oom=false
/konglog-frontend-1 restarts=0 oom=false
/konglog-backend-1 restarts=0 oom=false
/konglog-db-1 restarts=0 oom=false
```

- 네 가지의 합은 654.6MiB로 상한의 합(1,408MB)의 46%입니다. 상한은 그대로 둡니다. 상한을 정한 이유와 내 컴퓨터에서 잰 값은 [README.md](../README.md)의 "메모리 상한"에 있습니다.
- 서버 전체로는 더 쓸 수 있는 메모리(`available`)가 751MiB 남았고, 스왑은 6.1MiB만 썼습니다. 4GB 플랜으로 올릴 필요는 없습니다.
- `restarts=0 oom=false`는 띄운 뒤로 한 번도 죽지 않았고, 메모리 상한을 넘어 강제로 멈춘 적도 없다는 뜻입니다.
- 프론트엔드는 내 컴퓨터에서 잰 값(141MiB)보다 72MiB 많습니다. 이유는 확인하지 못했습니다. 상한의 56%라 여유는 있습니다. 글이 늘어난 뒤에 다시 잽니다.
- 서버 DB에는 글이 없습니다. 글이 있을 때의 값은 아닙니다.

## 8. 다시 켜고 확인

서버를 다시 켰을 때 네 가지가 저절로 다시 뜨는지 봅니다. 1~2분 동안 블로그와 SSH가 끊깁니다.

```bash
sudo reboot
```

그동안 내 컴퓨터에서 3초마다 홈과 `/api/ping`을 불러, 응답이 바뀐 때만 적었습니다. 시각은 UTC입니다. `000`은 접속이 되지 않았다는 뜻입니다.

```
06:15:05Z home=200 api=200
06:31:25Z home=000 api=000
06:31:42Z home=200 api=502
06:31:58Z home=200 api=200
```

| 구간 | 걸린 시간 | 그동안 보이는 것 |
| --- | --- | --- |
| 끊긴 때부터 홈이 다시 열릴 때까지 | 17초 | 접속되지 않습니다 |
| 끊긴 때부터 `/api`가 다시 답할 때까지 | 33초 | 뒤의 16초 동안은 홈은 열리고 `/api`는 502입니다 |

- 3초마다 불렀으므로 실제로 끊긴 시간은 여기에 5초쯤까지 더 길 수 있습니다.
- 502는 Caddy가 백엔드에 닿지 못했을 때 내는 응답입니다. Caddy와 프론트엔드는 바로 뜨고, 백엔드(Java)는 뜨는 데 시간이 더 걸려서 생기는 구간입니다.
- 저절로 다시 뜨는 것은 `server/compose.yaml`의 `restart: unless-stopped` 때문입니다. 서버가 켜지면 Docker가 켜지고, Docker가 꺼지기 전에 돌던 컨테이너를 다시 띄웁니다.
- 다시 켠 뒤에도 인증서는 같은 것이었습니다(시작 시각이 같습니다). 다시 받지 않았습니다. `/api/posts`도 그대로 답해서, DB 데이터와 접속 정보가 남아 있는 것을 확인했습니다.

다시 접속해서 서버 안에서 봅니다. 저절로 떴는지 보는 것이므로 아무것도 손대지 않고 바로 돌립니다.

```bash
cd ~/konglog
uptime
docker compose -f infra/server/compose.yaml ps
docker inspect -f '{{.Name}} restarts={{.RestartCount}} oom={{.State.OOMKilled}}' $(docker ps -q)
free -h
docker system df
```

다시 켜고 2분 뒤의 출력입니다.

```
 06:33:52 up 2 min,  2 users,  load average: 0.27, 0.19, 0.08
NAME                 IMAGE                                                                          COMMAND                  SERVICE    CREATED       STATUS                   PORTS
konglog-backend-1    ghcr.io/yshong1998/konglog-backend:9545018d64d40da3a416c002f411f8a3de9d3d29    "java -jar applicati…"   backend    2 hours ago   Up 2 minutes             8080/tcp
konglog-caddy-1      caddy:2.11                                                                     "caddy run --config …"   caddy      2 hours ago   Up 2 minutes             0.0.0.0:80->80/tcp, [::]:80->80/tcp, 0.0.0.0:443->443/tcp, [::]:443->443/tcp, 0.0.0.0:443->443/udp, [::]:443->443/udp, 2019/tcp
konglog-db-1         postgres:18                                                                    "docker-entrypoint.s…"   db         2 hours ago   Up 2 minutes (healthy)   5432/tcp
konglog-frontend-1   ghcr.io/yshong1998/konglog-frontend:9545018d64d40da3a416c002f411f8a3de9d3d29   "docker-entrypoint.s…"   frontend   2 hours ago   Up 2 minutes             3000/tcp
/konglog-caddy-1 restarts=0 oom=false
/konglog-frontend-1 restarts=0 oom=false
/konglog-backend-1 restarts=0 oom=false
/konglog-db-1 restarts=0 oom=false
               total        used        free      shared  buff/cache   available
Mem:           1.9Gi       878Mi       391Mi        17Mi       816Mi       1.0Gi
Swap:          2.0Gi          0B       2.0Gi
TYPE            TOTAL     ACTIVE    SIZE      RECLAIMABLE
Images          5         4         2.404GB   25.87kB (0%)
Containers      4         4         430.1kB   0B (0%)
Local Volumes   3         3         66.1MB    0B (0%)
Build Cache     0         0         0B        0B
```

- `CREATED`는 2시간 전이고 `STATUS`는 2분 전입니다. 컨테이너를 새로 만든 것이 아니라, 있던 컨테이너가 다시 켜진 것입니다.
- 이미지가 5개인 것은 서버를 준비할 때 받은 시험용 이미지(`hello-world`)가 하나 남아 있어서입니다. 쓰는 것은 4개입니다.

## 잰 값

2026-12-03에 쟀습니다.

| 항목 | 값 |
| --- | --- |
| 컨테이너 메모리의 합 (요청 240개를 보낸 뒤) | 654.6MiB. 상한의 합 1,408MB의 46% |
| 서버가 쓰는 메모리 (띄우고 22분 뒤) | 993MiB, 스왑 2.9MiB |
| 서버가 쓰는 메모리 (요청 240개를 보낸 뒤) | 1.1GiB, 스왑 6.1MiB |
| 서버가 쓰는 메모리 (다시 켜고 2분 뒤) | 878MiB, 스왑 0 |
| 다시 켰을 때 홈이 끊긴 시간 | 17초 |
| 다시 켰을 때 `/api`가 끊긴 시간 | 33초 |
| 이미지가 쓰는 디스크 | 2.4GB |
| 볼륨(DB 데이터, 인증서)이 쓰는 디스크 | 66.1MB. 글이 없는 상태입니다 |
| 응답 시간 (한국에서 요청 240개, 매번 새로 접속) | 가장 빠른 것 0.82초, 중간값 1.16초, 가장 느린 것 1.31초 |

- 응답 시간은 매번 새로 접속해서 잰 값입니다. HTTPS는 접속을 맺을 때 여러 번 오가야 하고, 서버가 시드니에 있어서 한 번 오가는 데 시간이 걸립니다. 브라우저는 접속을 다시 쓰므로 두 번째 요청부터는 이보다 빠릅니다. 서버 안에서 걸린 시간은 따로 재지 못했습니다.
- 요금은 달라지지 않았습니다. 인증서(Let's Encrypt)와 이미지 보관소(공개 이미지)는 무료입니다.

## 하면서 걸린 곳

- 다른 폴더에서 명령을 돌려 `chmod: cannot access 'infra/server/.env': No such file or directory`가 나왔습니다. 명령에 적힌 경로는 `~/konglog`에서 돌릴 때만 맞습니다. `cd ~/konglog`로 간 뒤에 다시 했습니다.
- 처음에는 값을 넣는 `sed` 명령을 `\`로 줄을 이어 여러 줄로 적었습니다. 터미널에 붙여 넣자 한 줄씩 따로 실행됐습니다. 한 줄이 명령 하나가 되게 다섯 줄로 나눴습니다. 위 4번의 명령이 나눈 뒤의 것입니다.
- `.env`를 `sudo vi`로 열었습니다. `sudo`는 필요 없습니다. 파일 주인이 접속한 계정이라 그냥 열립니다. `sudo`로 새 파일을 만들면 주인이 `root`가 되어 `docker compose`가 읽지 못합니다.

## 확인하지 못한 것

- HTTP/2와 HTTP/3로 열리는지
- 인증서가 만료 전에 저절로 갱신되는지. 갱신할 때가 되어야 알 수 있습니다. 2027년 2월에 인증서의 날짜를 다시 봅니다
- 프론트엔드가 내 컴퓨터보다 메모리를 더 쓰는 이유
- 돌고 있는 것을 새 이미지로 바꾸는 순서([README.md](../README.md)의 "서버에 배포하기"). 이슈 #61에서 처음 해 봅니다
- 서버에서 DB 안을 직접 들여다보는 것. 테이블이 만들어진 것은 `/api/posts`의 응답으로 확인했습니다

## 참고한 문서

2026-12-03에 확인했습니다.

- [GitHub 패키지의 공개 범위 바꾸기](https://docs.github.com/en/packages/learn-github-packages/configuring-a-packages-access-control-and-visibility)
- [Let's Encrypt의 IPv6 지원](https://letsencrypt.org/docs/ipv6-support/)
- [Let's Encrypt의 발급 횟수 제한](https://letsencrypt.org/docs/rate-limits/)
