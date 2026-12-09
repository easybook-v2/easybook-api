-- 앞부분 8쪽만 등록했던 책(제목에 '(발췌)')을 전체 본문으로 바꾼 뒤 제목/소개/쪽수를 맞추는 SQL (TiDB Cloud 콘솔에서 실행)
-- 반드시 `python scripts/seed/seed.py --api <주소> --extend` 로 본문을 모두 등록한 '다음에' 실행하세요.
-- (쪽수를 먼저 늘리면 아직 없는 페이지를 열어 404가 납니다)
UPDATE easybook.book_entity SET title = '봄·봄', description = '김유정이 1935년 발표한 단편소설입니다. 데릴사위로 들어온 ‘나’와 혼례를 미루는 장인의 실랑이를 익살스럽게 담았습니다.', total_pages = 20 WHERE title = '봄·봄 (발췌)';
UPDATE easybook.book_entity SET title = '날개', description = '이상이 1936년 발표한 단편소설입니다. 무기력한 ‘나’와 아내의 기묘한 생활을 통해 근대인의 자의식을 그렸습니다.', total_pages = 41 WHERE title = '날개 (발췌)';
UPDATE easybook.book_entity SET title = '메밀꽃 필 무렵', description = '이효석이 1936년 발표한 단편소설입니다. 달밤의 메밀밭을 배경으로 장돌뱅이 허 생원의 지난 사연이 펼쳐집니다.', total_pages = 15 WHERE title = '메밀꽃 필 무렵 (발췌)';
UPDATE easybook.book_entity SET title = '조선혁명선언', description = '신채호가 1923년 의열단을 위해 쓴 선언문입니다. 일제의 지배에 맞서 민중이 직접 나서는 혁명을 주장한 글로, 한자어가 많은 논설체입니다.', total_pages = 19 WHERE title = '조선혁명선언 (발췌)';
UPDATE easybook.book_entity SET title = '레디메이드 인생', description = '채만식이 1934년 발표한 단편소설입니다. 일자리를 구하지 못하는 식민지 지식인의 처지를 풍자적으로 그렸습니다.', total_pages = 40 WHERE title = '레디메이드 인생 (발췌)';
UPDATE easybook.book_entity SET title = '나의 소원', description = '김구가 1947년 『백범일지』 끝에 덧붙인 글입니다. 자주독립과 문화가 강한 나라에 대한 바람을 밝혔습니다.', total_pages = 21 WHERE title = '나의 소원 (발췌)';
