#!/usr/bin/env python3
"""카카오(다음) 책 검색 API 로 실제 출간된 책의 표지 URL 을 찾아 books.json 의 cover_url 에 채운다.

준비:
  1. https://developers.kakao.com 에서 앱을 만들고 REST API 키를 복사한다 (무료).
  2. scripts/seed/.env 파일에 한 줄 작성 (이 파일은 gitignore 되어 커밋되지 않는다)
       KAKAO_REST_KEY=xxxxxxxx
사용:
  python scripts/seed/fetch_covers.py --dry-run  # 후보만 출력 (books.json 을 바꾸지 않음)
  python scripts/seed/fetch_covers.py            # books.json 의 cover_url 을 갱신하고 UPDATE SQL 출력

이미 DB 에 등록된 책은 API 로 표지를 못 바꾸므로, 마지막에 출력되는 UPDATE SQL 을 TiDB 에서 실행한다.
"""
import argparse
import json
import os
import pathlib
import re
import urllib.error
import urllib.parse
import urllib.request

HERE = pathlib.Path(__file__).parent
SEARCH_URL = "https://dapi.kakao.com/v3/search/book"
USER_AGENT = "easybook-portfolio-seed/1.0"
THUMB_SMALL = "R120x174"
THUMB_LARGE = "R500x0"  # 카카오 썸네일 서버가 허용하는 큰 크기(너비 500, 높이 자동)


def load_key():
    key = os.environ.get("KAKAO_REST_KEY")
    env_file = HERE / ".env"
    if not key and env_file.exists():
        for line in env_file.read_text(encoding="utf-8-sig").splitlines():
            if line.startswith("KAKAO_REST_KEY="):
                key = line.split("=", 1)[1].strip()
    if not key:
        raise SystemExit("KAKAO_REST_KEY 가 없습니다. scripts/seed/.env 에 넣어주세요.")
    return key


def search(key, query):
    params = urllib.parse.urlencode({"query": query, "target": "title", "size": 20})
    request = urllib.request.Request(
        f"{SEARCH_URL}?{params}",
        headers={"Authorization": f"KakaoAK {key}", "User-Agent": USER_AGENT},
    )
    try:
        with urllib.request.urlopen(request, timeout=30) as response:
            return json.loads(response.read().decode("utf-8")).get("documents", [])
    except urllib.error.HTTPError as error:
        # 키는 출력하지 않고 상태 코드와 응답 본문만 보여준다
        raise SystemExit(f"카카오 API 오류 {error.code}: {error.read().decode('utf-8', 'replace')[:300]}")


def normalize(text):
    return re.sub(r"[\s·:\-()]", "", text)


def pick(documents, title, author):
    """제목이 들어맞고 저자가 포함되며 표지가 있는 첫 후보를 고른다."""
    plain = normalize(title.split(" (")[0])
    for doc in documents:
        name = normalize(doc.get("title", ""))
        authors = "".join(doc.get("authors", []))
        if plain in name and author in authors and doc.get("thumbnail"):
            return doc
    return None


def enlarge(url):
    """썸네일이 작으면(120x174) 더 큰 크기로 바꿔 보고, 실제로 이미지가 오는 경우에만 사용한다."""
    if THUMB_SMALL not in url:
        return url
    bigger = url.replace(THUMB_SMALL, THUMB_LARGE)
    try:
        request = urllib.request.Request(bigger, headers={"User-Agent": USER_AGENT})
        with urllib.request.urlopen(request, timeout=20) as response:
            if response.status == 200 and response.headers.get("Content-Type", "").startswith("image/"):
                return bigger
    except (urllib.error.URLError, TimeoutError):
        pass
    return url


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--dry-run", action="store_true", help="books.json 을 바꾸지 않고 후보만 출력")
    args = parser.parse_args()

    key = load_key()
    path = HERE / "books.json"
    books = json.loads(path.read_text(encoding="utf-8"))
    sql = []
    for book in books:
        short_title = book["title"].split(" (")[0]
        doc = pick(search(key, short_title), book["title"], book["author"])
        if not doc:
            print(f"[없음] {book['title']} / {book['author']} - 일치하는 책을 찾지 못했습니다(기존 표지 유지)")
            continue
        cover = enlarge(doc["thumbnail"])
        authors = ", ".join(doc.get("authors", []))
        print(f"[찾음] {book['title']}  <-  {doc['title']} / {authors} / {doc.get('publisher')}\n        {cover}")
        book["cover_url"] = cover
        escaped = cover.replace("'", "''")
        sql.append(f"UPDATE easybook.book_entity SET image_url = '{escaped}' WHERE title = '{book['title']}';")

    if args.dry_run:
        return
    path.write_text(json.dumps(books, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print("\nbooks.json 을 갱신했습니다. 이미 등록된 책은 아래 SQL 을 TiDB 에서 실행하세요.\n")
    print("\n".join(sql))
    header = "-- 이미 등록된 책의 표지를 실제 출간 도서 표지로 바꾸는 SQL (TiDB Cloud 콘솔에서 실행)\n"
    (HERE / "covers.sql").write_text(header + "\n".join(sql) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
