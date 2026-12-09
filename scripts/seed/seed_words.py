#!/usr/bin/env python3
"""이미 등록된 책에 어휘 테스트용 단어를 (다시) 뽑아 저장한다.

사용법:
  python scripts/seed/seed_words.py --api https://<api-host> [--only nalgae moran] [--dry-run]

- 책 본문(texts/*.txt)에서 AI 서버가 단어와 레벨을 뽑고, 서버가 그 책의 단어 목록으로 저장한다.
  이미 저장된 단어가 있으면 교체된다. 책 한 권당 AI 호출 1회다.
- 새 책은 seed.py 가 등록하면서 단어도 같이 뽑으므로, 이 스크립트는 기존 책이나 재시도에 쓴다.
"""
import argparse
import json
import sys
import time
import urllib.error

from seed import HERE, find_book_id, load_pages, register_words

PAUSE_SECONDS = 2  # Gemini 무료 한도를 아끼려고 책 사이에 잠깐 쉰다


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--api", required=True, help="easybook-api 주소 (끝에 / 없이)")
    parser.add_argument("--only", nargs="*", help="처리할 책 key (예: nalgae moran)")
    parser.add_argument("--dry-run", action="store_true", help="서버를 호출하지 않고 대상 책만 확인")
    args = parser.parse_args()

    api = args.api.rstrip("/")
    books = json.loads((HERE / "books.json").read_text(encoding="utf-8"))
    if args.only:
        books = [b for b in books if b["key"] in args.only]

    failed = []
    try:
        for book in books:
            pages = load_pages(book)
            print(f"\n== {book['title']} ({book['author']}) : {len(pages)}페이지 본문")
            if args.dry_run:
                continue
            book_id = find_book_id(api, book["title"])
            if book_id is None:
                print("   등록된 책이 없어 건너뜁니다. 먼저 seed.py 로 등록하세요.")
                continue
            if register_words(api, book_id, pages) is None:
                failed.append(book["key"])
            time.sleep(PAUSE_SECONDS)
    except (urllib.error.URLError, TimeoutError) as error:
        print(f"\n중단: {error}", file=sys.stderr)
        sys.exit(1)

    if failed:
        print(f"\n실패한 책: {' '.join(failed)}  (--only 로 다시 시도하세요)", file=sys.stderr)
        sys.exit(1)
    print("\n끝났습니다.")


if __name__ == "__main__":
    main()
