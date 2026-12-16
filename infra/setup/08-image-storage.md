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

문서로만 본 것입니다. 콘솔에서 실제로 되는지는 아래 순서를 해 보고 "한 기록"에 적습니다.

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

1. CloudFront에서 `konglog-images` 배포를 열고, "General" 탭의 "Alternate domain names"에서 "Add a domain"(또는 "Add domain")을 누릅니다.
2. `images.konglog.my`를 넣고 "Next"를 누릅니다.
3. 인증서(TLS certificate)가 없다고 나오면 "Create certificate"를 누릅니다. 지역은 콘솔이 알아서 미국 동부(`us-east-1`)로 합니다.
4. CNAME의 이름과 값이 나옵니다. 이 화면을 닫지 않습니다.
5. 다른 창에서 가비아의 DNS 설정을 열고 레코드를 추가합니다.

   | 칸 | 넣을 값 |
   | --- | --- |
   | 타입 | CNAME |
   | 호스트 | AWS가 준 이름에서 **끝의 `.konglog.my.`를 뺀 앞부분**. `_`로 시작하고 `.images`로 끝납니다 |
   | 값 | AWS가 준 값 그대로. `.acm-validations.aws.`로 끝나고, 맨 끝의 점까지 넣습니다 |
   | TTL | 600 |

6. 들어갔는지 내 컴퓨터에서 봅니다.

   ```bash
   nslookup -type=CNAME <AWS가 준 이름> 8.8.8.8
   ```

   `canonical name = ....acm-validations.aws`가 나오면 됩니다.
7. CloudFront 화면으로 돌아가 "Validate certificate"를 누릅니다. 확인되면 "Next"를 누르고 "Add domains"를 누릅니다.

- 호스트에 `konglog.my`까지 넣으면 `_....images.konglog.my.konglog.my`가 되어 확인되지 않습니다.
- 72시간 안에 확인되지 않으면 인증서를 다시 신청해야 합니다.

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

접속 키는 아직 만들지 않습니다. 값이 화면에 한 번만 나오는데, 서버에 넣을 환경 변수의 이름이 아직 정해지지 않았습니다.

## 5. 서버에 값 넣기

아직 적지 못했습니다. 백엔드가 환경 변수의 이름을 정하면(이슈 #111) 접속 키를 만들고 서버의 `.env`에 넣는 순서, 그 키로 지우기와 다른 버킷에 올리기가 거절되는지 보는 순서를 여기에 적습니다.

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

확인하지 못한 것입니다.

- 1번부터 4번까지의 콘솔 순서. 아직 하지 않았습니다.
- 서버에서 10MB 파일을 실제로 올리는 것. 업로드 API(이슈 #111)가 배포된 뒤에 볼 수 있습니다.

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
