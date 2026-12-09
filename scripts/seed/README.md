# 시드 데이터

저작권이 만료된(공개 도메인) 한국 문학 작품으로 서비스를 채웁니다.

## 사용법

```bash
python scripts/seed/seed.py --api https://<api-host>             # 전체 등록
python scripts/seed/seed.py --api https://<api-host> --only moran  # 일부만
python scripts/seed/seed.py --api https://<api-host> --dry-run     # 페이지 수만 확인
python scripts/seed/seed.py --api https://<api-host> --extend      # 이미 있는 책에도 본문 전체 등록
```

- 이미 같은 제목의 책이 있으면 건너뜁니다(`--extend` 를 주면 건너뛰지 않고 본문을 모두 등록합니다). 페이지 등록은 원문(레벨 5)만 저장하므로 AI를 부르지 않고 빠르게 끝납니다.
- 같은 페이지를 다시 등록하면 원문을 바꾸고 그 페이지의 예전 변환본은 지웁니다(중복 저장되지 않습니다).
- 쉬운 버전(레벨 1~4)은 독자가 그 난이도로 처음 읽는 순간 만들어 저장하고, 이후에는 모두가 저장본을 읽습니다.
  변환 한 번은 Gemini 호출 2회(임베딩 1 + 변환 1)이고, 서버 전체 하루 한도는 `AI_DAILY_LIMIT`(기본 350)로 정합니다.
  한도를 모두 쓰면 그날은 새 변환 대신 원문을 보여 줍니다.

## 어휘 테스트 단어

레벨 테스트에 쓸 단어는 책마다 본문에서 미리 뽑아 둡니다. `seed.py` 로 책을 등록하면 마지막에 자동으로 뽑고,
이미 등록된 책에는 아래 스크립트로 뽑습니다. 책 한 권당 AI 호출 1회이고, 같은 책을 다시 돌리면 단어가 교체됩니다.

```bash
python scripts/seed/seed_words.py --api https://<api-host>               # 등록된 책 전체
python scripts/seed/seed_words.py --api https://<api-host> --only nalgae  # 일부만
```

- 본문에서 Gemini 가 단어(사전형)와 레벨(1~5)을 제안하고, 서버가 본문에 실제로 나오는 단어인지 검증해서 저장합니다.
- 짧은 시처럼 본문에 어려운 단어가 없으면 그 레벨은 비어 있고, 테스트할 때 공통 단어로 채웁니다.
- 뽑힌 단어는 `GET /books/{bookId}/words` 로 확인할 수 있습니다. (테스트용 9개를 무작위로 보여줍니다)

## 수록 작품과 출처

| key | 작품 | 저자 (사망) | 원문 출처 | 라이선스 표시 |
|---|---|---|---|---|
| seosi | 서시 | 윤동주 (1945) | [위키문헌](https://ko.wikisource.org/wiki/하늘과_바람과_별과_시_(1955년)/서시) | PD-old-70 |
| jindallae | 진달래꽃 | 김소월 (1934) | [위키문헌](https://ko.wikisource.org/wiki/진달래꽃_(시집)/진달래꽃) | PD-old-70 |
| cheongpodo | 청포도 | 이육사 (1944) | [위키문헌](https://ko.wikisource.org/wiki/청포도) | PD-old-50 |
| moran | 모란이 피기까지는 | 김영랑 (1950) | [위키문헌](https://ko.wikisource.org/wiki/영랑시선/모란이_피기까지는) | PD-old-70 |
| bakkin | 빼앗긴 들에도 봄은 오는가 | 이상화 (1943) | [위키문헌](https://ko.wikisource.org/wiki/빼앗긴_들에도_봄은_오는가) | PD-old-70 |
| dongbaek | 동백꽃 | 김유정 (1937) | [위키문헌](https://ko.wikisource.org/wiki/동백꽃) | PD-old-70 |
| bsagam | B사감과 러브레터 | 현진건 (1943) | [위키문헌](https://ko.wikisource.org/wiki/B사감과_러브레터) | PD-old-50 |
| bombom | 봄·봄 | 김유정 (1937) | [위키문헌](https://ko.wikisource.org/wiki/봄봄) | PD-old-70 |
| nalgae | 날개 | 이상 (1937) | [위키문헌](https://ko.wikisource.org/wiki/날개) | PD-old-70 |
| memil | 메밀꽃 필 무렵 | 이효석 (1942) | [위키문헌](https://ko.wikisource.org/wiki/메밀꽃_필_무렵) | PD-old-70 |
| hyeokmyeong | 조선혁명선언 | 신채호 (1936) | [위키문헌](https://ko.wikisource.org/wiki/조선혁명선언) | PD-old-70 |
| readymade | 레디메이드 인생 | 채만식 (1950) | [위키문헌](https://ko.wikisource.org/wiki/레디메이드_인생) | PD-old-70 |
| nauisowon | 나의 소원 | 김구 (1949) | [위키문헌](https://ko.wikisource.org/wiki/백범일지) (백범일지 부록) | PD-old-50 |

한국 저작권법은 저작자 사후 70년까지 보호하므로, 위 저자는 모두 사후 70년이 지났습니다.
원문은 위키문헌의 현대어/원문 병기 판본에서 본문만 정리했고, 모든 작품을 처음부터 끝까지 등록합니다.

## 표지

등록되는 책의 표지(`books.json`의 `cover_url`)는 카카오(다음) 책 검색 API 로 찾은 실제 출간 도서의 표지입니다.
`scripts/seed/fetch_covers.py` 가 `KAKAO_REST_KEY`(`scripts/seed/.env.example` 참고)로 검색해 `cover_url` 을 채우고,
이미 등록된 책을 바꾸는 `covers.sql` 도 만듭니다. 표지 이미지는 카카오 서버에서 직접 불러오며 저장소에 복사하지 않습니다.
표지를 찾지 못하면 `src/main/resources/static/covers/*.svg` 의 직접 제작한 일러스트가 쓰입니다.

## 레벨 1~4 본문

공개 도메인 원문을 AI(Gemini)가 쉬운 문장으로 바꾼 2차 결과물이며, 원문은 레벨 5로 그대로 저장됩니다.
