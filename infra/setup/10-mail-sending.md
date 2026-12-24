# 10. 메일 발송 준비

회원에게 메일을 보낼 준비입니다. 가입 인증 메일과 비밀번호 재설정 메일을 Amazon SES(AWS의 메일 발송 서비스)로 보냅니다. 한 번만 합니다. AWS 콘솔과 가비아 화면에서 하는 일, 서버에 값을 넣는 일은 사람이 직접 합니다.

여기서 하는 것은 보낼 수 있는 상태를 만드는 데까지입니다. 메일을 실제로 보내는 코드와 백엔드에 넘길 환경 변수는 이메일 가입을 만드는 이슈에서 정합니다.

접속 키, 계정 번호, 시험에 쓴 메일 주소는 어디에도 적지 않습니다. 대화, 이슈, 문서에 붙이지 않습니다.

## 정한 값

| 항목 | 값 |
| --- | --- |
| 리전(AWS의 지역) | 시드니(`ap-southeast-2`). 서버와 같은 곳 |
| 보내는 주소 | `no-reply@konglog.my` |
| SES에 등록하는 단위 | 도메인 `konglog.my`. 주소를 하나씩 등록하지 않습니다 |
| DKIM(메일에 붙이는 전자 서명) | Easy DKIM, 2048비트. 열쇠는 AWS가 만들고 바꿉니다 |
| 반송 주소의 도메인(MAIL FROM) | `mail.konglog.my` |
| 반송 주소의 MX 레코드가 깨졌을 때 | Amazon의 기본 도메인으로 보냅니다("Use default MAIL FROM domain") |
| DMARC(검사에 실패한 메일을 어떻게 할지 알리는 규칙) | `p=none`. 실패해도 그대로 받게 둡니다 |
| 반송과 스팸 신고의 처리 | 계정의 발송 금지 목록(suppression list). 한 번 반송되거나 신고한 주소로는 SES가 다시 보내지 않습니다 |
| 백엔드의 권한 | IAM 사용자 `konglog-mail-send`. `no-reply@konglog.my`로 메일 보내기만 됩니다 |
| 접속 키를 두는 곳 | 서버의 `.env`에 `MAIL_SES_ACCESS_KEY`, `MAIL_SES_SECRET_KEY`. 임시 이름입니다 |

정한 이유입니다(2026-12-24 결정).

- 리전은 시드니만 고를 수 있습니다. 이 계정은 고른 지역 밖의 서비스를 막아 두었고, SES는 예외가 아닙니다("지금 AWS 플랜에서 되는지").
- 도메인을 등록하면 그 도메인의 어느 주소로든 보낼 수 있습니다. 주소마다 확인 메일을 받지 않아도 됩니다.
- 반송 주소의 도메인을 따로 둡니다. SPF(이 도메인의 메일을 보내도 되는 서버 목록)는 화면에 보이는 보내는 사람이 아니라 반송 주소의 도메인을 검사합니다. 두지 않으면 반송 주소가 `amazonses.com`이 되어, SPF가 우리 도메인이 아니라 Amazon의 도메인으로 통과합니다.
- MX 레코드가 깨졌을 때 메일을 거절하지 않고 기본 도메인으로 보냅니다. 거절하면 가입 인증 메일이 나가지 않아 가입이 막힙니다. 기본 도메인으로 나가도 DKIM은 우리 도메인으로 통과합니다.
- DMARC는 `p=none`으로 시작합니다. 설정이 잘못됐을 때 우리 메일이 스팸함으로 가거나 거절되는 일을 피하려는 것입니다. 실제 메일이 한동안 문제없이 나간 뒤에 올릴지 정합니다.
- DMARC의 결과 보고를 받는 주소(`rua`)는 넣지 않습니다. `konglog.my`에는 메일을 받는 곳이 없고, 다른 주소를 넣으면 그 주소가 DNS에 공개됩니다.
- 백업용, 이미지용 키와 나눕니다. 이 키가 새더라도 S3에는 손댈 수 없고, 다른 키가 새더라도 메일을 보낼 수 없습니다.
- 접속 키는 화면에 한 번만 나와서 만든 자리에서 서버에 넣어 둡니다. 백엔드에 넘기지는 않습니다(`compose.yaml`은 바꾸지 않았습니다). 이름은 이메일 가입 이슈에서 백엔드와 정할 때 바뀔 수 있습니다.

이 구성이 막지 못하는 것입니다.

- 키가 새면 `no-reply@konglog.my`의 이름으로 아무에게나 메일을 보낼 수 있습니다. 받는 사람은 권한으로 묶지 않았습니다. 가입하는 사람의 주소를 미리 알 수 없기 때문입니다.
- DMARC가 `p=none`인 동안에는 남이 `konglog.my` 주소를 사칭해 보낸 메일을 받는 쪽이 거절하지 않습니다.

## 가비아에 레코드를 넣는 이유

메일에는 보내는 사람을 확인하는 장치가 없습니다. 누구든 보내는 사람 칸에 `no-reply@konglog.my`를 적어 보낼 수 있습니다. 그래서 받는 쪽 서버는 메일이 오면 `konglog.my`의 DNS를 찾아보고 진짜인지 판단합니다. DNS는 도메인 주인만 고칠 수 있고, 우리 DNS는 가비아에 있습니다.

| 레코드 | 하는 일 | 없으면 |
| --- | --- | --- |
| CNAME 3개 (DKIM) | AWS에 도메인 주인임을 보여 주고, 받는 쪽이 메일의 서명을 확인할 열쇠를 알려 줍니다 | SES에서 `konglog.my` 주소로 보낼 수 없습니다 |
| `mail`의 MX 1개, TXT 1개 (SPF) | "이 도메인의 메일은 Amazon SES 서버가 보내도 된다"고 알립니다. MX는 반송된 메일이 SES로 돌아가게 합니다 | 보내지기는 하지만 SPF가 Amazon의 도메인으로 통과합니다 |
| `_dmarc`의 TXT 1개 (DMARC) | 위 두 검사에 모두 실패한 메일을 어떻게 할지 알립니다 | 보내지기는 하지만 스팸으로 분류될 가능성이 커집니다 |

꼭 있어야 하는 것은 CNAME 3개입니다. 나머지 셋도 함께 넣습니다(2026-12-24 결정). 가입 인증 메일이 스팸함에 들어가면 가입이 막히기 때문입니다.

Gmail은 SPF와 DKIM 가운데 하나도 없는 메일을 스팸으로 분류하거나 거절할 수 있다고 안내합니다(구글의 발신자 가이드, 2026-12-24 확인). 하루 5,000통 넘게 보내는 곳에는 둘 다와 DMARC까지 요구합니다. 우리는 그만큼 보내지 않지만 같은 기준에 맞춰 둡니다.

## 지금 AWS 플랜에서 되는지

2026-12-24에 AWS 문서로 확인했습니다. 우리 계정은 "Sign up for AWS (new)"로 만든 무료 플랜입니다.

| 무엇 | 되는지 | 근거 |
| --- | --- | --- |
| SES 쓰기 | 됩니다 | 무료 플랜에서 쓸 수 있는 서비스 목록에 있습니다. "deliverability dashboard"(유료 분석 기능)만 안 된다고 적혀 있고, 우리는 쓰지 않습니다 |
| 시드니에서 보내기 | 됩니다 | SES의 발송 주소 목록에 `ap-southeast-2`가 있습니다 |
| 다른 리전에서 보내기 | 안 됩니다 | 계정에 걸린 지역 제한 정책이 고른 지역 밖의 요청을 막고, 예외 목록에 `ses`가 없습니다 |
| 발송 제한 해제 신청 | 확인하지 못했습니다 | 무료 플랜 계정이 신청할 수 있는지는 문서에 없습니다. 신청한 결과를 "한 기록"에 적습니다 |

SES는 처음에 발송 제한이 걸린 상태(sandbox)로 시작합니다.

| 제한 | 값 |
| --- | --- |
| 받는 사람 | SES에 미리 등록해 확인한 주소와 SES의 시험용 주소로만 보낼 수 있습니다 |
| 하루에 | 200통 |
| 1초에 | 1통 |

- 제한은 리전마다 따로입니다. 시드니에서 신청합니다.
- 신청하면 AWS가 96시간 안에 첫 답을 준다고 적혀 있습니다.
- 풀린 뒤의 한도는 문서에 없습니다. 승인되면 콘솔에 나온 값을 "한 기록"에 적습니다.

## 요금

2026-12-24에 SES의 요금표에서 확인했습니다. 부가세는 뺀 값입니다.

| 항목 | 요금 |
| --- | --- |
| 메일 보내기 | 1,000통에 0.16달러 (Essentials 요금제) |
| 다달이 내는 고정 요금 | 없음 |
| 첨부 파일 | 1GB에 0.12달러. 우리 메일에는 첨부가 없습니다 |
| 도메인 등록, DKIM, 발송 금지 목록 | 요금표에 따로 나오지 않습니다 |

- 요금표의 각주에는 2026-07-21부터 SES를 처음 쓰는 계정이 Essentials 요금제로 시작한다고 적혀 있습니다. 우리 계정이 실제로 어느 요금제인지는 콘솔에서 보지 못했습니다. 요금표에는 1,000통에 0.10달러인 방식도 함께 나옵니다.
- 가입 인증과 비밀번호 재설정을 합쳐 한 달에 1,000통을 보내도 0.16달러입니다. 무료 플랜인 동안은 청구되지 않고 크레딧에서 빠집니다.
- 시드니의 요금이 다른 리전과 같은지는 요금표에 나오지 않습니다.
- 매달 얼마까지 무료라는 혜택은 요금표에 없습니다. 크레딧을 SES에 쓸 수 있다고만 적혀 있습니다.
- SES 콘솔에는 요금이 더 붙는 기능이 있습니다. 전용 IP(Dedicated IP)와 Virtual Deliverability Manager입니다. 켜지 않습니다.

## 1. SES에 도메인 등록하기

AWS 콘솔에서 합니다. 메뉴와 칸의 이름은 AWS 문서(영문)를 보고 적었고, 문서에 나오지 않는 것은 기억으로 적었습니다. 실제 화면과 다른 곳은 "한 기록"에 적습니다. 2026-12-24에 할 때는 콘솔이 한국어로 나왔습니다. 그때 확인한 한국어 이름은 해당 자리에 함께 적었고, 나머지는 영문 이름 그대로입니다.

1. 콘솔 위쪽의 검색 칸에서 `SES`를 찾아 "Amazon Simple Email Service"에 들어갑니다.
2. 오른쪽 위의 지역이 "아시아 태평양(시드니) ap-southeast-2"인지 봅니다.
3. 처음 들어가면 설정을 안내하는 화면이 나올 수 있습니다. 그 화면에서 진행하지 않고, 왼쪽 메뉴의 "Configuration" → "Identities"로 갑니다. 안내 화면에 "Virtual Deliverability Manager"를 켜는 칸이 보이면 켜지 않습니다.
4. "Create identity"를 누르고 아래처럼 넣습니다.

   | 칸 | 값 |
   | --- | --- |
   | Identity type | "Domain" |
   | Domain | `konglog.my`. `www`나 `https://`를 붙이지 않습니다 |
   | Use a custom MAIL FROM domain | 켭니다 |
   | MAIL FROM domain | `mail`. 뒤에 `.konglog.my`가 이미 붙어 있으면 `mail`만 넣습니다 |
   | Behavior on MX failure | "Use default MAIL FROM domain" |
   | Advanced DKIM settings → Identity type | "Easy DKIM" |
   | DKIM signing key length | "RSA_2048_BIT" |
   | Publish DNS records to Route53 | 끕니다. 칸이 없으면 넘어갑니다. 우리 DNS는 가비아에 있습니다 |
   | DKIM signatures | "Enabled"가 켜져 있음 |

5. "Create identity"를 누릅니다.

만들어진 도메인의 화면에 가비아에 넣을 레코드가 나옵니다. 이 화면을 열어 둔 채로 2번을 합니다.

| 화면의 부분 | 나오는 레코드 |
| --- | --- |
| "DomainKeys Identified Mail (DKIM)"의 "Publish DNS records" | CNAME 3개 |
| "Custom MAIL FROM domain"의 "Publish DNS records" | MX 1개, TXT 1개 |

레코드의 이름과 값은 비밀 값이 아닙니다. 넣고 나면 누구나 DNS에서 볼 수 있습니다.

## 2. 가비아에 레코드 여섯 개 넣기

가비아의 DNS 설정에서 합니다. 값은 이 문서가 아니라 SES 화면에 나온 것을 복사해 넣습니다.

`konglog.my`의 A 레코드, `images`의 CNAME, `@`의 TXT(구글의 주인 확인)는 건드리지 않습니다.

### DKIM: CNAME 3개

SES 화면의 CNAME 세 줄을 하나씩 넣습니다.

| 칸 | 넣을 값 |
| --- | --- |
| 타입 | CNAME |
| 호스트 | SES 화면의 이름에서 **끝의 `.konglog.my`를 뺀 앞부분**. `._domainkey`로 끝납니다 |
| 값 | SES 화면의 값 끝에 점(`.`)을 붙인 것. `amazonses.com.`으로 끝납니다 |
| TTL | 600 |

- 호스트에 `konglog.my`까지 넣으면 `...._domainkey.konglog.my.konglog.my`가 되어 확인되지 않습니다.
- 이름의 앞에 밑줄(`_`)을 더 붙이지 않습니다.
- 세 레코드는 **지우지 않습니다**. 지우면 서명을 확인할 수 없게 되고 도메인 확인도 풀립니다.

### 반송 주소: MX 1개, TXT 1개

| 칸 | MX | TXT |
| --- | --- | --- |
| 타입 | MX | TXT |
| 호스트 | `mail` | `mail` |
| 값 | `feedback-smtp.ap-southeast-2.amazonses.com.` (끝에 점) | `v=spf1 include:amazonses.com ~all` |
| 우선순위 | `10` | 없음 |
| TTL | 600 | 600 |

- SES 화면에는 MX의 값이 `10 feedback-smtp.ap-southeast-2.amazonses.com`처럼 숫자와 함께 나옵니다. 가비아에 우선순위 칸이 따로 있으면 숫자는 그 칸에, 나머지는 값 칸에 넣습니다.
- `mail`의 MX는 이것 하나만 둡니다. 둘 이상이면 SES가 실패로 봅니다.
- TXT의 값에는 따옴표를 붙이지 않고 넣습니다. 구글의 주인 확인용 TXT를 넣을 때 그렇게 했습니다([9. 검색엔진 등록](09-search-engine-registration.md)). 아래 확인에서 값이 나오지 않으면 따옴표를 붙여 다시 넣어 봅니다.
- `@`(konglog.my 자체)에는 SPF 레코드를 넣지 않습니다. 반송 주소의 도메인이 `mail.konglog.my`라서 받는 쪽은 거기만 봅니다.

### DMARC: TXT 1개

| 칸 | 넣을 값 |
| --- | --- |
| 타입 | TXT |
| 호스트 | `_dmarc` |
| 값 | `v=DMARC1; p=none` |
| TTL | 600 |

이 레코드는 SES 화면에 나오지 않습니다. 위 값을 그대로 넣습니다.

### 들어갔는지 보기

내 컴퓨터에서 돌립니다. 첫 줄의 `<CNAME 이름>`에는 SES 화면의 이름을 `.konglog.my`까지 통째로 넣고, 세 개를 하나씩 봅니다.

```bash
nslookup -type=CNAME <CNAME 이름> 8.8.8.8
nslookup -type=MX mail.konglog.my 8.8.8.8
nslookup -type=TXT mail.konglog.my 8.8.8.8
nslookup -type=TXT _dmarc.konglog.my 8.8.8.8
```

| 줄 | 나와야 하는 것 |
| --- | --- |
| 1 | `canonical name = ....amazonses.com` |
| 2 | `MX preference = 10, mail exchanger = feedback-smtp.ap-southeast-2.amazonses.com` |
| 3 | `"v=spf1 include:amazonses.com ~all"` |
| 4 | `"v=DMARC1; p=none"` |

### SES가 확인할 때까지 기다리기

SES의 도메인 화면을 새로 고칩니다. 세 곳이 아래처럼 바뀌면 끝난 것입니다.

| 화면의 부분 | 되어야 하는 상태 |
| --- | --- |
| "Identity status" | "Verified" (한국어 화면에서는 "확인됨") |
| "DKIM configuration" | "Successful" (한국어 화면에서는 "성공") |
| "MAIL FROM configuration" | "Successful" (한국어 화면에서는 "성공") |

- 레코드가 보이면 SES가 스스로 확인합니다. 누를 것은 없습니다.
- 반송 주소의 MX는 72시간 안에 확인되지 않으면 실패로 바뀝니다. 그러면 레코드를 고친 뒤 도메인 화면의 "Custom MAIL FROM domain"에서 "Edit"로 다시 저장합니다.

## 3. 발송 금지 목록이 켜져 있는지 보기

반송(없는 주소라서 돌아옴)과 스팸 신고가 쌓이면 AWS가 계정의 발송을 멈출 수 있습니다. 발송 금지 목록은 한 번 반송되거나 신고한 주소를 적어 두고, 그 주소로는 다시 보내지 않게 하는 SES의 기능입니다.

1. SES 왼쪽 메뉴의 "Configuration" → "Suppression list"로 갑니다.
2. "Account-level settings"에서 "Suppression list"가 "Enabled"이고, "Suppression reasons"에 반송(Bounces)과 신고(Complaints)가 둘 다 있는지 봅니다.
3. 아니면 "Edit"를 눌러 "Enabled"를 켜고 둘 다 고른 뒤 "Save changes"를 누릅니다.

한국어 화면에서는 "Enabled"가 "활성화됨", 이유가 "반송 및 수신 거부"로 나옵니다. "수신 거부"가 신고(Complaints)입니다.

- 2019-11-25 뒤에 SES를 쓰기 시작한 계정은 처음부터 둘 다 켜져 있다고 AWS 문서에 적혀 있습니다. 보기만 하면 됩니다.
- 목록에 있는 주소로 보내면 SES는 받았다고 답하고 실제로는 보내지 않습니다. 하루 한도에서는 한 통으로 셉니다.
- 반송과 신고의 비율은 왼쪽 메뉴의 "Reputation metrics"에서 봅니다.

## 4. 시험 메일 보내기

발송 제한이 걸린 동안에는 받는 주소도 SES에 등록해야 합니다. 내가 쓰는 메일 주소 하나를 등록해 그리로 보냅니다. Gmail 주소면 검사 결과를 보기 쉽습니다.

### 받을 주소 등록하기

1. "Configuration" → "Identities" → "Create identity"를 누릅니다.
2. "Identity type"에서 "Email address"를 고르고 내 메일 주소를 넣은 뒤 "Create identity"를 누릅니다. 아래의 "기본 구성 세트 할당"(Assign a default configuration set)과 "테넌트에 할당"은 체크하지 않습니다. 둘 다 쓰지 않는 기능입니다.
3. 5분 안에 AWS가 보낸 확인 메일이 옵니다. 제목은 "Amazon Web Services - Email Address Verification Request in region ..."입니다. 메일의 링크를 누릅니다. 링크는 24시간 뒤에 만료됩니다.
4. 목록에서 그 주소의 "Identity status"가 "Verified"인지 봅니다.

- 주소는 발송 금지 목록에 넣는 것이 아닙니다. 금지 목록에 넣으면 그 주소로 메일이 가지 않습니다. `konglog.my`를 등록한 "Identities"에서 하나 더 만드는 것입니다.
- 이 주소를 문서, 이슈, 대화에 적지 않습니다.

### 보내기

1. "Identities"에서 `konglog.my`를 눌러 들어가 "Send test email"을 누릅니다.
2. 아래처럼 넣고 "Send test email"을 누릅니다.

   | 칸 | 값 |
   | --- | --- |
   | Email format | "Formatted" |
   | From-address | `no-reply` |
   | Scenario | "Custom" |
   | Custom recipient | 방금 등록한 내 주소 |
   | Subject | `KongLog 시험 메일` |
   | Body | 아무 글 |

### 받은 메일 보기

1. 받은편지함에 왔는지 봅니다. 스팸함에 들어갔으면 그대로 "한 기록"에 적습니다.
2. 보낸 사람이 `no-reply@konglog.my`인지 봅니다.
3. 검사 결과를 봅니다. Gmail에서는 메일을 열고 오른쪽 위의 점 세 개 → "원본 보기"를 누릅니다.

   | 줄 | 나와야 하는 것 |
   | --- | --- |
   | SPF | `PASS` |
   | DKIM | `PASS`, 도메인 `konglog.my` |
   | DMARC | `PASS` |

   Outlook에서는 메일을 열고 점 세 개 → "보기" → "메시지 세부 정보 보기"로 머리말을 엽니다. 메뉴 이름은 기억으로 적었습니다.

   다른 메일 서비스에서는 메일의 머리말(헤더)에서 `Authentication-Results`로 시작하는 줄을 찾습니다. `spf=pass`와 `smtp.mailfrom=`에 `mail.konglog.my`, `dkim=pass`와 `header.i=@konglog.my`(또는 `header.d=konglog.my`), `dmarc=pass`가 있으면 됩니다.

- DKIM이 두 줄 나올 수 있습니다. 하나는 `konglog.my`, 하나는 `amazonses.com`입니다. SES가 자기 도메인으로도 서명하기 때문입니다. `konglog.my` 쪽이 통과면 됩니다.
- 원본에는 내 메일 주소가 들어 있습니다. 화면을 그대로 옮기지 않고, 세 줄의 결과만 알려 줍니다.

## 5. 발송 제한 해제 신청하기

1번부터 4번까지 끝낸 뒤에 합니다. 도메인을 먼저 확인해 두면 승인이 빨라진다고 AWS 문서에 적혀 있습니다. 신청한 뒤에는 검토가 끝날 때까지 내용을 고칠 수 없습니다.

1. SES 왼쪽 메뉴의 "Account dashboard"로 갑니다. 지역이 시드니인지 다시 봅니다.
2. 발송 제한 안내의 "View Get set up page" → "Request production access"를 누릅니다.
3. 아래처럼 넣습니다.

   | 칸 | 값 |
   | --- | --- |
   | Mail type | "Transactional". 사용자가 한 행동에 답해 보내는 메일이라는 뜻입니다. 광고는 "Marketing"입니다 |
   | Website URL | `https://konglog.my` |
   | Additional contacts | AWS의 답을 받을 내 메일 주소. 비워도 계정의 주소로 옵니다 |
   | Preferred contact language | "English" |
   | Acknowledgement | 체크합니다. "요청한 사람에게만 보내고, 반송과 신고를 처리하는 방법이 있다"는 확인입니다 |

4. "Submit request"를 누릅니다.

2026-12-24에 신청할 때는 쓰임새를 적는 칸이 없었습니다. 접수하고 얼마 뒤 AWS의 자동 검토가 메일로 여섯 가지를 더 물었습니다: 사이트 주소, 메일의 종류, 보내는 양, 받는 사람을 어떻게 모으는지, 반송과 신고를 어떻게 처리하는지, 보낼 메일의 예. 메일의 제목은 "RE:[CASE 번호] SES: Production Access"입니다.

- 이 메일에는 답장을 보낼 수 없습니다. 메일 아래의 링크로 AWS Support Center의 그 케이스에 들어가 거기서 답합니다.
- 한 번에 빠짐없이 답합니다. 아래 글을 씁니다. 보내는 날에 사실이 아닌 곳이 있으면 고쳐서 씁니다.

```
Hello,

Thank you for reviewing my request. Here are the details.

1. Website URL
https://konglog.my
KongLog is a personal tech blog run by one developer. The site is live and
publishes blog posts. I am now building member sign-up so that readers can
leave comments, and I need SES to send the emails below.

2. Email type
Transactional only. There are two kinds:
- Email address verification: sent once when a person signs up with their
  email address. The sign-up is completed only after they open the link.
- Password reset: sent when a registered member requests it. The link
  expires in 30 minutes and can be used once.
I do not send marketing email, newsletters, or promotions.

3. Volume
Fewer than 50 emails per day (under 1,500 per month). Each email is sent
one at a time, at the moment a person signs up or requests a reset.

4. Recipient source
There is no mailing list. An email is sent only to the address a person
types into the sign-up form or the password reset form on the site, and
only at that moment. Password reset emails go only to addresses that are
already registered. I do not use purchased, rented, or imported lists.

5. Bounce and complaint handling
- The account-level suppression list is enabled for both bounces and
  complaints, so SES does not send again to an address that bounced or
  complained.
- A sign-up is completed only after the verification link is opened, so an
  address that bounces never becomes a member and receives no other email.
- I check the bounce and complaint rates on the SES reputation metrics
  page, and I will stop sending and investigate if either rate rises.

6. Sample email
The emails will be written in Korean. English translations:

(a) Email address verification
From: KongLog <no-reply@konglog.my>
Subject: [KongLog] Please verify your email address

Hello,
Thank you for signing up for KongLog.
Open the link below to verify your email address and complete your sign-up.
https://konglog.my/<verification link>
This link expires in 24 hours.
If you did not sign up for KongLog, you can ignore this email.

(b) Password reset
From: KongLog <no-reply@konglog.my>
Subject: [KongLog] Reset your password

Hello,
We received a request to reset your KongLog password.
Open the link below to set a new password.
https://konglog.my/<password reset link>
This link expires in 30 minutes and can be used once.
If you did not request this, you can ignore this email. Your password will
not change.

7. Verified identity
The domain konglog.my is verified in ap-southeast-2 with Easy DKIM, a
custom MAIL FROM domain (mail.konglog.my) for SPF, and a DMARC record. A
test email from no-reply@konglog.my was delivered to the inbox and passed
SPF, DKIM, and DMARC.

Thank you.
```

- 이 글의 내용은 기획 문서 "기능 명세" 탭의 "회원"에서 가져왔습니다(2026-12-24). 회원 가입은 아직 만들기 전이라 "I am now building"으로 적었습니다.
- 메일의 예는 실제 문안이 아닙니다. 문안은 이메일 가입을 만들 때 정합니다. 인증 링크의 24시간은 기획 문서에 안으로 적힌 값입니다.
- 승인을 기다리지 않습니다. 결과가 나오면 이슈 #124에 댓글로 남기고 "한 기록"에 적습니다.
- 거절되면 닫힌 이슈를 다시 열지 않고 새 이슈로 다룹니다.

## 6. 메일 보내기 전용 사용자와 접속 키 만들기

### 사용자 만들기

1. 콘솔의 검색 칸에서 `IAM`을 찾아 들어가 "Users" → "Create user"를 누릅니다.
2. "User name"에 `konglog-mail-send`를 넣습니다. 콘솔에 로그인할 수 있게 하는 칸은 켜지 않습니다.
3. 권한 화면에서는 아무것도 고르지 않고 "Next" → "Create user"를 누릅니다.
4. 만든 사용자의 "Permissions" 탭에서 "Add permissions" → "Create inline policy" → "JSON"을 고르고, 들어 있는 내용을 지운 뒤 아래를 붙입니다. 바꿀 곳은 없습니다.

   ```json
   {
     "Version": "2012-10-17",
     "Statement": [
       {
         "Sid": "SendFromNoReplyOnly",
         "Effect": "Allow",
         "Action": ["ses:SendEmail", "ses:SendRawEmail"],
         "Resource": "*",
         "Condition": {
           "StringEquals": {
             "ses:FromAddress": "no-reply@konglog.my"
           }
         }
       }
     ]
   }
   ```

5. "Policy name"에 `send-from-no-reply-only`를 넣고 "Create policy"를 누릅니다.

| 부분 | 뜻 |
| --- | --- |
| `ses:SendEmail`, `ses:SendRawEmail` | 메일을 보냅니다. SES를 부르는 방법이 둘(API, SMTP)이라 둘 다 넣었습니다. 백엔드가 어느 쪽을 쓸지는 아직 정하지 않았습니다 |
| `ses:FromAddress` | 보내는 주소가 정확히 `no-reply@konglog.my`일 때만 됩니다. 대소문자까지 같아야 합니다 |

적지 않은 것(도메인 등록 바꾸기, 목록 보기, S3)은 모두 거절됩니다. 백업용, 이미지용 사용자에 권한을 더하지 않고 따로 만듭니다.

### 접속 키를 만들어 서버에 넣기

먼저 서버에 접속해 둡니다([2. Lightsail 서버](02-lightsail-server.md)의 "접속").

1. IAM에서 `konglog-mail-send`의 "Security credentials"(보안 자격 증명) 탭을 열고 "Create access key"(액세스 키 만들기)를 누릅니다.
2. 쓰는 곳은 "Other"(기타)를 고르고, 설명에 `konglog server mail`을 넣습니다.
3. 두 값이 나오면 화면을 그대로 둡니다. ".csv 파일"로 내려받지 않습니다.

서버에서 아래를 돌리면 이름을 하나씩 물어봅니다. 그때마다 값을 붙여 넣고 Enter를 누릅니다. 붙여 넣은 값은 화면에 보이지 않고 명령 기록에도 남지 않습니다.

```bash
cd ~/konglog
sed -i '/^MAIL_SES_/d' infra/server/.env
printf '\n' >> infra/server/.env
```

```bash
for n in MAIL_SES_ACCESS_KEY MAIL_SES_SECRET_KEY; do read -rsp "$n: " v; echo; printf '%s=%s\n' "$n" "${v//[[:space:]]/}" >> infra/server/.env; done; unset v
```

| 묻는 이름 | 넣을 값 |
| --- | --- |
| `MAIL_SES_ACCESS_KEY` | "Access key"(액세스 키) |
| `MAIL_SES_SECRET_KEY` | "Secret access key"(비밀 액세스 키) |

- 둘째 덩어리는 **따로** 돌립니다. 뒤에 다른 명령을 이어 붙이면 그 명령이 값으로 들어갈 수 있습니다.
- `>>`는 꼭 두 개입니다. 하나만 쓰면 DB 비밀번호까지 `.env`의 다른 값이 모두 지워집니다.

모양이 맞게 들어갔는지 봅니다. `2`가 나오면 됩니다.

```bash
grep -cE '^MAIL_SES_(ACCESS_KEY=[A-Z0-9]{20}|SECRET_KEY=[A-Za-z0-9/+]{40})$' infra/server/.env
```

`2`가 아니면 `cd ~/konglog`로 시작하는 덩어리부터 다시 합니다. 맞으면 AWS의 키 화면을 닫습니다.

- 컨테이너는 다시 띄우지 않습니다. `compose.yaml`이 이 두 값을 읽지 않아서 돌고 있는 것에는 아무 영향이 없습니다.
- 백엔드가 SMTP로 보내기로 정하면 비밀번호를 따로 만들어야 합니다. SMTP의 비밀번호는 이 비밀 키에서 계산해 내는 다른 값입니다(AWS 문서). 그때 이 문서에 순서를 더합니다.

### 키가 메일 보내기만 되는지 보기

2번의 도메인 확인이 끝난 뒤에 합니다. 서버의 `~/konglog`에서 통째로 붙여 넣습니다. AWS의 오류 메시지에는 계정 번호가 들어 있어서, 오류의 이름만 나오게 했습니다.

```bash
(
  env_of() { sed -n "s/^$2=//p" "infra/server/$1"; }
  export AWS_DEFAULT_REGION=ap-southeast-2
  export AWS_ACCESS_KEY_ID="$(env_of .env MAIL_SES_ACCESS_KEY)" AWS_SECRET_ACCESS_KEY="$(env_of .env MAIL_SES_SECRET_KEY)"
  export IMAGES="$(env_of .env IMAGE_S3_BUCKET)"
  docker run --rm -e AWS_DEFAULT_REGION -e AWS_ACCESS_KEY_ID -e AWS_SECRET_ACCESS_KEY -e IMAGES --entrypoint sh amazon/aws-cli:2.43.3 -c '
      try() { name=$1; shift; if out=$("$@" 2>&1); then echo "$name: 됨"; else err=$(echo "$out" | grep -oE "\([A-Za-z0-9]+\)" | head -1); echo "$name: ${err:-실패(오류 이름 없음)}"; fi; }
      send() { aws sesv2 send-email --from-email-address "$1" --destination ToAddresses=success@simulator.amazonses.com --content "Simple={Subject={Data=key-check},Body={Text={Data=key-check}}}"; }
      echo check > /tmp/f
      try "no-reply 주소로 보내기" send no-reply@konglog.my
      try "다른 주소로 보내기" send admin@konglog.my
      try "등록한 도메인 목록 보기" aws sesv2 list-email-identities
      try "계정의 발송 상태 보기" aws sesv2 get-account
      try "이미지 버킷에 올리기" aws s3api put-object --bucket "$IMAGES" --key test/key-check.txt --body /tmp/f
    '
)
```

이렇게 나와야 합니다.

```
no-reply 주소로 보내기: 됨
다른 주소로 보내기: (AccessDeniedException)
등록한 도메인 목록 보기: (AccessDeniedException)
계정의 발송 상태 보기: (AccessDeniedException)
이미지 버킷에 올리기: (AccessDenied)
```

- 받는 주소 `success@simulator.amazonses.com`은 SES의 시험용 주소입니다. 받았다고 답만 하고 아무에게도 가지 않습니다. 발송 제한이 걸려 있어도 보낼 수 있고, 하루 한도와 반송 비율에 들어가지 않습니다(AWS 문서).
- 마지막 줄은 이미지 버킷에 `test/key-check.txt`를 올려 보는 것입니다. 거절되어야 맞아서 파일은 생기지 않습니다. `됨`이 나오면 위의 "사용자 만들기"에서 권한이 넓게 들어간 것이니 콘솔에서 그 파일을 지우고 권한을 다시 봅니다.

## 다시 할 때

| 언제 | 할 일 |
| --- | --- |
| 서버를 다시 만들었을 때 | 6번의 "접속 키를 만들어 서버에 넣기"만 다시 합니다. 옛 키는 서버와 함께 잃었으니 지우고 새로 만듭니다. 도메인 등록, 가비아의 레코드, 발송 제한 해제는 그대로 남습니다 |
| 키가 샜을 때 | IAM에서 그 키를 먼저 "Deactivate"합니다. 그동안 메일만 나가지 않습니다. 새 키를 만들어 넣은 뒤 옛 키를 "Delete"합니다 |
| 도메인을 바꿀 때 | 새 도메인으로 1번, 2번, 4번을 다시 하고, 6번의 권한에서 `ses:FromAddress`의 주소를 바꿉니다. 발송 제한 해제는 도메인이 아니라 계정과 리전에 걸려 있어 다시 신청하지 않는 것으로 봅니다. 해 보지 못했습니다 |
| 리전을 바꿀 때 | 전부 다시 합니다. 도메인 등록과 발송 제한 해제가 리전마다 따로입니다 |

## 걸리는 곳

겪어 보고 적은 것이 아닙니다. 문서를 쓰며 예상한 것이고, 실제로 겪은 것은 "한 기록"에 적습니다.

| 나온 것 | 볼 곳 |
| --- | --- |
| SES에서 "Verified"로 바뀌지 않음 | `nslookup`에 CNAME 세 개가 다 나오는지 봅니다. 호스트에 `konglog.my`까지 넣었는지, 값 끝의 점이 빠졌는지 봅니다 |
| "MAIL FROM configuration"이 "Failed" | `mail`의 MX가 하나뿐인지, 값이 `feedback-smtp.ap-southeast-2.amazonses.com`인지 봅니다. 고친 뒤 "Edit"로 다시 저장합니다 |
| 시험 메일의 SPF가 `amazonses.com`으로 나옴 | "MAIL FROM configuration"이 아직 "Successful"이 아닐 때 보낸 것입니다. 바뀐 뒤에 다시 보냅니다 |
| 시험 메일이 `Email address is not verified`로 거절됨 | 받을 주소를 SES에 등록하지 않았거나 확인 메일의 링크를 누르지 않았습니다. 지역이 시드니가 아닐 때도 이렇게 나옵니다 |
| 6번의 "no-reply 주소로 보내기"가 `됨`이 아님 | 도메인이 "Verified"인지 먼저 봅니다. `(AccessDeniedException)`이면 권한의 주소가 `no-reply@konglog.my`와 한 글자도 다르지 않은지 봅니다 |
| 6번의 첫 줄부터 `(UnrecognizedClientException)`, `(InvalidClientTokenId)`, `(SignatureDoesNotMatch)` | 키 두 값이 잘못 들어갔습니다. "접속 키를 만들어 서버에 넣기"를 다시 합니다 |
| `The specified value for policyDocument is invalid. It must contain only printable ASCII characters.` | 붙여 넣은 JSON에 한글이 섞였습니다([5. DB 백업](05-db-backup.md)의 "걸리는 곳") |

## 한 기록

2026-12-24에 순서를 적었습니다. 이때까지 AWS와 가비아에서는 아무것도 하지 않았습니다.

- 넣기 전의 DNS를 내 컴퓨터에서 봤습니다. `nslookup -type=TXT _dmarc.konglog.my 8.8.8.8`은 `Non-existent domain`이었고, `nslookup -type=MX mail.konglog.my 8.8.8.8`에는 레코드가 없었습니다.
- 1번부터 6번까지의 콘솔 순서는 AWS 문서를 보고 적었고, 해 보지 않았습니다.

같은 날 6번의 서버 명령을 내 컴퓨터(Docker Desktop 29.9.2)에서 돌려 봤습니다. 가짜 값이 든 `.env`를 만들어 썼고, 진짜 AWS에는 요청을 보내지 않았습니다.

| 무엇을 | 결과 |
| --- | --- |
| 키 두 값을 넣는 명령 | 두 줄이 들어가고 모양 확인이 `2`로 나옵니다. 앞뒤에 붙은 빈칸은 지워지고, `.env`의 다른 값은 그대로입니다. 같은 이름이 이미 있으면 지우고 다시 넣습니다 |
| "키가 메일 보내기만 되는지 보기"를 닿지 않는 주소로 | 다섯 줄 모두 `실패(오류 이름 없음)`. 서버와 같은 이미지(`amazon/aws-cli:2.43.3`)에서 명령의 모양이 받아들여집니다 |
| 같은 명령을 AWS를 흉내 내는 프로그램(moto 5.2.6)으로, 도메인을 등록하기 전 | 보내기 두 줄이 `(MessageRejected)` |
| 같은 명령을, 흉내 내는 프로그램에 도메인을 등록한 뒤 | 보내기 두 줄이 `됨`, 이미지 버킷에 올리기는 `(NoSuchBucket)` |

- 흉내 내는 프로그램은 권한을 검사하지 않습니다. 그래서 "다른 주소로 보내기"와 "목록 보기"가 `됨`으로 나왔습니다. 권한이 거절하는지는 AWS에서 해 봐야 압니다.
- "계정의 발송 상태 보기"는 흉내 내는 프로그램에 그 기능이 없어 `(404)`가 나왔습니다. 이 줄은 AWS에서만 확인할 수 있습니다.
- 도메인이 확인되기 전에 돌리면 진짜 AWS에서도 첫 줄이 `(MessageRejected)`로 나올 것으로 봅니다. 확인하지 못했습니다.

같은 날 1번과 2번을 했습니다. SES에 `konglog.my`를 등록하고 가비아에 레코드 여섯 개를 넣었습니다.

| 무엇을 | 어디서 | 결과 |
| --- | --- | --- |
| "들어갔는지 보기"의 `nslookup` (CNAME 3개, MX, TXT 2개) | 내 컴퓨터, `8.8.8.8` | 여섯 개 모두 표의 값대로 나옵니다 |
| 같은 여섯 개 | 내 컴퓨터, `1.1.1.1` | 같습니다 |
| 원래 있던 레코드 | 내 컴퓨터, `1.1.1.1` | `konglog.my`의 A 레코드와 `images`의 CNAME이 그대로입니다 |
| SES의 도메인 화면 | AWS 콘솔(한국어) | 세 상태가 "확인됨", "성공", "성공"으로 바뀌었습니다. 레코드를 넣은 날 안에 바뀌었고, 걸린 시간은 재지 않았습니다 |
| 3번의 발송 금지 목록 | AWS 콘솔(한국어) | 처음부터 "활성화됨"이 켜져 있고, 금지 이유는 "반송 및 수신 거부"였습니다. 바꾼 것이 없습니다 |
| 4번의 시험 메일 (`no-reply@konglog.my`에서 학교의 Outlook 계정으로) | AWS 콘솔, 받은 메일함 | 받은편지함에 왔습니다. 머리말의 SPF, DKIM, DMARC가 모두 `pass`였습니다. 각 줄에 적힌 도메인은 적어 두지 않았습니다 |

- 받을 주소를 등록하는 화면에 "기본 구성 세트 할당"과 "테넌트에 할당" 체크박스가 있었습니다. 문서를 쓸 때는 몰랐던 칸이고, 둘 다 체크하지 않았습니다.
- Gmail로는 시험하지 않았습니다.

같은 날 5번의 발송 제한 해제를 신청했습니다.

- 무료 플랜 계정에서 신청이 접수됐습니다.
- 양식에 쓰임새를 적는 칸이 없었습니다. 준비한 영문 글은 내지 않았습니다.
- 접수한 뒤 화면 위쪽에 "프로덕션 액세스 요청을 제출했습니다. 요청의 세부 정보를 검토하는 데 최대 96시간이 걸릴 수 있습니다."가 나왔습니다.
- 같은 날 AWS가 메일로 여섯 가지를 더 물었습니다. 자동 검토의 답이고, 승인도 거절도 아닙니다.
- 같은 날 AWS Support Center의 그 케이스에서 5번의 글로 답을 보냈습니다.
- 결과는 아직 나오지 않았습니다. 나오면 이슈 #124에 댓글로 남깁니다.

같은 날 6번을 했습니다. 사용자 `konglog-mail-send`와 정책 `send-from-no-reply-only`를 만들고, 접속 키를 서버의 `.env`에 넣었습니다.

| 무엇을 | 어디서 | 결과 |
| --- | --- | --- |
| 키 두 값의 모양 확인 | 서버 | `2` |
| "키가 메일 보내기만 되는지 보기" | 서버, 진짜 AWS | 아래 다섯 줄. 예상과 같습니다 |

```
no-reply 주소로 보내기: 됨
다른 주소로 보내기: (AccessDeniedException)
등록한 도메인 목록 보기: (AccessDeniedException)
계정의 발송 상태 보기: (AccessDeniedException)
이미지 버킷에 올리기: (AccessDenied)
```

- 터미널에서는 둘째 줄부터 첫 글자가 깨져 보였습니다(`다`, `등`, `계`, `이`가 빈칸으로). 화면에 그릴 때의 문제이고 결과는 읽을 수 있었습니다.
- 발송 제한이 걸린 상태에서도 시험용 주소(`success@simulator.amazonses.com`)로는 보내졌습니다.
- 컨테이너는 다시 띄우지 않았습니다.

하면서 막힌 곳입니다.

- SES에 처음 들어갔을 때 왼쪽 메뉴에서 "Configuration"을 바로 찾지 못했습니다. 한국어 화면에서의 메뉴 이름은 적어 두지 못했습니다.
- 4번의 "받을 주소 등록하기"를 발송 금지 목록에 주소를 추가하는 것으로 읽을 뻔했습니다. 3번 바로 뒤라서 그렇습니다. 4번에 설명을 더했습니다.

## 참고한 문서

2026-12-24에 확인했습니다.

- [무료 플랜에서 쓸 수 있는 서비스](https://docs.aws.amazon.com/accounts/latest/reference/supported-services-sign-up-new.html)
- [계정에 걸린 제한 정책의 원문](https://docs.aws.amazon.com/accounts/latest/reference/scps-and-rcps-for-projects.html)
- [SES 요금](https://aws.amazon.com/ses/pricing/)
- [SES의 리전별 주소](https://docs.aws.amazon.com/general/latest/gr/ses.html)
- [발송 제한 해제 신청](https://docs.aws.amazon.com/ses/latest/dg/request-production-access.html)
- [도메인과 주소 등록하기](https://docs.aws.amazon.com/ses/latest/dg/creating-identities.html)
- [Easy DKIM](https://docs.aws.amazon.com/ses/latest/dg/send-email-authentication-dkim-easy.html)
- [반송 주소의 도메인(MAIL FROM)](https://docs.aws.amazon.com/ses/latest/dg/mail-from.html)
- [SES에서 DMARC 맞추기](https://docs.aws.amazon.com/ses/latest/dg/send-email-authentication-dmarc.html)
- [계정의 발송 금지 목록](https://docs.aws.amazon.com/ses/latest/dg/sending-email-suppression-list.html)
- [콘솔에서 시험 메일 보내기](https://docs.aws.amazon.com/ses/latest/dg/send-an-email-from-console.html)
- [SES의 권한 정하기](https://docs.aws.amazon.com/ses/latest/dg/control-user-access.html)
- [SES API v2의 권한 목록](https://docs.aws.amazon.com/service-authorization/latest/reference/list_amazonsimpleemailservicev2.html)
- [SMTP 접속 정보](https://docs.aws.amazon.com/ses/latest/dg/smtp-credentials.html)
- [`aws sesv2 send-email`](https://docs.aws.amazon.com/cli/latest/reference/sesv2/send-email.html)
- [구글: 메일 발신자 가이드](https://support.google.com/a/answer/81126)
