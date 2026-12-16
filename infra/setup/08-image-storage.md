# 8. 이미지 보관과 전송

글에 넣을 이미지를 S3(AWS의 파일 보관소)에 두고, CloudFront(파일을 독자에게 전해 주는 AWS 서비스)로 `https://images.konglog.my`에서 열리게 하는 준비입니다. 한 번만 합니다. AWS 콘솔과 가비아 화면에서 하는 일은 사람이 직접 합니다.

```
올릴 때: 브라우저나 AI → konglog.my의 백엔드 → S3
볼 때:   독자 → images.konglog.my(CloudFront) → S3
```

이미지를 볼 때는 우리 서버를 거치지 않습니다. 서버를 바꿔도 이미지와 주소가 그대로 남습니다.

버킷 이름, 접속 키, 계정 번호는 어디에도 적지 않습니다. 대화, 이슈, 문서에 붙이지 않습니다. 명령에 필요한 곳은 `<이미지 버킷 이름>`처럼 적습니다.

## 정한 값

| 항목 | 값 |
| --- | --- |
| 보관하는 곳 | S3 버킷(파일을 담는 통) 하나. 비공개. 백업용 버킷과 따로 둡니다 |
| 버킷의 지역 | 시드니(`ap-southeast-2`). 서버와 같은 곳 |
| 지우는 규칙 | 걸지 않습니다. 본문에서 빠진 이미지도 남습니다 |
| 이미지 주소 | `https://images.konglog.my/<파일 경로>` |
| CloudFront 요금 방식 | 쓴 만큼 내는 방식(pay-as-you-go) |
| CloudFront의 WAF(공격 요청을 거르는 유료 기능) | 켜지 않습니다 |
| 인증서 | AWS Certificate Manager(ACM)의 무료 공개 인증서. 갱신은 AWS가 합니다 |
| 백엔드의 권한 | IAM 사용자 `konglog-image-upload`. 이미지 버킷에 올리기만 됩니다 |

정한 이유입니다.

- 버킷을 비공개로 두고 CloudFront만 읽게 합니다. 이미지가 열리는 주소가 하나뿐이라 주소가 섞이지 않고, S3에서 바로 내려받을 때의 전송 요금도 생기지 않습니다.
- 주소에 우리 도메인을 씁니다. 주소가 글 본문에 저장되어 나중에 바꾸기 어렵기 때문입니다(2026-12-16 결정).
- 백업용 버킷, 키와 나눕니다. 백엔드의 키가 새더라도 DB 백업에는 손댈 수 없습니다.
- 백엔드의 키로는 올리기만 됩니다. 이미지를 지우거나 목록을 볼 수 없습니다.

이 구성이 막지 못하는 것입니다.

- 백엔드의 키가 새면 같은 경로에 다른 파일을 올려 덮어쓸 수 있습니다. S3에서는 덮어쓰기도 올리기와 같은 권한입니다.
- 주소를 아는 사람은 누구나 이미지를 볼 수 있습니다. 초안에 넣은 이미지도 같습니다.
- 검색엔진 수집 차단(`X-Robots-Tag`)은 Caddy가 붙이는 것이라 이 주소에는 붙지 않습니다. 공개 전에는 이미지로 이어지는 글이 수집되지 않으므로 따로 막지 않습니다.

## 지금 AWS 플랜에서 되는지

2026-12-16에 AWS 문서로 확인했습니다. 우리 계정은 "Sign up for AWS (new)"로 만든 무료 플랜입니다.

| 무엇 | 되는지 | 근거 |
| --- | --- | --- |
| CloudFront, S3, ACM | 됩니다 | 무료 플랜에서 쓸 수 있는 서비스 목록에 있습니다 |
| 미국 동부(`us-east-1`)에 인증서 만들기 | 됩니다 | CloudFront용 인증서는 꼭 이 지역에 있어야 합니다. 우리 계정은 시드니에 묶여 있지만, 계정에 걸린 지역 제한 정책이 이 지역의 `acm`과 `cloudfront`를 예외로 둡니다 |
| CloudFront의 정액 요금제(월 0달러인 "Free" 포함) | 안 됩니다 | 무료 플랜 계정은 고를 수 없다고 적혀 있습니다. 이름이 같은 "Free"라 헷갈리기 쉽습니다 |
| CloudFront에 WAF 붙이기 | 안 됩니다 | 고른 지역 밖에 자원을 만드는 기능이라 쓸 수 없다고 적혀 있습니다 |

앞의 두 줄은 콘솔에서 실제로 됐습니다("한 기록"). 뒤의 두 줄은 문서로만 봤습니다.

## 요금

2026-12-16에 AWS의 요금표에서 확인했습니다. 부가세는 뺀 값입니다.

| 항목 | 요금 |
| --- | --- |
| S3에 보관 (시드니) | 1GB에 월 0.025달러 |
| S3에 올리기 | 1,000번에 0.0055달러 |
| CloudFront가 S3에서 읽기 | 10,000번에 0.0044달러. 전송 요금은 없음 |
| CloudFront가 독자에게 보내기 | 매달 1TB와 요청 1,000만 번까지 무료. 넘으면 한국 기준 1GB에 0.12달러, 10,000번에 0.012달러 |
| 공개 인증서 | 무료 |

- 글 100개에 500KB 이미지를 5장씩 넣으면 250MB이고, 보관 요금은 월 0.006달러쯤입니다. 1GB를 채워도 월 0.025달러입니다.
- 독자가 500KB 이미지를 한 달에 200만 번쯤 봐야 무료 전송량(1TB)을 넘습니다.
- 그래서 추가되는 유지비는 월 0.1달러 아래로 봅니다. 무료 플랜인 동안은 청구되지 않고 크레딧에서 빠집니다.
- 무료 전송량은 기간 제한이 없는 혜택(Always Free)이라 유료 플랜으로 바꾼 뒤에도 남습니다.

## 1. 이미지용 S3 버킷 만들기

AWS 콘솔에서 합니다. 이 문서의 메뉴 이름은 AWS 문서(영문)를 보고 적었고, 실제 화면과 조금 다를 수 있습니다.

1. 콘솔 위쪽의 검색 칸에서 `S3`를 찾아 들어갑니다.
2. "Create bucket"을 누릅니다. 지역이 "아시아 태평양(시드니) ap-southeast-2"인지 봅니다.
3. "Bucket name"에 `konglog-images-` 뒤에 아무 글자나 여덟 자쯤 붙여 넣습니다. 영문 소문자, 숫자, 하이픈만 쓰고, 점(`.`)은 쓰지 않습니다.
4. 나머지는 처음 값 그대로 둡니다. 아래와 같은지만 봅니다.

   | 항목 | 둘 값 |
   | --- | --- |
   | Object Ownership | "ACLs disabled" (Bucket owner enforced) |
   | Block Public Access settings for this bucket | "Block all public access"가 켜져 있음 (네 칸 모두) |
   | Bucket Versioning | "Disable" |
   | Default encryption | "Server-side encryption with Amazon S3 managed keys (SSE-S3)" |

5. "Create bucket"을 누릅니다.
6. 만든 버킷에 들어가 "Create folder"로 `test` 폴더를 만들고, 그 안에 아무 PNG 이미지나 `hello.png`라는 이름으로 올립니다. 확인에 쓸 시험 이미지입니다. 남이 봐도 되는 그림을 고릅니다.

- "Block all public access"는 끝까지 끄지 않습니다. CloudFront는 이것이 켜져 있어도 읽을 수 있습니다.
- 수명 주기 규칙(Lifecycle rule)은 걸지 않습니다. 백업용 버킷과 다른 점입니다.

## 2. CloudFront 만들기

1. 콘솔의 검색 칸에서 `CloudFront`를 찾아 들어가 "Create distribution"을 누릅니다. distribution(배포)은 CloudFront에서 주소 하나와 그 설정을 묶은 것입니다.
2. 요금제를 고르는 화면이 나오면 **"Pay as you go"**를 고릅니다. "Free"를 포함한 정액 요금제는 우리 계정에서 쓸 수 없습니다.
3. "Distribution name"에 `konglog-images`를 넣고 "Single website or app"을 고릅니다.
4. 도메인을 넣는 칸(Route 53)은 비워 두고 넘어갑니다. 우리 도메인은 가비아에 있어서 3번에서 따로 붙입니다.
5. "Origin type"(파일을 가져올 곳)에서 "Amazon S3"를 고르고, "Browse S3"에서 1번의 버킷을 고릅니다.
6. 설정은 권하는 값 그대로 둡니다.
   - "Allow private S3 bucket access to CloudFront"가 보이면 켜진 채로 둡니다. CloudFront만 이 버킷을 읽게 하는 설정(OAC)입니다.
   - "Use recommended origin settings", "Use recommended cache settings"를 고릅니다.
7. 보안 화면("Enable security protections")에서는 **"Do not enable security protections"**를 고릅니다. 켜는 쪽이 WAF이고, 켜면 다달이 요금이 붙습니다.
8. 내용을 보고 "Create distribution"을 누릅니다.

다 되면 배포의 "General" 탭에 `d`로 시작하고 `.cloudfront.net`으로 끝나는 주소(Distribution domain name)가 나옵니다. "Last modified"가 "Deploying"에서 날짜로 바뀔 때까지 기다립니다.

### 확인

브라우저에서 `https://<cloudfront.net 주소>/test/hello.png`를 엽니다. 시험 이미지가 보이면 됩니다.

`AccessDenied`가 나오면 버킷이 CloudFront를 허락하지 않은 것입니다. S3에서 버킷의 "Permissions" 탭을 열어 "Bucket policy"를 봅니다.

- `"Service": "cloudfront.amazonaws.com"`과 `"Action": "s3:GetObject"`가 들어 있어야 합니다. CloudFront가 만들면서 넣어 줍니다.
- 비어 있으면 CloudFront에서 배포의 "Origins" 탭 → 하나 고르고 "Edit" → "Copy policy"로 복사해 붙입니다.
- 이 내용에는 계정 번호와 버킷 이름이 들어 있습니다. 대화나 이슈에 붙이지 않습니다.

## 3. images.konglog.my로 연결하기

가비아의 DNS 설정에 줄(레코드)을 두 개 넣습니다. 둘 다 CNAME(이름을 다른 이름으로 이어 주는 레코드)입니다.

| 레코드 | 쓰임 |
| --- | --- |
| 확인용 | 도메인 주인이 맞다는 것을 AWS에 보여 줍니다. 인증서를 갱신할 때도 쓰므로 **지우지 않습니다** |
| 연결용 | `images.konglog.my`가 CloudFront를 가리키게 합니다 |

### 인증서 받기

1. 콘솔의 검색 칸에서 `Certificate Manager`를 찾아 들어갑니다.
2. 오른쪽 위의 지역을 **미국 동부(버지니아 북부) `us-east-1`**로 바꿉니다. 버킷은 시드니에 있지만 CloudFront용 인증서는 이 지역에 있어야 합니다. 시드니에서 만들면 CloudFront의 목록에 나오지 않습니다.
3. "인증서 요청"에서 "퍼블릭 인증서 요청"을 고르고 아래처럼 넣습니다.

   | 항목 | 값 |
   | --- | --- |
   | 완전히 정규화된 도메인 이름 | `images.konglog.my` |
   | 내보내기 허용 | 비활성화. 켜는 쪽은 유료이고 무료 플랜에서 쓸 수 없습니다 |
   | 검증 방법 | DNS 검증 |
   | 키 알고리즘 | RSA 2048 |

4. 만든 인증서를 열면 "도메인" 부분에 CNAME 이름과 값이 나옵니다.
5. 가비아의 DNS 설정에 레코드를 추가합니다.

   | 칸 | 넣을 값 |
   | --- | --- |
   | 타입 | CNAME |
   | 호스트 | CNAME 이름에서 **끝의 `.konglog.my.`를 뺀 앞부분**. `_`로 시작하고 `.images`로 끝납니다 |
   | 값 | CNAME 값 그대로. `.acm-validations.aws.`로 끝나고, 맨 끝의 점까지 넣습니다 |
   | TTL | 600 |

6. 들어갔는지 내 컴퓨터에서 봅니다. `cloudfront.net` 주소가 아니라 `_`로 시작하는 이름을 넣습니다.

   ```bash
   nslookup -type=CNAME <CNAME 이름> 8.8.8.8
   ```

   `canonical name = ....acm-validations.aws`가 나오면 됩니다.
7. 인증서의 상태가 "검증 대기 중"에서 "발급됨"으로 바뀔 때까지 기다립니다.

- 호스트에 `konglog.my`까지 넣으면 `_....images.konglog.my.konglog.my`가 되어 확인되지 않습니다.
- 72시간 안에 확인되지 않으면 인증서를 다시 신청해야 합니다.

### 배포에 도메인과 인증서 붙이기

CloudFront에서 `konglog-images` 배포를 열고 "일반" 탭의 설정에서 "편집"을 누릅니다. 두 칸을 채워 **한 번에** 저장합니다.

| 칸 | 값 |
| --- | --- |
| 대체 도메인 이름 | `images.konglog.my` |
| 사용자 정의 SSL 인증서 | 방금 발급된 인증서. 안 보이면 옆의 새로 고침을 누릅니다 |

지원되는 HTTP 버전의 HTTP/3는 켜지 않아도 됩니다. "마지막 수정"이 "배포 중"에서 날짜로 바뀌면 끝난 것입니다.

### 도메인 잇기

가비아에 레코드를 하나 더 넣습니다.

| 칸 | 넣을 값 |
| --- | --- |
| 타입 | CNAME |
| 호스트 | `images` |
| 값 | 2번의 `.cloudfront.net` 주소 끝에 점을 붙인 것. 앞의 `https://`는 넣지 않습니다 |
| TTL | 600 |

`konglog.my`의 A 레코드는 건드리지 않습니다. 블로그가 열리는 레코드입니다.

### 확인

내 컴퓨터에서 돌립니다. PowerShell에서는 `curl` 대신 `curl.exe`로 씁니다.

```bash
curl -sI https://images.konglog.my/test/hello.png
curl -sI http://images.konglog.my/test/hello.png
curl -sI https://images.konglog.my/
curl -sI https://<이미지 버킷 이름>.s3.ap-southeast-2.amazonaws.com/test/hello.png
```

| 줄 | 나와야 하는 것 |
| --- | --- |
| 1 | `200`과 `Content-Type: image/png` |
| 2 | `301`. `https://`로 넘깁니다 |
| 3 | `403`. 파일 목록이 보이면 안 됩니다 |
| 4 | `403`. S3 주소로는 열리지 않습니다 |

넷째 줄은 5번까지 마친 뒤라면 서버에서 버킷 이름을 적지 않고 볼 수 있습니다. 서버의 `~/konglog`에서 돌립니다.

```bash
curl -s -o /dev/null -w '%{http_code}\n' "https://$(sed -n 's/^IMAGE_S3_BUCKET=//p' infra/server/.env).s3.ap-southeast-2.amazonaws.com/test/hello.png"
```

없는 이미지의 주소도 `404`가 아니라 `403`입니다. CloudFront에 목록을 볼 권한이 없어서, S3가 "없다"와 "볼 수 없다"를 구분해 주지 않기 때문입니다.

## 4. 올리기 전용 사용자 만들기

1. 콘솔의 검색 칸에서 `IAM`을 찾아 들어가 "Users" → "Create user"를 누릅니다.
2. "User name"에 `konglog-image-upload`를 넣습니다. 콘솔에 로그인할 수 있게 하는 칸은 켜지 않습니다.
3. 권한 화면에서는 아무것도 고르지 않고 "Next" → "Create user"를 누릅니다.
4. 만든 사용자의 "Permissions" 탭에서 "Add permissions" → "Create inline policy" → "JSON"을 고르고, 들어 있는 내용을 지운 뒤 아래를 붙입니다. `<이미지 버킷 이름>`을 1번에서 만든 이름으로 바꿉니다.

   ```json
   {
     "Version": "2012-10-17",
     "Statement": [
       {
         "Sid": "UploadImagesOnly",
         "Effect": "Allow",
         "Action": "s3:PutObject",
         "Resource": "arn:aws:s3:::<이미지 버킷 이름>/*"
       }
     ]
   }
   ```

5. "Policy name"에 `upload-images-only`를 넣고 "Create policy"를 누릅니다.

적지 않은 것(받기, 목록 보기, 지우기, 다른 버킷)은 모두 거절됩니다. 백업용 사용자 `konglog-backup-upload`에 권한을 더하지 않고 따로 만듭니다.

접속 키는 다음 순서에서 만듭니다. 값이 화면에 한 번만 나오므로 서버에 넣을 준비를 하고 만듭니다.

## 5. 접속 키를 만들어 서버에 넣기

먼저 서버에 접속해 둡니다([2. Lightsail 서버](02-lightsail-server.md)의 "접속").

### 접속 키 만들기

1. IAM에서 `konglog-image-upload`의 "Security credentials"(보안 자격 증명) 탭을 열고 "Create access key"(액세스 키 만들기)를 누릅니다.
2. 쓰는 곳은 "Other"(기타)를 고르고, 설명에 `konglog server images`를 넣습니다.
3. 두 값이 나오면 화면을 그대로 둡니다. ".csv 파일"로 내려받지 않습니다.

### 서버에 넣기

아래 명령을 돌리면 이름을 하나씩 물어봅니다. 그때마다 값을 붙여 넣고 Enter를 누릅니다. 붙여 넣은 값은 화면에 보이지 않고 명령 기록에도 남지 않습니다.

```bash
cd ~/konglog
sed -i '/^IMAGE_S3_/d' infra/server/.env
printf '\n' >> infra/server/.env
```

```bash
for n in IMAGE_S3_BUCKET IMAGE_S3_ACCESS_KEY IMAGE_S3_SECRET_KEY; do read -rsp "$n: " v; echo; printf '%s=%s\n' "$n" "${v//[[:space:]]/}" >> infra/server/.env; done; unset v
```

| 묻는 이름 | 넣을 값 |
| --- | --- |
| `IMAGE_S3_BUCKET` | 1번에서 만든 버킷 이름 |
| `IMAGE_S3_ACCESS_KEY` | "Access key"(액세스 키) |
| `IMAGE_S3_SECRET_KEY` | "Secret access key"(비밀 액세스 키) |

- 둘째 덩어리는 **따로** 돌립니다. 뒤에 다른 명령을 이어 붙이면 그 명령이 값으로 들어갈 수 있습니다.
- `>>`는 꼭 두 개입니다. 하나만 쓰면 DB 비밀번호까지 `.env`의 다른 값이 모두 지워집니다.

모양이 맞게 들어갔는지 봅니다. `3`이 나오면 됩니다.

```bash
grep -cE '^IMAGE_S3_(BUCKET=[a-z0-9-]{3,63}|ACCESS_KEY=[A-Z0-9]{20}|SECRET_KEY=[A-Za-z0-9/+]{40})$' infra/server/.env
```

`3`이 아니면 "서버에 넣기"를 처음부터 다시 합니다. 맞으면 AWS의 키 화면을 닫습니다.

### 키가 올리기만 되는지 보기

서버의 `~/konglog`에서 통째로 붙여 넣습니다. AWS의 오류 메시지에는 계정 번호와 버킷 이름이 들어 있어서, 오류의 이름만 나오게 했습니다.

```bash
(
  env_of() { sed -n "s/^$2=//p" "infra/server/$1"; }
  export AWS_DEFAULT_REGION=ap-southeast-2
  export AWS_ACCESS_KEY_ID="$(env_of .env IMAGE_S3_ACCESS_KEY)" AWS_SECRET_ACCESS_KEY="$(env_of .env IMAGE_S3_SECRET_KEY)"
  export IMAGES="$(env_of .env IMAGE_S3_BUCKET)" BACKUP="$(env_of backup.env BACKUP_BUCKET)"
  docker run --rm -e AWS_DEFAULT_REGION -e AWS_ACCESS_KEY_ID -e AWS_SECRET_ACCESS_KEY -e IMAGES -e BACKUP --entrypoint sh amazon/aws-cli:2.43.3 -c '
      try() { name=$1; shift; if out=$("$@" 2>&1); then echo "$name: 됨"; else echo "$name: $(echo "$out" | grep -oE "\([A-Za-z0-9]+\)" | head -1)"; fi; }
      echo check > /tmp/f
      try "이미지 버킷에 올리기" aws s3api put-object --bucket "$IMAGES" --key test/key-check.txt --body /tmp/f
      try "이미지 지우기" aws s3api delete-object --bucket "$IMAGES" --key test/key-check.txt
      try "이미지 받기" aws s3api get-object --bucket "$IMAGES" --key test/key-check.txt /tmp/g
      try "이미지 목록 보기" aws s3api list-objects-v2 --bucket "$IMAGES"
      try "백업 버킷에 올리기" aws s3api put-object --bucket "$BACKUP" --key test/key-check.txt --body /tmp/f
    '
)
```

이렇게 나와야 합니다.

```
이미지 버킷에 올리기: 됨
이미지 지우기: (AccessDenied)
이미지 받기: (AccessDenied)
이미지 목록 보기: (AccessDenied)
백업 버킷에 올리기: (AccessDenied)
```

### 백엔드에 적용하기

- 이 변수를 처음 넣을 때(이슈 #110): 풀 리퀘스트를 합치면 배포가 백엔드를 다시 만들면서 적용됩니다.
- 그 뒤에 넣거나 바꿀 때: 서버에서 아래를 돌립니다. 백엔드가 뜨는 동안(30초쯤) API가 답하지 않습니다.

  ```bash
  docker compose -f infra/server/compose.yaml up -d backend
  ```

백엔드가 값을 받았는지 봅니다. 네 줄 모두 `있음`이어야 합니다.

```bash
docker compose -f infra/server/compose.yaml exec -T backend sh -c 'for n in IMAGE_S3_BUCKET IMAGE_S3_REGION IMAGE_S3_ACCESS_KEY IMAGE_S3_SECRET_KEY; do [ -n "$(printenv $n)" ] && echo "$n: 있음" || echo "$n: 없음"; done'
```

확인이 다 끝나면 콘솔에서 이미지 버킷의 `test` 폴더를 지웁니다.

## 키를 바꿀 때

키가 샜거나 서버를 다시 만들었을 때 합니다.

1. IAM에서 새 키를 만들어 5번대로 넣고 백엔드에 적용합니다.
2. 업로드가 되는지 본 뒤 옛 키를 지웁니다("Deactivate" → "Delete"). 샌 키라면 먼저 "Deactivate"부터 합니다. 그동안 업로드만 안 되고, 이미 올린 이미지는 그대로 보입니다.

## 걸리는 곳

| 나온 것 | 볼 곳 |
| --- | --- |
| CloudFront 주소에서 `AccessDenied` | 파일이 S3에 없을 때도 이렇게 나옵니다. `test/hello.png`를 올렸는지, 이름이 `hello.png.png`가 아닌지 먼저 봅니다. 그다음 버킷 정책을 봅니다 |
| `The certificate that is attached to your distribution doesn't cover the alternate domain name (CNAME) that you're trying to add.` | 대체 도메인 이름만 넣고 인증서를 고르지 않았거나, 인증서의 도메인이 `images.konglog.my`가 아닙니다. 지역 문제가 아닙니다 |
| `https://images.konglog.my`에서 인증서 오류 | 배포에 도메인과 인증서를 아직 붙이지 않았거나 "배포 중"입니다 |
| `docker: 'docker run' requires at least 1 argument`, `--entrypoint: command not found` | 붙여 넣을 때 줄 사이에 빈 줄이 끼어 줄 끝의 `\`로 이은 명령이 끊긴 것입니다. 지금 명령은 `\`를 쓰지 않아 빈 줄이 끼어도 돌아갑니다 |
| 업로드가 503(`IMAGE_STORAGE_NOT_CONFIGURED`) | 백엔드의 로그에 `이미지용 S3 설정값이 없다: [...]`로 빠진 이름이 나옵니다. 5번을 다시 합니다 |
| 업로드가 502(`IMAGE_UPLOAD_FAILED`) | S3가 거절했거나 닿지 않았습니다. 키, 버킷 이름, 4번의 권한을 봅니다. 이유는 백엔드의 로그에 있습니다 |

## 한 기록

2026-12-16에 Caddy가 10MB 파일을 막지 않는지 내 컴퓨터(Docker Desktop)에서 확인했습니다. 서버와 같은 `Caddyfile`, 같은 이미지(`caddy:2.11`), 같은 메모리 상한(128MB)으로 Caddy를 띄우고, 뒤에는 받은 크기를 그대로 답하는 가짜 백엔드를 두었습니다.

| `/api`로 보낸 파일 | 결과 |
| --- | --- |
| 1MB, 10MB, 11MB, 50MB | 모두 `200`. 보낸 크기와 백엔드가 받은 크기가 같습니다 |
| 10MB 여덟 개를 한꺼번에 | 모두 `200` |
| Caddy의 메모리 | 보내기 전 16.05MiB, 보낸 뒤 17.2MiB |

- Caddy에는 요청 크기의 상한이 없습니다. `Caddyfile`은 고치지 않습니다. 10MB가 넘는 파일은 백엔드가 거절합니다.
- 파일을 모아 두지 않고 흘려보내서 Caddy의 메모리는 거의 늘지 않았습니다.
- 파일을 보내면 이름 같은 정보가 함께 붙어 요청은 파일보다 조금 큽니다. 10MB(10,485,760바이트) 파일의 요청은 10,485,971바이트였습니다.

같은 날 1번부터 3번까지를 AWS 콘솔과 가비아에서 한 사람이 했고, 밖에서 확인했습니다.

| 본 것 | 결과 |
| --- | --- |
| `https://images.konglog.my/test/hello.png` | `200`, `Content-Type: image/png` |
| 응답한 곳 | 서울(`X-Amz-Cf-Pop: ICN57-P4`). 두 번째부터 `X-Cache: Hit from cloudfront`로, 시드니까지 가지 않습니다 |
| `http://` | `301`로 `https://`에 넘깁니다 |
| `https://images.konglog.my/`, 없는 이미지 | `403` |
| 이 주소로 `PUT`, `DELETE` | `403` |
| S3 주소로 시험 이미지 열기 (서버에서 돌림) | `403` |
| 인증서 | Amazon이 발급. `images.konglog.my`만 들어 있고 2027-07-02까지입니다 |
| 블로그(`konglog.my`) | 그대로 `200` |

- 무료 플랜 계정에서 CloudFront를 만들고, 미국 동부에 인증서를 만드는 것이 실제로 됐습니다.
- 인증서를 붙이다가 "걸리는 곳"의 `doesn't cover` 오류가 났습니다. 지역이 틀린 줄 알고 버지니아 북부의 인증서를 지웠다가 같은 곳에 다시 만들었습니다. 처음 오류의 원인은 확인하지 못했습니다.

4번과 5번의 "키가 올리기만 되는지 보기"까지도 같은 날 했습니다. 서버에서 진짜 키로 돌린 결과입니다.

| 한 일 | 결과 |
| --- | --- |
| 이미지 버킷에 올리기 | 됨 |
| 이미지 지우기, 받기, 목록 보기 | `AccessDenied` |
| 백업 버킷에 올리기 | `AccessDenied` |

환경 변수는 내 컴퓨터에서 서버용 구성을 다른 이름으로 띄워 확인했습니다. 백엔드는 이슈 #111의 브랜치(`3baf0a7`)로 만든 이미지입니다.

| 무엇을 | 결과 |
| --- | --- |
| `.env`에 이름이 없을 때 | 네 컨테이너가 모두 뜹니다. 업로드는 503입니다 |
| 5번의 명령으로 가짜 값을 넣었을 때 | 백엔드가 네 값을 받습니다. S3가 가짜 키를 거절해 업로드는 502입니다 |
| 9.9MB, 10.9MB, 39MB 이미지 | 9.9MB는 S3에 보내는 데까지 가고, 나머지 둘은 413입니다. Caddy가 먼저 막지 않습니다 |
| 컨테이너의 로그에 키가 남는지 | 0줄 |
| 메모리 | 백엔드 417.6MiB(상한 640MiB), Caddy 17.3MiB |

확인하지 못한 것입니다.

- 서버의 백엔드가 값을 받는 것. 풀 리퀘스트가 합쳐져 배포된 뒤에 봅니다.
- 서버에서 이미지를 실제로 올리는 것. 업로드 API(이슈 #111)가 배포된 뒤에 볼 수 있습니다.

## 참고한 문서

2026-12-16에 확인했습니다.

- [무료 플랜에서 쓸 수 있는 서비스](https://docs.aws.amazon.com/accounts/latest/reference/supported-services-sign-up-new.html)
- [계정의 지역과 예외](https://docs.aws.amazon.com/accounts/latest/reference/project-regions.html)
- [계정에 걸린 제한 정책의 원문](https://docs.aws.amazon.com/accounts/latest/reference/scps-and-rcps-for-projects.html)
- [CloudFront 정액 요금제의 조건](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/flat-rate-pricing-plan.html)
- [CloudFront 배포 만들기](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/distribution-web-creating-console.html)
- [배포에 도메인 붙이기](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/add-domain-existing-distribution.html)
- [비공개 S3 버킷을 CloudFront만 읽게 하기](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/private-content-restricting-access-to-s3.html)
- [CloudFront용 인증서의 조건](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/cnames-and-https-requirements.html)
- [ACM의 DNS 확인](https://docs.aws.amazon.com/acm/latest/userguide/dns-validation.html)
- [CloudFront 요금](https://aws.amazon.com/cloudfront/pricing/pay-as-you-go/)
- [AWS 요금표(S3, 시드니)](https://pricing.us-east-1.amazonaws.com/offers/v1.0/aws/AmazonS3/current/ap-southeast-2/index.json)
