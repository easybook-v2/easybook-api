#!/usr/bin/env python3
"""공개 도메인 한국 문학 시드 데이터를 easybook-api에 등록한다.

사용법:
  python scripts/seed/seed.py --api https://<api-host> [--only dongbaek nalgae] [--dry-run]

- 원문은 저작권이 만료된 작품이며 출처(위키문헌, PD-old-70)는 books.json 에 있다.
- 페이지 등록은 원문(레벨 5)만 저장하므로 AI 서버를 부르지 않는다. 쉬운 버전(레벨 1~4)은 독자가
  처음 읽는 순간 만들어진다. 어휘 테스트 단어 추출은 책당 1회 AI를 쓴다(Gemini 무료 한도).
  이미 같은 제목의 책이 있으면 건너뛴다.
- 같은 페이지를 다시 등록하면 원문을 바꾸고 그 페이지의 예전 변환본은 지운다.
"""
import argparse
import json
import pathlib
import sys
import time
import urllib.error
import urllib.request

HERE = pathlib.Path(__file__).parent
PAGE_CHARS = 650          # 한 페이지 분량(문단 단위로 끊는다)
WAKE_TIMEOUT = 150        # Render 무료 플랜이 잠들어 있을 때를 대비한 첫 요청 대기 시간
REGISTER_TIMEOUT = 60     # 페이지 한 장의 원문 저장 시간
WORDS_TIMEOUT = 150       # 책 한 권의 어휘 테스트 단어 추출 시간


def paginate(text, limit=PAGE_CHARS):
    paragraphs = [p.strip() for p in text.split("\n\n") if p.strip()]
    pages, current = [], ""
    for paragraph in paragraphs:
        if current and len(current) + len(paragraph) + 2 > limit:
            pages.append(current)
            current = paragraph
        else:
            current = f"{current}\n\n{paragraph}" if current else paragraph
    if current:
        pages.append(current)
    return pages


def call(method, url, body=None, timeout=60):
    data = json.dumps(body, ensure_ascii=False).encode("utf-8") if body is not None else None
    request = urllib.request.Request(
        url, data=data, method=method,
        headers={"Content-Type": "application/json; charset=utf-8"},
    )
    with urllib.request.urlopen(request, timeout=timeout) as response:
        raw = response.read().decode("utf-8")
        return json.loads(raw) if raw else None


def list_books(api):
    return call("GET", f"{api}/books", timeout=WAKE_TIMEOUT)


def find_book_id(api, title):
    ids = [b["id"] for b in list_books(api) if b["title"] == title]
    return max(ids) if ids else None


def missing_levels(api, book_id, page):
    """등록한 페이지의 원문(레벨 5)이 읽히는지 확인한다.

    쉬운 버전(1~4)은 읽는 순간 만들어지므로 여기서 읽어 보면 AI 변환(한도 소모)이 일어난다. 확인하지 않는다.
    """
    missing = []
    for level in (5,):
        try:
            call("GET", f"{api}/books/{book_id}/contents?page={page}&readingLevel={level}", timeout=60)
        except urllib.error.HTTPError:
            missing.append(level)
    return missing


def load_pages(book):
    """책 원문 파일을 읽어 등록할 페이지 목록으로 만든다."""
    text = (HERE / "texts" / f"{book['key']}.txt").read_text(encoding="utf-8")
    pages = paginate(text)
    if book["max_pages"]:
        pages = pages[: book["max_pages"]]
    return pages


def register_words(api, book_id, pages):
    """어휘 테스트용 단어를 책 본문에서 뽑아 저장한다(AI 서버 1회 호출).

    실패해도 책 등록은 그대로 두고 경고만 출력한다. 나중에 seed_words.py 로 다시 시도할 수 있다.
    """
    try:
        result = call("POST", f"{api}/books/{book_id}/words/extract",
                      {"content": "\n\n".join(pages)}, timeout=WORDS_TIMEOUT)
    except (urllib.error.URLError, TimeoutError) as error:
        print(f"   ⚠ 어휘 테스트 단어 추출 실패: {error}")
        return None
    print(f"   어휘 테스트 단어 {result['count']}개 저장 (레벨별 {result['levelCounts']})")
    return result


def seed_book(api, cover_base, book, dry_run):
    pages = load_pages(book)
    print(f"\n== {book['title']} ({book['author']}) : {len(pages)}페이지")
    if dry_run:
        return

    if find_book_id(api, book["title"]) is not None:
        print("   이미 등록되어 있어 건너뜁니다.")
        return

    call("POST", f"{api}/books", {
        "title": book["title"],
        "author": book["author"],
        "totalPages": len(pages),
        "imageUrl": book.get("cover_url") or f"{cover_base}/covers/{book['key']}.svg",
        "description": book.get("description"),
    }, timeout=WAKE_TIMEOUT)
    book_id = find_book_id(api, book["title"])
    print(f"   책 등록 완료 (id={book_id})")

    for number, content in enumerate(pages, start=1):
        started = time.time()
        call("POST", f"{api}/books/contents",
             {"bookId": book_id, "page": number, "content": content}, timeout=REGISTER_TIMEOUT)
        gaps = missing_levels(api, book_id, number)
        note = f"  ⚠ 누락 레벨 {gaps}" if gaps else ""
        print(f"   {number}/{len(pages)} 완료 ({time.time() - started:.0f}s){note}")

    register_words(api, book_id, pages)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--api", required=True, help="easybook-api 주소 (끝에 / 없이)")
    parser.add_argument("--cover-base", help="표지 이미지를 내려줄 주소 (기본값: --api 와 같음)")
    parser.add_argument("--only", nargs="*", help="등록할 책 key (예: dongbaek nalgae)")
    parser.add_argument("--dry-run", action="store_true", help="서버를 호출하지 않고 페이지 수만 확인")
    args = parser.parse_args()

    api = args.api.rstrip("/")
    cover_base = (args.cover_base or api).rstrip("/")
    books = json.loads((HERE / "books.json").read_text(encoding="utf-8"))
    if args.only:
        books = [b for b in books if b["key"] in args.only]

    try:
        for book in books:
            seed_book(api, cover_base, book, args.dry_run)
    except (urllib.error.URLError, TimeoutError) as error:
        print(f"\n중단: {error}", file=sys.stderr)
        sys.exit(1)
    print("\n끝났습니다.")


if __name__ == "__main__":
    main()
