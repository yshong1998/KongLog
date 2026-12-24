# 9. 검색엔진 등록

블로그를 공개하면서 한 일입니다. 막아 둔 검색엔진 수집을 풀고, 구글 서치 콘솔과 네이버 서치어드바이저에 사이트를 등록해 사이트맵을 냅니다. 한 번만 합니다. 서버의 명령, 가비아 화면, 구글과 네이버 화면에서 하는 일은 사람이 직접 합니다.

등록하지 않아도 검색엔진은 언젠가 찾아옵니다. 등록하면 사이트맵을 직접 알려 줄 수 있고, 어느 글이 수집됐는지와 수집하다 난 오류를 볼 수 있습니다.

첫 글을 게시한 뒤에 합니다(2026-12-16 결정). 먼저 풀면 글이 없는 블로그가 수집됩니다.

## 정한 값

| 항목 | 값 |
| --- | --- |
| 구글에 등록하는 단위 | "도메인" 속성 `konglog.my` |
| 구글의 주인 확인 | 가비아 DNS의 TXT 레코드(도메인에 글자를 적어 두는 줄) |
| 네이버에 등록하는 주소 | `https://konglog.my` |
| 네이버의 주인 확인 | 네이버가 준 HTML 파일. Caddy가 그 주소에 직접 답합니다 |
| 내는 사이트맵 | `https://konglog.my/sitemap.xml` |

주인 확인은 "이 사이트를 고칠 수 있는 사람이 맞는지"를 검색엔진이 보는 절차입니다. 검색엔진이 준 값을 사이트나 도메인에 넣어 두면, 검색엔진이 그것을 읽고 확인합니다.

정한 이유입니다(2026-12-23 결정).

- 구글은 도메인 속성으로 등록합니다. `http`와 `https`, `images.konglog.my` 같은 하위 도메인이 한 번에 잡힙니다. 도메인 속성은 DNS로만 확인할 수 있습니다.
- DNS로 확인하면 코드를 바꾸지 않고, 서버를 다시 만들어도 확인이 남습니다.
- 네이버의 가이드에는 메타 태그와 HTML 파일 두 가지만 나오고 DNS로 확인하는 방법이 없습니다.
- 네이버의 파일은 프론트엔드에 두지 않고 Caddy가 답합니다. 화면 코드와 상관없는 값이라 `Caddyfile` 몇 줄로 끝나고, 프론트엔드를 고쳐도 사라지지 않습니다.
- 파일의 이름과 내용, TXT 레코드의 값은 비밀 값이 아닙니다. 누구나 열어 볼 수 있는 곳에 두는 값이고, 알아도 우리 사이트의 주인이 될 수 없습니다. 그래서 `Caddyfile`에 그대로 적었습니다.

## 1. 수집 차단 풀기

서버에 접속해서 합니다([2. Lightsail 서버](02-lightsail-server.md)의 "접속"). 차단이 무엇인지는 [README.md](../README.md)의 "검색엔진 수집 차단"에 있습니다.

```bash
cd ~/konglog
sed -i 's/^BLOCK_SEARCH_ENGINES=.*/BLOCK_SEARCH_ENGINES=false/' infra/server/.env
grep -c '^BLOCK_SEARCH_ENGINES=false$' infra/server/.env
```

`1`이 나오면 이어서 합니다. `0`이면 `.env`에 이 줄이 없는 것입니다. `printf '\nBLOCK_SEARCH_ENGINES=false\n' >> infra/server/.env`로 덧붙입니다. `>>`는 꼭 두 개입니다.

```bash
docker compose -f infra/server/compose.yaml up -d caddy
```

- Caddy만 다시 만들어집니다. 1초쯤 끊기고 나머지 셋은 그대로 떠 있습니다.
- `restart`로는 반영되지 않습니다. 환경 변수는 컨테이너를 만들 때 들어갑니다.

### 확인

내 컴퓨터에서 돌립니다. PowerShell에서는 `curl` 대신 `curl.exe`로 씁니다.

```bash
curl -sI https://konglog.my/ | grep -i x-robots-tag
curl -sI https://konglog.my/api/ping | grep -i x-robots-tag
curl -s https://konglog.my/robots.txt
curl -s https://konglog.my/sitemap.xml
```

앞의 두 줄은 아무것도 나오지 않아야 합니다. `robots.txt`에는 `Sitemap: https://konglog.my/sitemap.xml` 줄이, 사이트맵에는 게시한 글의 주소가 있어야 합니다.

## 2. 구글 서치 콘솔

화면의 이름은 구글의 도움말을 보고 적었습니다. 실제 화면과 조금 다를 수 있습니다.

### 등록하고 TXT 레코드 받기

1. https://search.google.com/search-console 에 구글 계정으로 들어갑니다.
2. 속성을 추가하는 화면에서 **"도메인"** 쪽에 `konglog.my`를 넣습니다. `https://`와 `www`는 붙이지 않습니다.
3. "DNS 레코드를 통해 도메인 소유권 확인" 화면이 나옵니다. 레코드 유형이 TXT인지 보고, `google-site-verification=`으로 시작하는 값을 복사합니다. 이 화면은 닫지 않습니다.

### 가비아에 넣기

가비아의 DNS 설정에 레코드를 하나 추가합니다.

| 칸 | 넣을 값 |
| --- | --- |
| 타입 | TXT |
| 호스트 | `@` |
| 값 | 복사한 값 그대로. `google-site-verification=`부터 끝까지 |
| TTL | 600 |

- `konglog.my`의 A 레코드와 `images`의 CNAME 레코드는 건드리지 않습니다.
- 이 레코드는 **지우지 않습니다**. 구글이 주기적으로 다시 확인하고, 없으면 주인 확인이 풀립니다.

들어갔는지 내 컴퓨터에서 봅니다.

```bash
nslookup -type=TXT konglog.my 8.8.8.8
```

`google-site-verification=...`이 나오면 서치 콘솔의 화면에서 "확인"을 누릅니다. 바로 되지 않으면 몇 분 뒤에 다시 누릅니다. 구글의 도움말에는 길면 이삼 일이 걸릴 수 있다고 적혀 있습니다.

### 사이트맵 내기

1. 왼쪽 메뉴의 "Sitemaps"에 들어갑니다.
2. "새 사이트맵 추가"에 `https://konglog.my/sitemap.xml`을 넣고 "제출"을 누릅니다.
3. 목록의 상태가 "성공"이고 "발견된 페이지"가 사이트맵의 주소 수와 같은지 봅니다.

### 첫 글 수집 요청하기

1. 맨 위의 검색 칸(URL 검사)에 글의 주소를 넣습니다.
2. "색인 생성 요청"을 누릅니다.

요청해도 바로 검색에 나오지는 않습니다. 언제 나오는지는 구글이 정합니다.

## 3. 네이버 서치어드바이저

화면의 이름은 네이버의 가이드를 보고 적었습니다. 등록 화면은 로그인해야 보여서 문서를 쓸 때는 직접 보지 못했습니다.

### 등록하고 확인용 파일 받기

1. https://searchadvisor.naver.com 에 네이버 계정으로 들어가 "웹마스터 도구"를 엽니다.
2. 사이트 등록에 `https://konglog.my`를 넣습니다.
3. 소유확인 화면에서 **"HTML 파일 업로드"**를 고르고 확인용 파일을 내려받습니다. 아직 "소유확인"은 누르지 않습니다.
4. 파일의 이름과 안의 내용을 봅니다. 이름은 `naver`로 시작하고 `.html`로 끝납니다. 내용은 한 줄입니다.

### Caddy가 답하게 하기

`infra/server/Caddyfile`의 아래 두 곳에 받은 이름과 내용을 그대로 넣습니다. 한 글자도 바꾸지 않습니다.

```
	@naver-verification path /<파일 이름>
	handle @naver-verification {
		header Content-Type "text/html; charset=utf-8"
		respond "<파일의 내용>"
	}
```

- 풀 리퀘스트로 올려 `main`에 합치면 배포가 Caddy를 다시 켜면서 적용됩니다. 그때 1초쯤 끊깁니다.
- 내려받은 파일 자체는 저장소에 넣지 않습니다. `Caddyfile`의 이 줄이 그 파일을 대신합니다.
- 이 줄은 **지우지 않습니다**. 네이버가 다시 확인할 때 없으면 주인 확인이 풀릴 수 있습니다.

배포가 끝나면 내 컴퓨터에서 봅니다.

```bash
curl -s https://konglog.my/<파일 이름>
curl -sI https://konglog.my/<파일 이름> | head -3
```

파일의 내용과 같은 한 줄, `200`과 `Content-Type: text/html; charset=utf-8`이 나오면 서치어드바이저의 화면에서 "소유확인"을 누릅니다.

### 사이트맵 내기

1. 등록한 사이트를 눌러 들어갑니다.
2. "요청" → "사이트맵 제출"에 `https://konglog.my/sitemap.xml`을 넣고 확인을 누릅니다.

### 첫 글 수집 요청하기

"요청" → "웹 페이지 수집"에 글의 주소를 넣습니다.

네이버의 가이드에는 수집까지 하루에서 몇 주가 걸릴 수 있고, 같은 주소를 날마다 다시 요청할 필요가 없다고 적혀 있습니다.

## 다시 할 때

| 언제 | 할 일 |
| --- | --- |
| 서버를 다시 만들었을 때 | 1번만 다시 합니다. `.env`를 새로 만들면 `BLOCK_SEARCH_ENGINES`가 `true`로 돌아가 있습니다. 구글의 TXT 레코드는 가비아에, 네이버의 파일은 `Caddyfile`에 있어서 그대로 남습니다 |
| 글을 새로 게시했을 때 | 할 일이 없습니다. 사이트맵에 저절로 들어가고 검색엔진이 사이트맵을 다시 읽습니다. 빨리 알리고 싶으면 수집 요청을 합니다 |
| 수집을 다시 막을 때 | 1번의 값을 `true`로 바꾸고 Caddy를 다시 만듭니다 |
| 도메인을 바꿀 때 | 새 도메인으로 2번과 3번을 처음부터 다시 합니다. 네이버의 파일 이름이 바뀌면 `Caddyfile`도 고칩니다 |

## 걸리는 곳

| 나온 것 | 볼 곳 |
| --- | --- |
| 1번 뒤에도 `X-Robots-Tag`가 나옴 | `.env`의 값이 정확히 `false`인지 봅니다. `False`나 뒤에 공백이 있으면 막힌 채로 있습니다. `restart`가 아니라 `up -d caddy`로 다시 만들었는지 봅니다 |
| 구글에서 확인이 안 됨 | `nslookup`에 값이 나오는지 먼저 봅니다. 호스트에 `konglog.my`까지 넣으면 `konglog.my.konglog.my`가 되어 나오지 않습니다 |
| 네이버의 파일 주소가 `404`이거나 블로그의 "페이지를 찾을 수 없음" 화면이 나옴 | `Caddyfile`의 이름이 받은 파일의 이름과 같은지, 배포가 끝났는지 봅니다 |

## 한 기록

2026-12-23에 했습니다.

1번은 서버에서 한 사람이 명령을 돌렸고, 내 컴퓨터에서 밖으로 확인했습니다.

| 본 것 | 결과 |
| --- | --- |
| 풀기 전 | 홈, 첫 글, `/api/ping`, 사이트맵, `robots.txt`, 없는 주소 모두 `X-Robots-Tag: noindex, nofollow` |
| 푼 뒤: 홈, 글 목록, 첫 글, 소개, `/api/ping`, `/api/posts`, 사이트맵, `robots.txt`, 없는 주소(404) | 모두 `X-Robots-Tag` 없음 |
| 첫 글 화면의 HTML | `robots` 메타 태그 없음 |
| 사이트맵 | 홈, `/posts`, `/about`, 첫 글의 네 주소 |
| `http://konglog.my/` | `308`로 `https://konglog.my/`에 넘깁니다 |

Caddy가 확인용 파일에 답하는 것은 내 컴퓨터(Docker Desktop)에서 먼저 확인했습니다. 서버와 같은 `Caddyfile`, 같은 이미지(`caddy:2.11`), 같은 메모리 상한(128MB)으로 Caddy를 띄우고, 뒤에는 받은 주소를 그대로 답하는 가짜 프론트엔드와 백엔드를 두었습니다. 파일 이름은 가짜(`naverPLACEHOLDER.html`)를 썼습니다.

| 연 주소 | 결과 |
| --- | --- |
| `/naverPLACEHOLDER.html` | `200`, `Content-Type: text/html; charset=utf-8`. 내용은 적은 한 줄 그대로 46바이트이고 끝에 줄바꿈이 붙지 않습니다 |
| 같은 주소에 `?x=1`을 붙임 | 같은 답 |
| `/naverOTHER.html`, `/naverPLACEHOLDER.htmlx`, `/naverPLACEHOLDER.html/` | 프론트엔드로 갑니다 |
| `/api/naverPLACEHOLDER.html` | 백엔드로 갑니다 |
| `/`, `/posts/abc`, `/sitemap.xml`, `/apix` | 전과 같이 프론트엔드로 갑니다 |
| `/api`, `/api/ping` | 전과 같이 백엔드로 갑니다 |
| `http://`로 연 확인용 파일 | `308`로 `https://`의 같은 주소에 넘깁니다 |
| `BLOCK_SEARCH_ENGINES=false`일 때 | 확인용 파일, `/`, `/api/ping` 모두 `X-Robots-Tag` 없음 |
| Caddy의 메모리 | 17.87MiB |

- 주소의 대소문자는 가리지 않습니다. `/NAVERPLACEHOLDER.HTML`도 같은 답을 합니다.
- 수집을 막아 둔 동안에는 확인용 파일에도 `X-Robots-Tag`가 붙습니다.

네이버에서 받은 진짜 이름을 넣고 같은 방법으로 한 번 더 띄웠습니다.

| 본 것 | 결과 |
| --- | --- |
| 확인용 파일의 주소 | `200`, `Content-Type: text/html; charset=utf-8`, 67바이트 |
| Caddy의 답과 네이버가 준 파일 | 바이트까지 같습니다(`cmp`). 네이버의 파일은 끝에 줄바꿈이 없는 한 줄입니다 |
| 가짜 이름(`/naverPLACEHOLDER.html`), `/`, `/sitemap.xml` | 프론트엔드로 갑니다 |
| `/api`, `/api/ping` | 백엔드로 갑니다 |

2번(구글)은 같은 날 한 사람이 했습니다.

| 한 일 | 결과 |
| --- | --- |
| 가비아에 TXT 레코드 넣기 | 값에는 `google-site-verification=`까지 함께 넣습니다. `nslookup -type=TXT konglog.my 8.8.8.8`에 값이 나왔습니다 |
| 서치 콘솔에서 확인 | 됐습니다 |
| 사이트맵 내기 | 상태가 "성공"으로 나왔습니다 |
| 첫 글의 색인 생성 요청 | 요청했습니다 |

3번(네이버)에서 겪은 것입니다.

- Caddy에 반영하기 전에 "소유확인"을 눌렀더니 아래가 나왔습니다. 풀 리퀘스트가 합쳐져 배포된 뒤에 눌러야 합니다.

  ```
  네이버 검색 로봇이 수집 시도하였으나 실패하였습니다.
  에러 메시지를 참고하여 서버 확인을 부탁드립니다.
  Status 404
  에러 메시지 정상적으로 데이터를 수신하지 못했습니다.
  ```

- 네이버의 화면에는 "HTML 확인 파일을 루트 디렉토리에 업로드합니다"라고 나옵니다. 우리 서버에는 파일을 두는 폴더가 없어서, Caddy가 그 주소에 답하는 것으로 대신했습니다.

풀 리퀘스트 #120이 합쳐져 배포된 뒤의 결과입니다. 배포 기록에 `Caddyfile이 바뀌어 Caddy를 다시 켠다.`가 나왔고, 화면과 `/api/ping`이 다시 답하기까지 20초쯤 걸렸다고 나왔습니다.

| 본 것 (내 컴퓨터에서 밖으로) | 결과 |
| --- | --- |
| `https://konglog.my/naver5907f2203c55a79023505ebc0013a76a.html` | `200`, `Content-Type: text/html; charset=utf-8`, 67바이트. 네이버가 준 파일과 바이트까지 같습니다 |
| 같은 주소를 `http://`로 | `308`로 `https://`의 같은 주소에 넘깁니다 |
| 다른 이름(`/naverPLACEHOLDER.html`) | 프론트엔드의 `404` |
| 홈, 첫 글, `/api/ping`, 사이트맵, `robots.txt` | 모두 `200`이고 `X-Robots-Tag` 없음 |

그 뒤 3번의 나머지를 한 사람이 했습니다.

| 한 일 | 결과 |
| --- | --- |
| 서치어드바이저에서 "소유확인" 다시 누르기 | 됐습니다 |
| 사이트맵 내기 | 냈고 목록에 보입니다 |
| 첫 글의 수집 요청 | 요청했습니다 |

확인하지 못한 것입니다.

- 검색 결과에 실제로 나오는 것. 언제 나오는지는 검색엔진이 정해서 기다리지 않았습니다.
- 네이버가 사이트맵을 읽은 결과. 제출한 날에는 목록에 보이는 것까지만 봤습니다.
- 구글과 네이버의 화면은 한 사람이 보고 알려 준 것입니다. 메뉴 이름이 이 문서와 다르다는 말은 없었습니다.

## 참고한 문서

2026-12-23에 확인했습니다.

- [구글: 사이트 소유권 확인](https://support.google.com/webmasters/answer/9008080?hl=ko)
- [구글: 서치 콘솔에 속성 추가](https://support.google.com/webmasters/answer/34592?hl=ko)
- [네이버: 사이트 등록 및 소유확인](https://searchadvisor.naver.com/guide/faq-start-register)
- [네이버: RSS 및 사이트맵 제출](https://searchadvisor.naver.com/guide/request-feed)
- [네이버: 수집요청 및 검색제외](https://searchadvisor.naver.com/guide/request-crawl)
